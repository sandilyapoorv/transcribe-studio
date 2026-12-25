#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <cstdint>
#include <string>
#include <vector>

#include "whisper.h"

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct CallbackData {
    JNIEnv* env = nullptr;
    jobject listener = nullptr;
    jmethodID onProgressMethod = nullptr;
    int lastProgress = -1;
};

void progress_callback(struct whisper_context* /*ctx*/, struct whisper_state* /*state*/, int progress, void* user_data) {
    auto* cb = static_cast<CallbackData*>(user_data);
    if (!cb || !cb->env || !cb->listener || !cb->onProgressMethod) return;
    int clamped = std::clamp(progress, 0, 100);
    if (clamped == cb->lastProgress) return;
    cb->lastProgress = clamped;
    cb->env->CallVoidMethod(cb->listener, cb->onProgressMethod, static_cast<jint>(clamped));
    if (cb->env->ExceptionCheck()) {
        cb->env->ExceptionClear();
    }
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_transcribestudio_app_engine_WhisperBridge_nativeInitContext(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring modelPath
) {
    if (!modelPath) return 0L;
    const char* path = env->GetStringUTFChars(modelPath, nullptr);
    if (!path) return 0L;

    LOGI("Loading Whisper model from: %s", path);
    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    cparams.flash_attn = false;

    struct whisper_context* ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(modelPath, path);

    if (!ctx) {
        LOGE("Failed to initialize Whisper context.");
        return 0L;
    }
    LOGI("Whisper context initialized successfully.");
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_transcribestudio_app_engine_WhisperBridge_nativeFreeContext(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong contextPtr
) {
    if (contextPtr == 0L) return;
    auto* ctx = reinterpret_cast<struct whisper_context*>(contextPtr);
    whisper_free(ctx);
}

JNIEXPORT jstring JNICALL
Java_com_transcribestudio_app_engine_WhisperBridge_nativeTranscribe(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong contextPtr,
    jfloatArray audioSamples,
    jint numThreads,
    jstring language,
    jobject listener
) {
    if (contextPtr == 0L || !audioSamples) {
        return env->NewStringUTF("ERROR|Whisper engine not initialized or audio buffer is empty.");
    }

    auto* ctx = reinterpret_cast<struct whisper_context*>(contextPtr);
    const jsize nSamples = env->GetArrayLength(audioSamples);
    if (nSamples <= 0) {
        return env->NewStringUTF("ERROR|No audio samples decoded.");
    }

    jfloat* samplesPtr = env->GetFloatArrayElements(audioSamples, nullptr);
    if (!samplesPtr) {
        return env->NewStringUTF("ERROR|Could not read audio sample buffer.");
    }

    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_progress = false;
    params.print_special = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.translate = false;
    params.no_context = true;
    params.single_segment = false;
    params.n_threads = std::max(1, static_cast<int>(numThreads));
    params.greedy.best_of = 1;

    std::string langStr;
    if (language != nullptr) {
        const char* rawLang = env->GetStringUTFChars(language, nullptr);
        if (rawLang && rawLang[0] != '\0') {
            langStr = rawLang;
            params.language = langStr.c_str();
            params.detect_language = false;
        } else {
            params.language = "auto";
            params.detect_language = false;
        }
        env->ReleaseStringUTFChars(language, rawLang);
    } else {
        params.language = "auto";
        params.detect_language = false;
    }

    CallbackData cbData;
    jmethodID onSegmentMethod = nullptr;
    if (listener != nullptr) {
        jclass cls = env->GetObjectClass(listener);
        if (cls) {
            cbData.env = env;
            cbData.listener = listener;
            cbData.onProgressMethod = env->GetMethodID(cls, "onProgress", "(I)V");
            onSegmentMethod = env->GetMethodID(cls, "onSegment", "(JJLjava/lang/String;)V");
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
            if (cbData.onProgressMethod) {
                params.progress_callback = progress_callback;
                params.progress_callback_user_data = &cbData;
            }
        }
    }

    LOGI("Running whisper_full on %d samples (%d threads, lang=%s)", nSamples, params.n_threads, params.language);
    int rc = whisper_full(ctx, params, samplesPtr, static_cast<int>(nSamples));
    env->ReleaseFloatArrayElements(audioSamples, samplesPtr, JNI_ABORT);

    if (rc != 0) {
        LOGE("whisper_full failed with code %d", rc);
        return env->NewStringUTF("ERROR|On-device Whisper transcription failed.");
    }

    const int nSegments = whisper_full_n_segments(ctx);
    const int langId = whisper_full_lang_id(ctx);
    const char* detectedLang = (langId >= 0) ? whisper_lang_str(langId) : "en";

    if (listener != nullptr && onSegmentMethod != nullptr) {
        for (int i = 0; i < nSegments; ++i) {
            const char* text = whisper_full_get_segment_text(ctx, i);
            if (!text) continue;
            // whisper timestamps are in units of 10 ms
            const jlong startMs = static_cast<jlong>(whisper_full_get_segment_t0(ctx, i)) * 10L;
            const jlong endMs = static_cast<jlong>(whisper_full_get_segment_t1(ctx, i)) * 10L;
            jstring jText = env->NewStringUTF(text);
            env->CallVoidMethod(listener, onSegmentMethod, startMs, endMs, jText);
            env->DeleteLocalRef(jText);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
        }
    }

    std::string okResult = std::string("OK|") + (detectedLang ? detectedLang : "en");
    return env->NewStringUTF(okResult.c_str());
}

} // extern "C"
