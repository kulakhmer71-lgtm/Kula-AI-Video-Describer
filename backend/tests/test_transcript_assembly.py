import pytest
from pydantic import ValidationError

from app.speech import TranscriptResult, TranscriptSegment
from app.transcript_assembly import (
    TranscriptChunk,
    TranscriptAssemblyRequest,
    assemble_transcript_chunks,
)


def result(duration, start, end, text, language):
    return TranscriptResult(
        audio_duration_ms=duration,
        detected_languages=(language,),
        segments=(TranscriptSegment(
            start_ms=start, end_ms=end, text=text, language=language,
        ),),
    )


def test_assembles_chunks_in_chronological_order_and_unions_languages():
    chunks = (
        TranscriptChunk(
            chunk_start_ms=10_000, chunk_end_ms=20_000,
            transcript=result(30_000, 10_000, 20_000, "second", "km-KH"),
        ),
        TranscriptChunk(
            chunk_start_ms=0, chunk_end_ms=12_000,
            transcript=result(30_000, 0, 12_000, "first", "en"),
        ),
    )

    merged = assemble_transcript_chunks(chunks)

    assert [segment.text for segment in merged.segments] == ["first", "second"]
    assert merged.audio_duration_ms == 30_000
    assert merged.detected_languages == ("km-KH", "en")


def test_preserves_overlap_instead_of_guessing_duplicate_words():
    chunks = (
        TranscriptChunk(
            chunk_start_ms=0, chunk_end_ms=12_000,
            transcript=result(20_000, 0, 12_000, "overlap text", "en"),
        ),
        TranscriptChunk(
            chunk_start_ms=10_000, chunk_end_ms=20_000,
            transcript=result(20_000, 10_000, 20_000, "overlap text", "en"),
        ),
    )

    merged = assemble_transcript_chunks(chunks)

    assert len(merged.segments) == 2
    assert merged.segments[0].text == merged.segments[1].text


def test_rejects_segment_outside_chunk_bounds():
    with pytest.raises(ValidationError):
        TranscriptChunk(
            chunk_start_ms=5_000, chunk_end_ms=10_000,
            transcript=result(20_000, 4_000, 8_000, "bad", "en"),
        )


def test_rejects_inconsistent_full_audio_durations():
    chunks = (
        TranscriptChunk(
            chunk_start_ms=0, chunk_end_ms=5_000,
            transcript=result(10_000, 0, 5_000, "one", "en"),
        ),
        TranscriptChunk(
            chunk_start_ms=5_000, chunk_end_ms=10_000,
            transcript=result(11_000, 5_000, 10_000, "two", "en"),
        ),
    )
    with pytest.raises(ValueError):
        assemble_transcript_chunks(chunks)


def test_request_limits_chunk_count():
    chunk = TranscriptChunk(
        chunk_start_ms=0, chunk_end_ms=5_000,
        transcript=result(5_000, 0, 5_000, "one", "en"),
    )
    with pytest.raises(ValidationError):
        TranscriptAssemblyRequest(chunks=tuple([chunk] * 257))
