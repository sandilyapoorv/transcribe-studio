package com.transcribestudio.app.engine

import android.content.Context
import com.transcribestudio.app.data.TranscriptSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

interface WhisperListener {
    fun onProgress(percent: Int)
    fun onSegment(startMs: Long, endMs: Long, text: String)
}

data class WhisperResult(
    val segments: List<TranscriptSegment>,
    val detectedLanguage: String,
)

class WhisperBridge(private val context: Context) {
    private val mutex = Mutex()
    @Volatile
    private var contextPtr: Long = 0L

    companion object {
        const val BUNDLED_MODEL_ASSET = "models/ggml-base-q5_1.bin"
        const val BUNDLED_MODEL_FILE = "ggml-base-q5_1.bin"

        init {
            System.loadLibrary("whisper_jni")
        }

        fun formatTimestamp(seconds: Double): String {
            val total = seconds.toLong().coerceAtLeast(0L)
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) {
                String.format("%02d:%02d:%02d", h, m, s)
            } else {
                String.format("%02d:%02d", m, s)
            }
        }

        fun buildTranscriptTexts(segments: List<TranscriptSegment>): Pair<String, String> {
            val plain = segments.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            val timestamped = segments.filter { it.text.trim().isNotEmpty() }
                .joinToString("\n") { "[${formatTimestamp(it.start)}] ${it.text.trim()}" }
            return plain to timestamped
        }
    }

    private external fun nativeInitContext(modelPath: String): Long
    private external fun nativeFreeContext(contextPtr: Long)
    private external fun nativeTranscribe(
        contextPtr: Long,
        audioSamples: FloatArray,
        numThreads: Int,
        language: String?,
        listener: WhisperListener,
    ): String

    private fun ensureModelFile(onStatus: (String) -> Unit): File {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val target = File(modelsDir, BUNDLED_MODEL_FILE)
        if (target.exists() && target.length() > 10_000_000L) {
            return target
        }

        onStatus("Preparing built-in Whisper base model (first run only)...")
        val tmp = File(modelsDir, "$BUNDLED_MODEL_FILE.tmp")
        context.assets.open(BUNDLED_MODEL_ASSET).use { input ->
            FileOutputStream(tmp).use { output ->
                val buffer = ByteArray(256 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            throw IllegalStateException("Could not save Whisper model to internal storage.")
        }
        return target
    }

    suspend fun transcribe(
        samples: FloatArray,
        language: String?,
        onProgress: (Int, String) -> Unit,
    ): WhisperResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            if (contextPtr == 0L) {
                val modelFile = ensureModelFile { msg -> onProgress(42, msg) }
                onProgress(45, "Loading on-device Whisper model...")
                val ptr = nativeInitContext(modelFile.absolutePath)
                if (ptr == 0L) {
                    throw IllegalStateException("Failed to load built-in Whisper model.")
                }
                contextPtr = ptr
            }

            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            onProgress(48, "Transcribing offline on device ($threads CPU threads)...")

            val collected = mutableListOf<TranscriptSegment>()
            val listener = object : WhisperListener {
                override fun onProgress(percent: Int) {
                    val mapped = 48 + ((percent * 50) / 100)
                    onProgress(mapped.coerceIn(48, 98), "Transcribing on device ($percent%)...")
                }

                override fun onSegment(startMs: Long, endMs: Long, text: String) {
                    val cleaned = text.replace("\n", " ").trim()
                    if (cleaned.isNotEmpty()) {
                        collected.add(
                            TranscriptSegment(
                                start = startMs / 1000.0,
                                end = endMs / 1000.0,
                                text = cleaned,
                            )
                        )
                    }
                }
            }

            val cleanLang = language?.trim()?.lowercase()?.ifEmpty { null }
            val result = nativeTranscribe(contextPtr, samples, threads, cleanLang, listener)
            if (result.startsWith("ERROR|")) {
                throw IllegalStateException(result.removePrefix("ERROR|"))
            }
            val detected = result.removePrefix("OK|").ifBlank { cleanLang ?: "auto" }
            WhisperResult(segments = collected, detectedLanguage = detected)
        }
    }

    fun release() {
        val ptr = contextPtr
        if (ptr != 0L) {
            contextPtr = 0L
            nativeFreeContext(ptr)
        }
    }
}
