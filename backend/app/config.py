from __future__ import annotations

import os
import shutil
import socket
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = Path(os.getenv("TRANSCRIBE_DATA_DIR", BASE_DIR / "data"))
UPLOADS_DIR = DATA_DIR / "uploads"
WORK_DIR = DATA_DIR / "work"
TRANSCRIPTS_DIR = DATA_DIR / "transcripts"
JOBS_FILE = DATA_DIR / "jobs.json"

DEFAULT_MODEL = os.getenv("WHISPER_MODEL", "base")
ALLOWED_MODELS = ("tiny", "base", "small")
MAX_UPLOAD_MB = int(os.getenv("MAX_UPLOAD_MB", "500"))
APK_PATH = Path(
    os.getenv(
        "APK_PATH",
        BASE_DIR.parent / "android" / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk",
    )
)

for directory in (DATA_DIR, UPLOADS_DIR, WORK_DIR, TRANSCRIPTS_DIR):
    directory.mkdir(parents=True, exist_ok=True)


def ffmpeg_available() -> bool:
    return shutil.which("ffmpeg") is not None and shutil.which("ffprobe") is not None


def get_lan_ip() -> str:
    """Best-effort detection of the laptop's LAN IPv4 address."""
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            sock.connect(("8.8.8.8", 80))
            return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"
