"""Bounded assembly of independently transcribed audio chunks.

Chunk boundaries are retained explicitly. Overlap duplicates are deliberately
not removed because chunk-level ASR timestamps cannot prove which words repeat.
"""
from __future__ import annotations

from pydantic import BaseModel, ConfigDict, Field, model_validator

from app.speech import TranscriptResult, TranscriptSegment


class TranscriptChunk(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    chunk_start_ms: int = Field(ge=0)
    chunk_end_ms: int = Field(gt=0)
    transcript: TranscriptResult

    @model_validator(mode="after")
    def validate_chunk_bounds(self):
        if self.chunk_end_ms <= self.chunk_start_ms:
            raise ValueError("Chunk end must be greater than chunk start.")
        if self.transcript.audio_duration_ms < self.chunk_end_ms:
            raise ValueError("Chunk exceeds the declared full audio duration.")
        for segment in self.transcript.segments:
            if segment.start_ms < self.chunk_start_ms or segment.end_ms > self.chunk_end_ms:
                raise ValueError("Transcript segment falls outside its chunk bounds.")
        return self


class TranscriptAssemblyRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    chunks: tuple[TranscriptChunk, ...] = Field(min_length=1, max_length=256)


def assemble_transcript_chunks(chunks: tuple[TranscriptChunk, ...]) -> TranscriptResult:
    """Merge absolute-timeline chunk segments without inventing precision."""
    durations = {chunk.transcript.audio_duration_ms for chunk in chunks}
    if len(durations) != 1:
        raise ValueError("All chunks must declare the same full audio duration.")

    segments: list[TranscriptSegment] = []
    languages: list[str] = []
    for chunk in chunks:
        segments.extend(chunk.transcript.segments)
        for language in chunk.transcript.detected_languages:
            if language not in languages:
                languages.append(language)

    if len(segments) > 10_000:
        raise ValueError("Assembled transcript exceeds the segment limit.")

    # Keep simultaneous/overlapping entries. Equal-start ordering is stable and
    # deterministic; no text-based deduplication is safe at chunk-level timing.
    segments.sort(key=lambda item: (item.start_ms, item.end_ms, item.text))
    return TranscriptResult(
        audio_duration_ms=next(iter(durations)),
        segments=tuple(segments),
        detected_languages=tuple(languages),
    )
