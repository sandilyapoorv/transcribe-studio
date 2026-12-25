from __future__ import annotations

import shutil
import uuid
from pathlib import Path
from typing import Optional

from fastapi import FastAPI, File, Form, HTTPException, Query, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, HTMLResponse, PlainTextResponse

from .config import ALLOWED_MODELS, APK_PATH, DEFAULT_MODEL, MAX_UPLOAD_MB, UPLOADS_DIR, ffmpeg_available, get_lan_ip
from .jobs import JobManager, safe_filename
from .models import HealthResponse, JobResponse, JobSummary, YouTubeRequest

app = FastAPI(
    title="Transcribe Studio API",
    description="Local self-hosted YouTube & media transcription server using yt-dlp, FFmpeg, and faster-whisper (no cloud AI APIs).",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

job_manager = JobManager()


@app.get("/", response_class=HTMLResponse)
def index() -> str:
    lan_ip = get_lan_ip()
    apk_link = (
        '<p><a href="/download/apk" style="display:inline-block;padding:12px 20px;background:#4F46E5;color:#fff;'
        'border-radius:10px;text-decoration:none;font-weight:600;">Download Android Release APK</a></p>'
        if APK_PATH.exists()
        else "<p><em>Release APK not built yet.</em></p>"
    )
    return f"""
    <html>
      <head><title>Transcribe Studio Backend</title></head>
      <body style="font-family:system-ui,sans-serif;max-width:640px;margin:48px auto;padding:0 20px;color:#111;">
        <h1>Transcribe Studio Backend</h1>
        <p>Status: <strong style="color:#16a34a;">Running locally (no cloud AI API)</strong></p>
        <p>Server URL for Android app: <code>http://{lan_ip}:8000</code></p>
        {apk_link}
        <p>API docs: <a href="/docs">/docs</a></p>
      </body>
    </html>
    """


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    return HealthResponse(
        status="ok",
        engine="faster-whisper + yt-dlp + ffmpeg (local)",
        default_model=DEFAULT_MODEL,
        available_models=list(ALLOWED_MODELS),
        ffmpeg_available=ffmpeg_available(),
        lan_ip=get_lan_ip(),
        apk_available=APK_PATH.exists(),
    )


@app.post("/transcribe/youtube", response_model=JobResponse, status_code=202)
def transcribe_youtube(payload: YouTubeRequest) -> JobResponse:
    try:
        return job_manager.create_youtube_job(
            raw_url=payload.url,
            model=payload.model,
            language=payload.language,
            include_timestamps=payload.include_timestamps,
            prefer_captions=payload.prefer_captions,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.post("/transcribe/file", response_model=JobResponse, status_code=202)
def transcribe_file(
    file: UploadFile = File(...),
    model: str = Form(default=DEFAULT_MODEL),
    language: Optional[str] = Form(default=None),
    include_timestamps: bool = Form(default=False),
) -> JobResponse:
    original_name = Path(file.filename or "upload.bin").name
    ext = Path(original_name).suffix or ".bin"
    dest = UPLOADS_DIR / f"{uuid.uuid4().hex}{ext}"
    max_bytes = MAX_UPLOAD_MB * 1024 * 1024
    written = 0

    try:
        with dest.open("wb") as out:
            while True:
                chunk = file.file.read(1024 * 1024)
                if not chunk:
                    break
                written += len(chunk)
                if written > max_bytes:
                    raise HTTPException(
                        status_code=413,
                        detail=f"File exceeds {MAX_UPLOAD_MB} MB limit.",
                    )
                out.write(chunk)
    except HTTPException:
        dest.unlink(missing_ok=True)
        raise
    except Exception as exc:
        dest.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail=f"Failed to save upload: {exc}") from exc
    finally:
        file.file.close()

    if written == 0:
        dest.unlink(missing_ok=True)
        raise HTTPException(status_code=400, detail="Uploaded file is empty.")

    return job_manager.create_file_job(
        uploaded_path=dest,
        original_filename=original_name,
        model=model,
        language=language,
        include_timestamps=include_timestamps,
    )


@app.get("/jobs", response_model=list[JobSummary])
def list_jobs() -> list[JobSummary]:
    return job_manager.list_jobs()


@app.get("/jobs/{job_id}", response_model=JobResponse)
def get_job(job_id: str) -> JobResponse:
    job = job_manager.get_job(job_id)
    if not job:
        raise HTTPException(status_code=404, detail="Job not found.")
    return job


@app.get("/jobs/{job_id}/transcript.txt", response_class=PlainTextResponse)
def download_transcript(
    job_id: str,
    timestamps: Optional[bool] = Query(default=None, description="Override timestamp inclusion"),
) -> PlainTextResponse:
    job = job_manager.get_job(job_id)
    if not job:
        raise HTTPException(status_code=404, detail="Job not found.")
    if job.status != "completed":
        raise HTTPException(status_code=409, detail="Transcription is not completed yet.")

    use_ts = job.include_timestamps if timestamps is None else timestamps
    content = job.timestamped_text if use_ts else job.plain_text
    if content is None:
        content = job.transcript_text or ""

    filename = safe_filename(job.title)
    return PlainTextResponse(
        content=content,
        media_type="text/plain; charset=utf-8",
        headers={"Content-Disposition": f'attachment; filename="{filename}"'},
    )


@app.delete("/jobs/{job_id}")
def delete_job(job_id: str) -> dict[str, bool]:
    deleted = job_manager.delete_job(job_id)
    if not deleted:
        raise HTTPException(status_code=404, detail="Job not found.")
    return {"deleted": True}


@app.get("/download/apk")
def download_apk() -> FileResponse:
    if not APK_PATH.exists():
        raise HTTPException(status_code=404, detail="Release APK not found on server.")
    return FileResponse(
        path=APK_PATH,
        media_type="application/vnd.android.package-archive",
        filename="TranscribeStudio-release.apk",
    )
