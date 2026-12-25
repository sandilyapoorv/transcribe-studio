from __future__ import annotations

from typing import Literal, Optional
from pydantic import BaseModel, Field

JobStatus = Literal["queued", "processing", "completed", "failed"]
SourceType = Literal["youtube", "file"]


class YouTubeRequest(BaseModel):
    url: str = Field(..., min_length=5, description="YouTube video URL or 11-char video ID")
    model: str = Field(default="base", description="Whisper model: tiny, base, or small")
    language: Optional[str] = Field(default=None, description="ISO language code or null for auto-detect")
    include_timestamps: bool = Field(default=False, description="Prefix lines with [MM:SS] timestamps")
    prefer_captions: bool = Field(
        default=True,
        description="Use YouTube captions when available for instant results; fallback to Whisper audio transcription",
    )


class TranscriptSegment(BaseModel):
    start: float
    end: float
    text: str


class JobResponse(BaseModel):
    id: str
    source_type: SourceType
    source_label: str
    title: str
    status: JobStatus
    stage: str
    progress: int = Field(ge=0, le=100)
    method: Optional[str] = None
    model: Optional[str] = None
    language: Optional[str] = None
    duration_seconds: Optional[float] = None
    word_count: int = 0
    include_timestamps: bool = False
    transcript_text: Optional[str] = None
    plain_text: Optional[str] = None
    timestamped_text: Optional[str] = None
    segments: list[TranscriptSegment] = Field(default_factory=list)
    error: Optional[str] = None
    created_at: str
    updated_at: str


class JobSummary(BaseModel):
    id: str
    source_type: SourceType
    source_label: str
    title: str
    status: JobStatus
    stage: str
    progress: int
    method: Optional[str] = None
    model: Optional[str] = None
    language: Optional[str] = None
    duration_seconds: Optional[float] = None
    word_count: int = 0
    include_timestamps: bool = False
    error: Optional[str] = None
    created_at: str
    updated_at: str


class HealthResponse(BaseModel):
    status: str
    engine: str
    default_model: str
    available_models: list[str]
    ffmpeg_available: bool
    lan_ip: str
    apk_available: bool
