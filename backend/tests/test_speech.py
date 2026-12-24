import pytest
from pydantic import ValidationError

from app.speech import TranscriptResult


def test_valid_transcript_preserves_languages_and_speaker_ids():
    result = TranscriptResult.model_validate({
        "audio_duration_ms": 5000,
        "detected_languages": ["en", "km-KH"],
        "segments": [
            {
                "start_ms": 200,
                "end_ms": 1200,
                "text": "Hello there.",
                "language": "en",
                "confidence": 0.97,
                "speaker_id": "speaker_1",
            },
            {
                "start_ms": 1300,
                "end_ms": 2400,
                "text": "សួស្តី",
                "language": "km-KH",
                "confidence": 0.91,
                "speaker_id": "speaker_2",
            },
        ],
    })
    assert result.segments[1].language == "km-KH"
    assert result.segments[1].speaker_id == "speaker_2"


def test_simultaneous_speakers_can_overlap():
    result = TranscriptResult.model_validate({
        "audio_duration_ms": 3000,
        "segments": [
            {"start_ms": 100, "end_ms": 1500, "text": "First", "language": "en"},
            {"start_ms": 500, "end_ms": 1200, "text": "Second", "language": "fr"},
        ],
    })
    assert len(result.segments) == 2


def test_out_of_order_segments_are_rejected():
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 4000,
            "segments": [
                {"start_ms": 1000, "end_ms": 2000, "text": "Later", "language": "en"},
                {"start_ms": 500, "end_ms": 900, "text": "Earlier", "language": "en"},
            ],
        })


def test_segment_past_audio_end_is_rejected():
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 900, "end_ms": 1100, "text": "Too long", "language": "en"},
            ],
        })


@pytest.mark.parametrize("language", ["", "not a language", "en--US"])
def test_invalid_language_tags_are_rejected(language):
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 0, "end_ms": 500, "text": "Test", "language": language},
            ],
        })


def test_blank_transcript_text_is_rejected():
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 0, "end_ms": 500, "text": "   ", "language": "en"},
            ],
        })


def test_confidence_must_be_between_zero_and_one():
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 0, "end_ms": 500, "text": "Test", "language": "en", "confidence": 1.2},
            ],
        })


def test_unknown_fields_are_rejected():
    with pytest.raises(ValidationError):
        TranscriptResult.model_validate({
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 0, "end_ms": 500, "text": "Test", "language": "en", "made_up": True},
            ],
        })
