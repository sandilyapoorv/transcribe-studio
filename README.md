# Transcribe Studio — 100% Standalone Android App

A native Android college mini-project that converts **any YouTube video link** or **local audio/video file** into a downloadable `.txt` transcript — running **100% inside the phone APK** with **no laptop, no backend server, no cloud AI APIs, and no API keys**.

## Key Features

- **Completely Self-Contained APK:**
  - Bundled `whisper.cpp` C++ inference engine compiled natively for `arm64-v8a` via Android NDK 27 + CMake.
  - Bundled quantized multilingual model (`ggml-base-q5_1.bin`, ~57 MB) stored uncompressed in `assets/models/`.
  - Local audio/video files work **100% offline** (even in Airplane Mode).
- **YouTube Link → `.txt` (Direct On-Device):**
  - Supports `youtube.com/watch?v=`, `youtu.be/`, `shorts/`, `live/`, `embed/`, bare 11-char IDs, and direct **Share → Transcribe Studio** from the YouTube app.
  - Fast path: fetches existing YouTube captions directly via the YouTube InnerTube `/youtubei/v1/player` API (`ANDROID` / `IOS` clients) and parses XML/JSON3 timedtext.
  - Audio fallback: downloads the direct `audio/mp4` (or `audio/webm`) stream right onto the phone, decodes it to 16 kHz mono PCM via Android's `MediaExtractor` + `MediaCodec`, and transcribes it on-device with `whisper.cpp`.
- **Local Audio / Video → `.txt` (Offline):**
  - Uses Android's Storage Access Framework (`OpenDocument`) for MP3, WAV, M4A, AAC, OGG, FLAC, MP4, MKV, MOV, WebM — plus `ACTION_SEND` share sheet support.
- **Built-in Transcript Viewer & Offline Library:**
  - Search with match count & highlighting, toggle `[MM:SS]` timestamps, **Copy**, **Save `.txt`** (`CreateDocument`), and **Share `.txt`** (`FileProvider`).
  - All completed transcripts are persisted locally in the **Library** tab.

## Viva Talking Points

- **Zero backend / zero cloud AI:** Every step executes on the phone itself — no laptop server, no ChatGPT/Gemini/OpenAI API calls, and no API keys.
- **Native C++ integration (JNI):** `whisper_jni.cpp` bridges Kotlin Coroutines to `whisper.cpp` (`ggml` CPU backend) with live progress callbacks and 16 KB ELF page-size alignment for Android 15+.
- **Pure Android audio pipeline:** `AudioDecoder.kt` uses `MediaExtractor` + `MediaCodec` to decode any supported container/codec, downmixes stereo to mono, and linearly resamples to 16 kHz normalized `FloatArray` samples directly for Whisper.
- **Modern scoped storage:** Uses `OpenDocument`, `CreateDocument`, and `FileProvider` — no broad legacy storage permissions required.

## Installing the Release APK

Signed APK path: `android/app/build/outputs/apk/release/app-release.apk`

- **Via USB (ADB):**
  ```bash
  adb install -r android/app/build/outputs/apk/release/app-release.apk
  ```
- **Or copy/send `app-release.apk` directly to your phone** and tap to install (enable "Install unknown apps" if prompted).

## Building from Source

```bash
git clone --recurse-submodules https://github.com/sandilyapoorv/transcribe-studio.git
cd transcribe-studio

# Download the quantized multilingual Whisper model into assets (~57 MB)
curl -fL -o android/app/src/main/assets/models/ggml-base-q5_1.bin \
  https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin

# Optional: configure release signing (see android/keystore.properties.example)
cd android
gradle --no-daemon assembleRelease
```

*(Requires JDK 17, Android SDK 35, NDK `27.1.12297006`, and CMake `3.22.1`.)*

> **Note:** The `backend/` folder contains an optional legacy Python FastAPI + `faster-whisper` local server kept for reference. The Android app itself is 100% standalone and does not require it.
