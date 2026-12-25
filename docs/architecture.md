# System Architecture — Transcribe Studio (Standalone Android)

```mermaid
flowchart TD
    A["User Input (Android App)"] --> B{"Source Type"}
    B -->|"YouTube URL / Share Intent"| C["YouTubeExtractor (InnerTube ANDROID/IOS API)"]
    B -->|"Local Audio / Video File"| D["SAF OpenDocument / Share Intent"]
    C -->|"Captions available & enabled"| E["XML / JSON3 Caption Parser"]
    C -->|"Fallback / Audio mode"| F["Direct Audio Stream Download (OkHttp)"]
    F --> G["AudioDecoder (MediaExtractor + MediaCodec + 16 kHz Resampler)"]
    D --> G
    G --> H["WhisperBridge (JNI) -> whisper.cpp (C++ NDK, arm64-v8a)"]
    I["Bundled ggml-base-q5_1.bin (~57 MB in assets)"] --> H
    E --> J["Segment Formatter (plain + [MM:SS] text)"]
    H --> J
    J --> K["Offline Library (JSON + .txt) & Viewer"]
    K --> L["Copy / Save .txt (SAF) / Share .txt (FileProvider)"]
```

## On-Device Modules

| Module | Path | Responsibility |
|--------|------|----------------|
| **Whisper Native (C++)** | `android/app/src/main/cpp/whisper_jni.cpp` | JNI bridge to `whisper.cpp` (`ggml` CPU inference, multi-threaded, 16 KB page aligned) |
| **WhisperBridge** | `engine/WhisperBridge.kt` | Extracts bundled `ggml-base-q5_1.bin` once, runs off-UI inference with live progress |
| **AudioDecoder** | `engine/AudioDecoder.kt` | Decodes MP3/WAV/M4A/AAC/OGG/FLAC/MP4/MKV/WebM via `MediaExtractor` + `MediaCodec`, downmixes to mono, resamples to 16 kHz `FloatArray` |
| **YouTubeExtractor** | `engine/YouTubeExtractor.kt` | Parses video IDs, queries YouTube InnerTube (`ANDROID`/`IOS`), downloads captions or audio stream |
| **HistoryStore** | `data/HistoryStore.kt` | Persists completed transcripts offline on device and prepares shareable `.txt` files |
| **Compose UI** | `ui/screens/*.kt` | Material 3 UI: Home, Transcript Viewer (search + timestamps + export), Offline Library, Engine Info |

## Privacy & Constraints
- **Zero server required:** Audio/video files never leave the phone (works in Airplane Mode).
- **Zero cloud AI:** Uses open-source `whisper.cpp` locally with the bundled quantized `base-q5_1` model.
- **Target ABI:** `arm64-v8a` (standard on modern Android phones).
- **Signed Release:** RSA-2048 keystore (`android/keystore/release.jks`).
