from __future__ import annotations

import math
import struct
import time
import wave
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.media import convert_to_wav_16k_mono, format_timestamp, probe_duration
from app.youtube import extract_video_id

client = TestClient(app)


@pytest.mark.parametrize(
    "raw,expected",
    [
        ("dQw4w9WgXcQ", "dQw4w9WgXcQ"),
        ("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "dQw4w9WgXcQ"),
        ("https://youtu.be/dQw4w9WgXcQ?t=42", "dQw4w9WgXcQ"),
        ("https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123", "dQw4w9WgXcQ"),
        ("https://www.youtube.com/shorts/dQw4w9WgXcQ", "dQw4w9WgXcQ"),
        ("https://www.youtube.com/embed/dQw4w9WgXcQ", "dQw4w9WgXcQ"),
        ("https://www.youtube.com/live/dQw4w9WgXcQ", "dQw4w9WgXcQ"),
    ],
)
def test_extract_video_id_valid(raw: str, expected: str) -> None:
    assert extract_video_id(raw) == expected


def test_extract_video_id_invalid() -> None:
    with pytest.raises(ValueError):
        extract_video_id("https://example.com/watch?v=dQw4w9WgXcQ")
    with pytest.raises(ValueError):
        extract_video_id("not-a-link")


def test_format_timestamp() -> None:
    assert format_timestamp(0) == "00:00"
    assert format_timestamp(65.9) == "01:05"
    assert format_timestamp(3661) == "01:01:01"


def test_health_endpoint() -> None:
    resp = client.get("/health")
    assert resp.status_code == 200
    data = resp.json()
    assert data["status"] == "ok"
    assert data["ffmpeg_available"] is True
    assert "base" in data["available_models"]


def test_invalid_youtube_returns_400() -> None:
    resp = client.post("/transcribe/youtube", json={"url": "https://vimeo.com/123456"})
    assert resp.status_code == 400


def test_ffmpeg_conversion_and_duration(tmp_path: Path) -> None:
    src = tmp_path / "tone.wav"
    dst = tmp_path / "out_16k.wav"
    sample_rate = 44100
    duration = 1.0
    with wave.open(str(src), "w") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        frames = bytearray()
        for i in range(int(sample_rate * duration)):
            val = int(16000 * math.sin(2 * math.pi * 440 * i / sample_rate))
            frames.extend(struct.pack("<hh", val, val))
        wf.writeframes(bytes(frames))

    convert_to_wav_16k_mono(src, dst)
    assert dst.exists() and dst.stat().st_size > 0
    probed = probe_duration(dst)
    assert probed is not None and 0.9 <= probed <= 1.1


def test_youtube_captions_end_to_end() -> None:
    # Rick Astley / standard public video with captions or fallback test
    resp = client.post(
        "/transcribe/youtube",
        json={
            "url": "https://www.youtube.com/watch?v=jNQXAC9IVRw",  # "Me at the zoo" (19s)
            "model": "tiny",
            "include_timestamps": True,
            "prefer_captions": True,
        },
    )
    assert resp.status_code == 202
    job_id = resp.json()["id"]

    deadline = time.time() + 120
    final_data = None
    while time.time() < deadline:
        poll = client.get(f"/jobs/{job_id}")
        assert poll.status_code == 200
        final_data = poll.json()
        if final_data["status"] in ("completed", "failed"):
            break
        time.sleep(1.5)

    assert final_data is not None
    assert final_data["status"] == "completed", f"Job failed: {final_data.get('error')}"
    assert final_data["word_count"] > 0
    assert final_data["transcript_text"]

    txt_resp = client.get(f"/jobs/{job_id}/transcript.txt")
    assert txt_resp.status_code == 200
    assert "text/plain" in txt_resp.headers["content-type"]
    assert len(txt_resp.text.strip()) > 0

    # Clean up test job
    del_resp = client.delete(f"/jobs/{job_id}")
    assert del_resp.status_code == 200
