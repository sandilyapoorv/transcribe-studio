from __future__ import annotations

import threading
import wave
from pathlib import Path
from typing import Callable, Optional

import numpy as np
from faster_whisper import WhisperModel

from .config import ALLOWED_MODELS, DEFAULT_MODEL
from .media import format_timestamp
from .models import TranscriptSegment

_model_lock = threading.Lock()
_model_cache: dict[str, WhisperModel] = {}


def normalize_model_name(model_name: Optional[str]) -> str:
    candidate = (model_name or DEFAULT_MODEL).strip().lower()
    if candidate not in ALLOWED_MODELS:
        return DEFAULT_MODEL if DEFAULT_MODEL in ALLOWED_MODELS else "base"
    return candidate


def get_whisper_model(model_name: str) -> WhisperModel:
    """Lazy-load and cache local faster-whisper models on CPU with int8 quantization."""
    name = normalize_model_name(model_name)
    with _model_lock:
        if name not in _model_cache:
            _model_cache[name] = WhisperModel(
                name,
                device="cpu",
                compute_type="int8",
                cpu_threads=0,
            )
        return _model_cache[name]


def build_transcript_texts(segments: list[TranscriptSegment]) -> tuple[str, str]:
    plain_lines = [seg.text.strip() for seg in segments if seg.text.strip()]
    ts_lines = [
        f"[{format_timestamp(seg.start)}] {seg.text.strip()}"
        for seg in segments
        if seg.text.strip()
    ]
    return "\n".join(plain_lines), "\n".join(ts_lines)


def _load_wav_as_float32(wav_path: Path) -> np.ndarray:
    """Read 16 kHz mono PCM16 WAV into a normalized float32 numpy array (bypasses PyAV version quirks)."""
    with wave.open(str(wav_path), "rb") as wf:
        if wf.getnchannels() != 1 or wf.getsampwidth() != 2 or wf.getframerate() != 16000:
            raise ValueError(
                f"Expected 16 kHz mono PCM16 WAV, got {wf.getframerate()}Hz, "
                f"{wf.getnchannels()}ch, {wf.getsampwidth() * 8}-bit."
            )
        pcm = wf.readframes(wf.getnframes())
    return np.frombuffer(pcm, dtype=np.int16).astype(np.float32) / 32768.0


def transcribe_wav(
    wav_path: Path,
    model_name: str = "base",
    language: Optional[str] = None,
    duration_seconds: Optional[float] = None,
    on_progress: Optional[Callable[[int, str], None]] = None,
) -> tuple[list[TranscriptSegment], str, float]:
    """Run local faster-whisper transcription on a 16 kHz mono WAV file."""
    resolved_model = normalize_model_name(model_name)
    if on_progress:
        on_progress(35, f"Loading local Whisper '{resolved_model}' model")

    model = get_whisper_model(resolved_model)

    if on_progress:
        on_progress(45, "Transcribing audio locally")

    audio_array = _load_wav_as_float32(wav_path)
    lang = language.strip().lower() if language and language.strip() else None
    segments_iter, info = model.transcribe(
        audio_array,
        language=lang,
        vad_filter=True,
        vad_parameters={"min_silence_duration_ms": 500},
        beam_size=5,
    )

    total_duration = duration_seconds or getattr(info, "duration", 0.0) or 0.0
    collected: list[TranscriptSegment] = []

    for seg in segments_iter:
        text = seg.text.strip()
        if not text:
            continue
        collected.append(
            TranscriptSegment(
                start=round(float(seg.start), 2),
                end=round(float(seg.end), 2),
                text=text,
            )
        )
        if on_progress and total_duration > 0:
            ratio = min(1.0, float(seg.end) / total_duration)
            pct = 45 + int(ratio * 50)
            on_progress(min(95, pct), f"Transcribing ({format_timestamp(seg.end)} / {format_timestamp(total_duration)})")

    detected_lang = getattr(info, "language", None) or lang or "unknown"
    final_duration = float(getattr(info, "duration", None) or total_duration or 0.0)
    return collected, detected_lang, round(final_duration, 2)
