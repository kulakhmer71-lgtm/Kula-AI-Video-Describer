"""Secure API foundation with an optional backend-only OpenAI transcription adapter."""
from __future__ import annotations

import hmac
import os
from typing import Annotated

from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, Request, UploadFile, status
from pydantic import BaseModel, ConfigDict, Field

from app.providers import NoProviderAvailable, PlannedProviderAdapter, ProviderName, ProviderRouter
from app.speech import TranscriptResult
from app.openai_speech import MAX_AUDIO_BYTES, OpenAISpeechAdapter, SpeechProviderError
from app.transcript_assembly import TranscriptAssemblyRequest, assemble_transcript_chunks
from app.khmer_translation import KhmerTranslationRequest, KhmerTranslationProviderError, OpenAIKhmerTranslationAdapter
from app.khmer_narration import (
    KhmerNarrationRequest,
    NarrationProviderError,
    OpenAIKhmerNarrationAdapter,
)

app = FastAPI(
    title="Kula AI Video Describer Backend",
    version="0.3.0",
    description="Secure API foundation with optional OpenAI speech transcription; other AI tasks remain unconfigured.",
)

MAX_REQUEST_BYTES = int(os.getenv("BACKEND_MAX_REQUEST_BYTES", "16384"))
MAX_AUDIO_REQUEST_BYTES = MAX_AUDIO_BYTES + 128 * 1024
MAX_NARRATION_REQUEST_BYTES = 64 * 1024
MAX_TRANSLATION_REQUEST_BYTES = 64 * 1024
CLOUD_CONSENT_NOTICE_VERSION = os.getenv("CLOUD_CONSENT_NOTICE_VERSION", "2026-12-24")
provider_router = ProviderRouter(adapters=[
    PlannedProviderAdapter(ProviderName.GEMINI),
    OpenAISpeechAdapter(),
    PlannedProviderAdapter(ProviderName.CLAUDE),
    PlannedProviderAdapter(ProviderName.OFFLINE),
])


class TaskType(str):
    VIDEO_ANALYSIS = "video_analysis"
    SPEECH_TRANSCRIPTION = "speech_transcription"
    KHMER_TRANSLATION = "khmer_translation"
    OCR = "ocr"
    KHMER_DUBBING = "khmer_dubbing"


class JobRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    task: str = Field(pattern="^(video_analysis|speech_transcription|khmer_translation|ocr|khmer_dubbing)$")
    client_request_id: str | None = Field(default=None, max_length=80)
    cloud_processing_consent: bool
    consent_notice_version: str = Field(min_length=1, max_length=32)


class RoutingPreviewRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    task: str = Field(pattern="^(video_analysis|speech_transcription|khmer_translation|ocr|khmer_dubbing)$")
    preferred_provider: ProviderName | None = None


def require_api_token(
    authorization: Annotated[str | None, Header()] = None,
) -> None:
    expected = os.getenv("BACKEND_API_TOKEN", "")
    if not expected:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"code": "backend_auth_not_configured"},
        )
    scheme, _, supplied = (authorization or "").partition(" ")
    if scheme.lower() != "bearer" or not supplied or not hmac.compare_digest(supplied, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail={"code": "invalid_or_missing_bearer_token"},
            headers={"WWW-Authenticate": "Bearer"},
        )


@app.middleware("http")
async def enforce_request_size(request: Request, call_next):
    # Authenticate API requests before reading or buffering their bodies. This
    # prevents unauthenticated clients from forcing the server to buffer large
    # audio uploads before the route-level dependency gets a chance to reject them.
    if request.url.path.startswith("/v1/"):
        try:
            require_api_token(request.headers.get("authorization"))
        except HTTPException as exc:
            from fastapi.responses import JSONResponse
            return JSONResponse(
                status_code=exc.status_code,
                content={"detail": exc.detail},
                headers=exc.headers,
            )

    content_length = request.headers.get("content-length")
    request_limit = (
        MAX_AUDIO_REQUEST_BYTES if request.url.path == "/v1/speech/transcribe"
        else MAX_NARRATION_REQUEST_BYTES if request.url.path == "/v1/narration/compose"
        else MAX_TRANSLATION_REQUEST_BYTES if request.url.path == "/v1/speech/translate-km"
        else MAX_REQUEST_BYTES
    )
    if request.url.path == "/v1/speech/transcribe" and not content_length:
        from fastapi.responses import JSONResponse
        return JSONResponse(status_code=411, content={"detail": {"code": "content_length_required"}})
    if content_length:
        try:
            if int(content_length) > request_limit:
                return await _too_large_response()
        except ValueError:
            return await _bad_length_response()
    body = await request.body()
    if len(body) > request_limit:
        return await _too_large_response()

    async def receive():
        return {"type": "http.request", "body": body, "more_body": False}

    request._receive = receive
    return await call_next(request)


