"""Provider-neutral API foundation. No AI provider is called from this service yet."""
from __future__ import annotations

import hmac
import os
from enum import Enum
from typing import Annotated

from fastapi import Depends, FastAPI, Header, HTTPException, Request, status
from pydantic import BaseModel, ConfigDict, Field

app = FastAPI(
    title="Kula AI Video Describer Backend",
    version="0.1.0",
    description="Secure API foundation; AI processing is not configured yet.",
)

MAX_REQUEST_BYTES = int(os.getenv("BACKEND_MAX_REQUEST_BYTES", "16384"))


class TaskType(str, Enum):
    CAPABILITIES = "capabilities"
    VIDEO_ANALYSIS = "video_analysis"
    SPEECH_TRANSCRIPTION = "speech_transcription"
    KHMER_TRANSLATION = "khmer_translation"
    OCR = "ocr"
    KHMER_DUBBING = "khmer_dubbing"


class JobRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    task: TaskType
    client_request_id: str | None = Field(default=None, max_length=80)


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
    content_length = request.headers.get("content-length")
    if content_length:
        try:
            if int(content_length) > MAX_REQUEST_BYTES:
                return await _too_large_response()
        except ValueError:
            return await _bad_length_response()
    body = await request.body()
    if len(body) > MAX_REQUEST_BYTES:
        return await _too_large_response()
    # Re-expose the consumed body to downstream request parsing.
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
    # Deliberately reveals no credentials, provider status, or deployment details.
    return {"status": "ok", "service": "kula-ai-video-describer"}


@app.get("/v1/capabilities", dependencies=[Depends(require_api_token)])
async def capabilities():
    return {
        "backend_api": True,
        "provider_processing": False,
        "providers": {
            "gemini": {"configured": False},
            "openai": {"configured": False},
            "claude": {"configured": False},
            "offline": {"available": False},
        },
        "tasks": {
            "video_analysis": False,
            "speech_transcription": False,
            "khmer_translation": False,
            "ocr": False,
            "khmer_dubbing": False,
        },
    }


@app.post("/v1/jobs", status_code=status.HTTP_501_NOT_IMPLEMENTED,
          dependencies=[Depends(require_api_token)])
async def submit_job(payload: JobRequest):
    # Do not pretend to enqueue work until storage, queueing, and processors exist.
    raise HTTPException(
        status_code=status.HTTP_501_NOT_IMPLEMENTED,
        detail={
            "code": "processing_not_implemented",
            "message": "The secure API foundation exists, but AI job processing is not connected yet.",
            "requested_task": payload.task.value,
        },
    )
