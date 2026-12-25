from __future__ import annotations

import re
from pathlib import Path
from typing import Callable, Optional
from urllib.parse import parse_qs, urlparse

import yt_dlp

from .models import TranscriptSegment

_VIDEO_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
_YOUTUBE_HOSTS = {
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtu.be",
    "www.youtu.be",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
}


def extract_video_id(raw_input: str) -> str:
    """Parse a YouTube video ID from standard, short, shorts, live, embed, or bare ID inputs."""
    value = raw_input.strip()
    if _VIDEO_ID_RE.match(value):
        return value

    if not value.startswith(("http://", "https://")):
        value = "https://" + value

    parsed = urlparse(value)
    host = (parsed.hostname or "").lower()
    if host not in _YOUTUBE_HOSTS:
        raise ValueError("Please enter a valid YouTube video URL or 11-character video ID.")

    if host.endswith("youtu.be"):
        candidate = parsed.path.strip("/").split("/")[0]
        if _VIDEO_ID_RE.match(candidate):
            return candidate

    query_id = parse_qs(parsed.query).get("v", [None])[0]
    if query_id and _VIDEO_ID_RE.match(query_id):
        return query_id

    parts = [p for p in parsed.path.split("/") if p]
    for marker in ("shorts", "embed", "live", "v"):
        if marker in parts:
            idx = parts.index(marker)
            if idx + 1 < len(parts) and _VIDEO_ID_RE.match(parts[idx + 1]):
                return parts[idx + 1]

    raise ValueError("Could not find a YouTube video ID in that link.")


def canonical_youtube_url(video_id: str) -> str:
    return f"https://www.youtube.com/watch?v={video_id}"


def fetch_video_metadata(video_id: str) -> tuple[str, Optional[float]]:
    """Fetch basic title and duration via yt-dlp without downloading media."""
    opts = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "noplaylist": True,
    }
    try:
        with yt_dlp.YoutubeDL(opts) as ydl:
            info = ydl.extract_info(canonical_youtube_url(video_id), download=False)
            title = info.get("title") or f"YouTube Video ({video_id})"
            duration = info.get("duration")
            return str(title), float(duration) if duration is not None else None
    except Exception:
        return f"YouTube Video ({video_id})", None


def fetch_youtube_captions(
    video_id: str,
    preferred_language: Optional[str] = None,
) -> Optional[tuple[list[TranscriptSegment], str]]:
    """Try grabbing existing YouTube captions (compatible with youtube-transcript-api v0.6 and v1.x)."""
    try:
        from youtube_transcript_api import YouTubeTranscriptApi
    except ImportError:
        return None

    languages = [preferred_language.strip().lower()] if preferred_language else ["en", "en-US", "en-GB", "hi"]

    try:
        api = YouTubeTranscriptApi()
        if hasattr(api, "list"):
            transcript_list = api.list(video_id)
            selected = None
            try:
                selected = transcript_list.find_transcript(languages)
            except Exception:
                # Fall back to the first available transcript if preferred languages aren't present
                for item in transcript_list:
                    selected = item
                    break
            if selected is None:
                return None
            raw_items = selected.fetch()
            detected_lang = getattr(selected, "language_code", None) or languages[0]
        else:
            raw_items = YouTubeTranscriptApi.get_transcript(video_id, languages=languages)
            detected_lang = languages[0]

        segments: list[TranscriptSegment] = []
        for item in raw_items:
            if isinstance(item, dict):
                start = float(item.get("start", 0.0))
                dur = float(item.get("duration", 0.0))
                text = str(item.get("text", "")).replace("\n", " ").strip()
            else:
                start = float(getattr(item, "start", 0.0))
                dur = float(getattr(item, "duration", 0.0))
                text = str(getattr(item, "text", "")).replace("\n", " ").strip()
            if text:
                segments.append(
                    TranscriptSegment(start=round(start, 2), end=round(start + max(dur, 0.0), 2), text=text)
                )

        if not segments:
            return None
        return segments, detected_lang
    except Exception:
        return None


def download_youtube_audio(
    video_id: str,
    output_dir: Path,
    on_progress: Optional[Callable[[int, str], None]] = None,
) -> tuple[Path, str, Optional[float]]:
    """Download the best audio stream for a YouTube video using yt-dlp."""
    output_dir.mkdir(parents=True, exist_ok=True)
    out_template = str(output_dir / f"{video_id}.%(ext)s")

    def hook(data: dict) -> None:
        if not on_progress:
            return
        status = data.get("status")
        if status == "downloading":
            total = data.get("total_bytes") or data.get("total_bytes_estimate") or 0
            downloaded = data.get("downloaded_bytes") or 0
            if total > 0:
                pct = 10 + int((downloaded / total) * 20)
                on_progress(min(30, pct), f"Downloading YouTube audio ({int((downloaded / total) * 100)}%)")
            else:
                on_progress(18, "Downloading YouTube audio")
        elif status == "finished":
            on_progress(31, "Audio download complete")

    opts = {
        "format": "bestaudio/best",
        "outtmpl": out_template,
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "progress_hooks": [hook],
        "retries": 3,
        "fragment_retries": 3,
    }

    with yt_dlp.YoutubeDL(opts) as ydl:
        info = ydl.extract_info(canonical_youtube_url(video_id), download=True)
        title = str(info.get("title") or f"YouTube Video ({video_id})")
        duration = float(info["duration"]) if info.get("duration") is not None else None
        prepared = Path(ydl.prepare_filename(info))

    if prepared.exists() and prepared.stat().st_size > 0:
        return prepared, title, duration

    matches = sorted(output_dir.glob(f"{video_id}.*"), key=lambda p: p.stat().st_mtime, reverse=True)
    if matches:
        return matches[0], title, duration

    raise RuntimeError("yt-dlp finished without creating an audio file.")