async def _too_large_response():
    from fastapi.responses import JSONResponse
    return JSONResponse(status_code=413, content={"detail": {"code": "request_too_large"}})


async def _bad_length_response():
    from fastapi.responses import JSONResponse
    return JSONResponse(status_code=400, content={"detail": {"code": "invalid_content_length"}})


@app.get("/health")
async def health():
    return {"status": "ok", "service": "kula-ai-video-describer"}


@app.get("/v1/capabilities", dependencies=[Depends(require_api_token)])
async def capabilities():
    provider_status = {
        item.name.value: {
            "adapter_implemented": item.implemented,
            "supported_tasks": list(item.supported_tasks),
        }
        for item in provider_router.statuses()
    }
    openai_speech_ready = OpenAISpeechAdapter().is_configured
    openai_narration_ready = OpenAIKhmerNarrationAdapter().is_configured
    openai_translation_ready = OpenAIKhmerTranslationAdapter().is_configured
    provider_status["openai"] = {
        "adapter_implemented": openai_speech_ready or openai_narration_ready or openai_translation_ready,
        "supported_tasks": (["speech_transcription"] if openai_speech_ready else []) + (["khmer_narration"] if openai_narration_ready else []) + (["khmer_translation"] if openai_translation_ready else []),
        "speech_model": "gpt-transcribe" if openai_speech_ready else None,
        "narration_model": os.getenv("OPENAI_NARRATION_MODEL", "gpt-6.3-astra") if openai_narration_ready else None,
        "translation_model": os.getenv("OPENAI_TRANSLATION_MODEL", "gpt-6.3-astra") if openai_translation_ready else None,
        "word_timestamps": False,
        "speaker_diarization": False,
    }
    return {
        "backend_api": True,
        "provider_processing": openai_speech_ready or openai_narration_ready or openai_translation_ready,
        "providers": provider_status,
        "tasks": {
            "video_analysis": False,
            "speech_transcription": openai_speech_ready,
            "ocr": False,
            "khmer_dubbing": False,
            "khmer_narration": openai_narration_ready,
            "khmer_translation": openai_translation_ready,
        },
    }


@app.post("/v1/routing/preview", dependencies=[Depends(require_api_token)])
async def routing_preview(payload: RoutingPreviewRequest):
    """Preview routing only; this endpoint does not execute an AI task."""
    try:
        selected = provider_router.select(payload.task, payload.preferred_provider)
    except NoProviderAvailable:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"code": "no_provider_available", "task": payload.task},
        )
    return {"task": payload.task, "selected_provider": selected.name.value, "executed": False}



@app.post("/v1/speech/transcribe", dependencies=[Depends(require_api_token)])
async def transcribe_speech(
    file: UploadFile = File(...),
    languages: list[str] = Form(default=[], alias="languages[]"),
    chunk_start_ms: int = Form(default=0, ge=0),
    full_audio_duration_ms: int | None = Form(default=None, gt=0),
    cloud_processing_consent: bool = Form(...),
    consent_notice_version: str = Form(..., min_length=1, max_length=32),
):
    """Transcribe one bounded PCM16 WAV chunk; requires per-upload cloud consent."""
    if not cloud_processing_consent:
        await file.close()
        raise HTTPException(status_code=403, detail={"code": "cloud_processing_consent_required"})
    if consent_notice_version != CLOUD_CONSENT_NOTICE_VERSION:
        await file.close()
        raise HTTPException(status_code=409, detail={"code": "cloud_consent_notice_outdated"})
    audio_bytes = await file.read(MAX_AUDIO_BYTES + 1)
    await file.close()
    if not audio_bytes or len(audio_bytes) > MAX_AUDIO_BYTES:
        raise HTTPException(status_code=413, detail={"code": "audio_file_too_large_or_empty", "max_bytes": MAX_AUDIO_BYTES})
    adapter = OpenAISpeechAdapter()
    if not adapter.is_configured:
        raise HTTPException(status_code=503, detail={"code": "openai_speech_not_configured"})
    try:
        transcript = await adapter.transcribe_wav(audio_bytes, chunk_start_ms=chunk_start_ms, full_audio_duration_ms=full_audio_duration_ms, language_hints=languages)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail={"code": "invalid_audio_request"}) from exc
    except SpeechProviderError as exc:
        raise HTTPException(status_code=502, detail={"code": "speech_provider_request_failed"}) from exc
    return {
        "recognition_executed": True,
        "timestamp_granularity": "audio_chunk",
        "word_timestamps_available": False,
        "speaker_diarization_available": False,
        "transcript": transcript.model_dump(mode="json"),
    }


