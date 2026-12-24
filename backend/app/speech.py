"""Provider-neutral speech-recognition contracts and transcript validation.

No ASR engine is connected here. These schemas define the timestamped output
expected from a future real recognition adapter.
"""
from __future__ import annotations

from typing import Protocol

from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator


LANGUAGE_TAG_PATTERN = r"^[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*$"


class TranscriptSegment(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    start_ms: int = Field(ge=0)
    end_ms: int = Field(gt=0)
    text: str = Field(min_length=1, max_length=4000)
    language: str = Field(pattern=LANGUAGE_TAG_PATTERN, max_length=35)
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    speaker_id: str | None = Field(default=None, pattern=r"^[A-Za-z0-9_-]{1,40}$")

    @field_validator("text")
    @classmethod
    def text_must_not_be_blank(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("Transcript text must not be blank.")
        return value.strip()

    @model_validator(mode="after")
    def validate_segment_time(self):
        if self.end_ms <= self.start_ms:
            raise ValueError("Segment end_ms must be greater than start_ms.")
        return self


class TranscriptResult(BaseModel):
    """Chronological transcript; overlaps are preserved for simultaneous speakers."""

    model_config = ConfigDict(extra="forbid", frozen=True)

    audio_duration_ms: int = Field(gt=0, le=24 * 60 * 60 * 1000)
    segments: tuple[TranscriptSegment, ...] = Field(max_length=10000)
    detected_languages: tuple[str, ...] = Field(default=(), max_length=32)

    @field_validator("detected_languages")
    @classmethod
    def validate_languages(cls, values: tuple[str, ...]) -> tuple[str, ...]:
        for value in values:
            if len(value) > 35 or not __import__("re").fullmatch(LANGUAGE_TAG_PATTERN, value):
                raise ValueError("Invalid BCP-47 language tag.")
        return values

    @model_validator(mode="after")
    def validate_timeline(self):
        previous_start = -1
        for segment in self.segments:
            if segment.start_ms < previous_start:
                raise ValueError("Transcript segments must be ordered by start_ms.")
            if segment.end_ms > self.audio_duration_ms:
                raise ValueError("Transcript segment exceeds audio duration.")
            previous_start = segment.start_ms
        return self


class SpeechRecognitionAdapter(Protocol):
    """Contract for a future real ASR implementation."""

    name: str

    def supports_language(self, language_tag: str) -> bool:
        """Report only languages tested and supported by the implementation."""

    async def transcribe(
        self,
        audio_pcm16: bytes,
        sample_rate_hz: int,
        channel_count: int,
        language_hint: str | None = None,
    ) -> TranscriptResult:
        """Return timestamped segments in the same timeline as the input audio."""


class UnavailableSpeechRecognition(RuntimeError):
    """Raised until a real speech-recognition engine is configured."""
