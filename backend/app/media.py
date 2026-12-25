from __future__ import annotations

import subprocess
from pathlib import Path
from typing import Optional


def probe_duration(media_path: Path) -> Optional[float]:
    """Return media duration in seconds using ffprobe, or None if unavailable."""
    cmd = [
        "ffprobe",
        "-v",
        "error",
        "-show_entries",
        "format=duration",
        "-of",
        "default=noprint_wrappers=1:nokey=1",
        str(media_path),
    ]
    try:
        result = subprocess.run(cmd, capture_output=True, text=True, check=True, timeout=30)
        value = result.stdout.strip()
        if not value or value == "N/A":
            return None
        return max(0.0, float(value))
    except (subprocess.SubprocessError, ValueError):
        return None


def convert_to_wav_16k_mono(input_path: Path, output_path: Path) -> Path:
    """Extract audio from any video/audio file into 16 kHz mono PCM WAV for Whisper."""
    output_path.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        "ffmpeg",
        "-y",
        "-i",
        str(input_path),
        "-vn",
        "-ac",
        "1",
        "-ar",
        "16000",
        "-acodec",
        "pcm_s16le",
        str(output_path),
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=600)
    if proc.returncode != 0 or not output_path.exists() or output_path.stat().st_size == 0:
        err = (proc.stderr or proc.stdout or "Unknown ffmpeg error").strip()
        raise RuntimeError(f"Audio extraction failed: {err[-400:]}")
    return output_path


def format_timestamp(seconds: float) -> str:
    total = max(0, int(seconds))
    hours, rem = divmod(total, 3600)
    minutes, secs = divmod(rem, 60)
    if hours > 0:
        return f"{hours:02d}:{minutes:02d}:{secs:02d}"
    return f"{minutes:02d}:{secs:02d}"
