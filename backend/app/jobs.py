from __future__ import annotations

import json
import re
import shutil
import threading
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path
from typing import Optional

from .config import JOBS_FILE, TRANSCRIPTS_DIR, WORK_DIR
from .media import convert_to_wav_16k_mono, probe_duration
from .models import JobResponse, JobSummary, TranscriptSegment
from .transcriber import build_transcript_texts, normalize_model_name, transcribe_wav
from .youtube import (
    canonical_youtube_url,
    download_youtube_audio,
    extract_video_id,
    fetch_video_metadata,
    fetch_youtube_captions,
)


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def safe_filename(title: str) -> str:
    cleaned = re.sub(r"[^A-Za-z0-9._-]+", "_", title.strip())
    cleaned = cleaned.strip("._-")
    return (cleaned[:80] or "transcript") + ".txt"


class JobManager:
    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._jobs: dict[str, JobResponse] = {}
        self._executor = ThreadPoolExecutor(max_workers=2, thread_name_prefix="transcribe")
        self._load()

    def _load(self) -> None:
        if not JOBS_FILE.exists():
            return
        try:
            raw = json.loads(JOBS_FILE.read_text(encoding="utf-8"))
            for item in raw:
                job = JobResponse.model_validate(item)
                # Mark jobs that were interrupted by a server restart
                if job.status in ("queued", "processing"):
                    job.status = "failed"
                    job.stage = "Interrupted"
                    job.error = "Server restarted while this job was running."
                self._jobs[job.id] = job
        except Exception:
            self._jobs = {}

    def _persist_locked(self) -> None:
        payload = [job.model_dump() for job in self._jobs.values()]
        tmp = JOBS_FILE.with_suffix(".tmp")
        tmp.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(JOBS_FILE)

    def _update(self, job_id: str, **fields) -> None:
        with self._lock:
            job = self._jobs.get(job_id)
            if not job:
                return
            for k, v in fields.items():
                setattr(job, k, v)
            job.updated_at = _now_iso()
            self._persist_locked()

    def _save_transcript_file(self, job_id: str, text: str) -> Path:
        path = TRANSCRIPTS_DIR / f"{job_id}.txt"
        path.write_text(text, encoding="utf-8")
        return path

    def _finish_job(
        self,
        job_id: str,
        title: str,
        method: str,
        model_used: Optional[str],
        language: str,
        duration_seconds: Optional[float],
        segments: list[TranscriptSegment],
        include_timestamps: bool,
    ) -> None:
        plain_text, ts_text = build_transcript_texts(segments)
        selected_text = ts_text if include_timestamps else plain_text
        words = len(plain_text.split())
        self._save_transcript_file(job_id, selected_text)
        self._update(
            job_id,
            title=title,
            status="completed",
            stage="Completed",
            progress=100,
            method=method,
            model=model_used,
            language=language,
            duration_seconds=round(duration_seconds, 2) if duration_seconds is not None else None,
            word_count=words,
            transcript_text=selected_text,
            plain_text=plain_text,
            timestamped_text=ts_text,
            segments=segments,
            error=None,
        )

    def create_youtube_job(
        self,
        raw_url: str,
        model: str,
        language: Optional[str],
        include_timestamps: bool,
        prefer_captions: bool,
    ) -> JobResponse:
        video_id = extract_video_id(raw_url)
        resolved_model = normalize_model_name(model)
        job_id = uuid.uuid4().hex[:12]
        now = _now_iso()
        job = JobResponse(
            id=job_id,
            source_type="youtube",
            source_label=canonical_youtube_url(video_id),
            title=f"YouTube Video ({video_id})",
            status="queued",
            stage="Queued",
            progress=2,
            model=resolved_model,
            include_timestamps=include_timestamps,
            created_at=now,
            updated_at=now,
        )
        with self._lock:
            self._jobs[job_id] = job
            self._persist_locked()

        self._executor.submit(
            self._run_youtube_job,
            job_id,
            video_id,
            resolved_model,
            language,
            include_timestamps,
            prefer_captions,
        )
        return job

    def create_file_job(
        self,
        uploaded_path: Path,
        original_filename: str,
        model: str,
        language: Optional[str],
        include_timestamps: bool,
    ) -> JobResponse:
        resolved_model = normalize_model_name(model)
        job_id = uuid.uuid4().hex[:12]
        now = _now_iso()
        title = Path(original_filename).stem.replace("_", " ").strip() or original_filename
        job = JobResponse(
            id=job_id,
            source_type="file",
            source_label=original_filename,
            title=title,
            status="queued",
            stage="Queued",
            progress=2,
            model=resolved_model,
            include_timestamps=include_timestamps,
            created_at=now,
            updated_at=now,
        )
        with self._lock:
            self._jobs[job_id] = job
            self._persist_locked()

        self._executor.submit(
            self._run_file_job,
            job_id,
            uploaded_path,
            title,
            resolved_model,
            language,
            include_timestamps,
        )
        return job

    def _run_youtube_job(
        self,
        job_id: str,
        video_id: str,
        model_name: str,
        language: Optional[str],
        include_timestamps: bool,
        prefer_captions: bool,
    ) -> None:
        job_work_dir = WORK_DIR / job_id
        try:
            self._update(job_id, status="processing", stage="Fetching YouTube video info", progress=6)
            title, duration = fetch_video_metadata(video_id)
            self._update(job_id, title=title, duration_seconds=duration)

            if prefer_captions:
                self._update(job_id, stage="Checking YouTube captions", progress=12)
                caption_result = fetch_youtube_captions(video_id, language)
                if caption_result is not None:
                    segments, detected_lang = caption_result
                    est_duration = duration or (segments[-1].end if segments else None)
                    self._finish_job(
                        job_id=job_id,
                        title=title,
                        method="youtube-captions",
                        model_used=None,
                        language=detected_lang,
                        duration_seconds=est_duration,
                        segments=segments,
                        include_timestamps=include_timestamps,
                    )
                    return

            self._update(job_id, stage="Downloading YouTube audio", progress=14)
            audio_path, dl_title, dl_duration = download_youtube_audio(
                video_id,
                job_work_dir,
                on_progress=lambda pct, msg: self._update(job_id, progress=pct, stage=msg),
            )
            title = dl_title or title
            duration = dl_duration or duration or probe_duration(audio_path)

            self._update(job_id, title=title, stage="Converting audio to 16 kHz mono WAV", progress=32)
            wav_path = job_work_dir / "audio.wav"
            convert_to_wav_16k_mono(audio_path, wav_path)

            segments, detected_lang, final_duration = transcribe_wav(
                wav_path,
                model_name=model_name,
                language=language,
                duration_seconds=duration,
                on_progress=lambda pct, msg: self._update(job_id, progress=pct, stage=msg),
            )
            self._finish_job(
                job_id=job_id,
                title=title,
                method=f"faster-whisper ({model_name})",
                model_used=model_name,
                language=detected_lang,
                duration_seconds=final_duration or duration,
                segments=segments,
                include_timestamps=include_timestamps,
            )
        except Exception as exc:
            self._update(job_id, status="failed", stage="Failed", error=str(exc))
        finally:
            shutil.rmtree(job_work_dir, ignore_errors=True)

    def _run_file_job(
        self,
        job_id: str,
        uploaded_path: Path,
        title: str,
        model_name: str,
        language: Optional[str],
        include_timestamps: bool,
    ) -> None:
        job_work_dir = WORK_DIR / job_id
        try:
            self._update(job_id, status="processing", stage="Inspecting media file", progress=10)
            duration = probe_duration(uploaded_path)

            self._update(job_id, stage="Extracting 16 kHz mono WAV via FFmpeg", progress=22)
            wav_path = job_work_dir / "audio.wav"
            convert_to_wav_16k_mono(uploaded_path, wav_path)
            if duration is None:
                duration = probe_duration(wav_path)

            segments, detected_lang, final_duration = transcribe_wav(
                wav_path,
                model_name=model_name,
                language=language,
                duration_seconds=duration,
                on_progress=lambda pct, msg: self._update(job_id, progress=pct, stage=msg),
            )
            self._finish_job(
                job_id=job_id,
                title=title,
                method=f"faster-whisper ({model_name})",
                model_used=model_name,
                language=detected_lang,
                duration_seconds=final_duration or duration,
                segments=segments,
                include_timestamps=include_timestamps,
            )
        except Exception as exc:
            self._update(job_id, status="failed", stage="Failed", error=str(exc))
        finally:
            shutil.rmtree(job_work_dir, ignore_errors=True)
            try:
                uploaded_path.unlink(missing_ok=True)
            except OSError:
                pass

    def get_job(self, job_id: str) -> Optional[JobResponse]:
        with self._lock:
            job = self._jobs.get(job_id)
            return job.model_copy(deep=True) if job else None

    def list_jobs(self) -> list[JobSummary]:
        with self._lock:
            ordered = sorted(self._jobs.values(), key=lambda j: j.created_at, reverse=True)
            return [JobSummary(**j.model_dump(exclude={"transcript_text", "plain_text", "timestamped_text", "segments"})) for j in ordered]

    def delete_job(self, job_id: str) -> bool:
        with self._lock:
            if job_id not in self._jobs:
                return False
            del self._jobs[job_id]
            self._persist_locked()
        (TRANSCRIPTS_DIR / f"{job_id}.txt").unlink(missing_ok=True)
        return True