class NarrationComposeRequest(KhmerNarrationRequest):
    cloud_processing_consent: bool
    consent_notice_version: str = Field(min_length=1, max_length=32)


@app.post("/v1/narration/compose", dependencies=[Depends(require_api_token)])
async def compose_khmer_narration(payload: NarrationComposeRequest):
    """Compose natural Khmer narration from validated, evidence-backed events."""
    if not payload.cloud_processing_consent:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail={"code": "cloud_processing_consent_required"},
        )
    if payload.consent_notice_version != CLOUD_CONSENT_NOTICE_VERSION:
        raise HTTPException(
            status_code=409,
            detail={"code": "cloud_consent_notice_outdated"},
        )
    adapter = OpenAIKhmerNarrationAdapter()
    if not adapter.is_configured:
        raise HTTPException(
            status_code=503,
            detail={"code": "khmer_narration_not_configured"},
        )
    try:
        narration = await adapter.compose(payload)
    except NarrationProviderError as exc:
        if str(exc) == "Narration input is too large.":
            raise HTTPException(status_code=413, detail={"code": "narration_input_too_large"}) from exc
        raise HTTPException(
            status_code=502,
            detail={"code": "khmer_narration_provider_failed"},
        ) from exc
    return {
        "narration_executed": True,
        "target_language": "km",
        "detail": payload.detail,
        "event_count": len(payload.events),
        "narration_km": narration,
        "source_video_analyzed": False,
    }


@app.post("/v1/speech/translate-km", dependencies=[Depends(require_api_token)])
async def translate_speech_to_khmer(payload: KhmerTranslationRequest):
    """Translate supplied timestamped speech segments; this endpoint does not analyze audio."""
    if not payload.cloud_processing_consent:
        raise HTTPException(status_code=403, detail={"code": "cloud_processing_consent_required"})
    if payload.consent_notice_version != CLOUD_CONSENT_NOTICE_VERSION:
        raise HTTPException(status_code=409, detail={"code": "cloud_consent_notice_outdated"})
    adapter = OpenAIKhmerTranslationAdapter()
    if not adapter.is_configured:
        raise HTTPException(status_code=503, detail={"code": "khmer_translation_not_configured"})
    try:
        translated = await adapter.translate(payload)
    except KhmerTranslationProviderError as exc:
        if str(exc) == "Translation input is too large.":
            raise HTTPException(status_code=413, detail={"code": "translation_input_too_large"}) from exc
        raise HTTPException(status_code=502, detail={"code": "khmer_translation_provider_failed"}) from exc
    return {
        "translation_executed": True,
        "target_language": "km",
        "segment_count": len(translated),
        "timestamp_granularity": "source_segment",
        "speaker_labels_preserved": True,
        "source_audio_analyzed": False,
        "translations": [item.model_dump(mode="json") for item in translated],
    }


@app.post("/v1/transcripts/validate", dependencies=[Depends(require_api_token)])
async def validate_transcript(payload: TranscriptResult):
    """Validate a timestamped transcript contract; this endpoint does not perform ASR."""
    return {
        "valid": True,
        "audio_duration_ms": payload.audio_duration_ms,
        "segment_count": len(payload.segments),
        "detected_languages": list(payload.detected_languages),
        "speaker_ids": sorted({
            segment.speaker_id for segment in payload.segments if segment.speaker_id
        }),
        "recognition_executed": False,
    }


@app.post("/v1/transcripts/assemble", dependencies=[Depends(require_api_token)])
async def assemble_transcripts(payload: TranscriptAssemblyRequest):
    """Assemble absolute-timeline chunk transcripts; overlapping chunks are preserved."""
    try:
        transcript = assemble_transcript_chunks(payload.chunks)
    except ValueError as exc:
        raise HTTPException(
            status_code=422,
            detail={"code": "incompatible_transcript_chunks"},
        ) from exc
    return {
        "valid": True,
        "recognition_executed": False,
        "timestamp_granularity": "audio_chunk",
        "overlap_duplicates_may_exist": True,
        "transcript": transcript.model_dump(mode="json"),
    }


@app.post("/v1/jobs", status_code=status.HTTP_501_NOT_IMPLEMENTED,
          dependencies=[Depends(require_api_token)])
async def submit_job(payload: JobRequest):
    if not payload.cloud_processing_consent:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail={"code": "cloud_processing_consent_required"})
    if payload.consent_notice_version != CLOUD_CONSENT_NOTICE_VERSION:
        raise HTTPException(status_code=409, detail={"code": "cloud_consent_notice_outdated"})
    raise HTTPException(
        status_code=status.HTTP_501_NOT_IMPLEMENTED,
        detail={
            "code": "processing_not_implemented",
            "message": "The secure API and routing contract exist, but AI job processing is not connected yet.",
            "requested_task": payload.task,
        },
    )
