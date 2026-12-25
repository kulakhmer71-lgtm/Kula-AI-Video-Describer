import os

from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)
TOKEN = "test-secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}


def setup_function():
    os.environ["BACKEND_API_TOKEN"] = TOKEN


def test_health_is_available_without_auth():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_capabilities_requires_auth_and_reports_placeholders(monkeypatch):
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    assert client.get("/v1/capabilities").status_code == 401
    response = client.get("/v1/capabilities", headers=AUTH)
    assert response.status_code == 200
    data = response.json()
    assert data["provider_processing"] is False
    for name in ("gemini", "openai", "claude", "offline"):
        assert data["providers"][name]["adapter_implemented"] is False
        assert data["providers"][name]["supported_tasks"] == []


def test_job_submission_does_not_claim_to_process():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "khmer_translation", "cloud_processing_consent": True, "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 501
    assert response.json()["detail"]["code"] == "processing_not_implemented"


def test_job_submission_requires_explicit_cloud_consent():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "speech_transcription", "cloud_processing_consent": False, "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 403
    assert response.json()["detail"]["code"] == "cloud_processing_consent_required"

def test_job_submission_rejects_outdated_consent_notice():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "speech_transcription", "cloud_processing_consent": True, "consent_notice_version": "old-version"},
    )
    assert response.status_code == 409
    assert response.json()["detail"]["code"] == "cloud_consent_notice_outdated"

def test_unknown_request_fields_are_rejected():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "ocr", "api_key": "should-not-be-accepted", "cloud_processing_consent": True, "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 422


def test_unsupported_task_is_rejected():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "invented_task"},
    )
    assert response.status_code == 422


def test_routing_preview_is_authenticated_and_does_not_fake_provider(monkeypatch):
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    assert client.post(
        "/v1/routing/preview",
        json={"task": "speech_transcription"},
    ).status_code == 401
    response = client.post(
        "/v1/routing/preview",
        headers=AUTH,
        json={"task": "speech_transcription", "preferred_provider": "openai"},
    )
    assert response.status_code == 503
    assert response.json()["detail"]["code"] == "no_provider_available"


def test_unauthenticated_request_is_rejected_before_body_size_processing(monkeypatch):
    monkeypatch.setattr("app.main.MAX_REQUEST_BYTES", 32)
    response = client.post(
        "/v1/jobs",
        json={"task": "video_analysis", "client_request_id": "x" * 100},
    )
    assert response.status_code == 401
    assert response.json()["detail"]["code"] == "invalid_or_missing_bearer_token"


def test_oversized_request_is_rejected(monkeypatch):
    monkeypatch.setattr("app.main.MAX_REQUEST_BYTES", 32)
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "video_analysis", "client_request_id": "x" * 100},
    )
    assert response.status_code == 413



def test_transcript_validation_endpoint_accepts_timestamped_segments():
    payload = {
        "audio_duration_ms": 3000,
        "detected_languages": ["en", "km-KH"],
        "segments": [
            {
                "start_ms": 100,
                "end_ms": 900,
                "text": "Hello.",
                "language": "en",
                "confidence": 0.95,
                "speaker_id": "speaker_1",
            },
            {
                "start_ms": 950,
                "end_ms": 1600,
                "text": "សួស្តី",
                "language": "km-KH",
                "confidence": 0.92,
                "speaker_id": "speaker_2",
            },
        ],
    }
    assert client.post("/v1/transcripts/validate", json=payload).status_code == 401
    response = client.post("/v1/transcripts/validate", headers=AUTH, json=payload)
    assert response.status_code == 200
    assert response.json()["segment_count"] == 2
    assert response.json()["speaker_ids"] == ["speaker_1", "speaker_2"]
    assert response.json()["recognition_executed"] is False


def test_transcript_validation_rejects_bad_timestamps():
    response = client.post(
        "/v1/transcripts/validate",
        headers=AUTH,
        json={
            "audio_duration_ms": 1000,
            "segments": [
                {"start_ms": 500, "end_ms": 200, "text": "Bad", "language": "en"}
            ],
        },
    )
    assert response.status_code == 422



def make_test_wav():
    import io
    import wave

    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(16000)
        wav.writeframes(b"\\x00\\x00" * 16000)
    return buffer.getvalue()


def test_speech_endpoint_requires_auth_and_provider_key(monkeypatch):
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    wav_bytes = make_test_wav()
    response = client.post(
        "/v1/speech/transcribe",
        files={"file": ("clip.wav", wav_bytes, "audio/wav")},
    )
    assert response.status_code == 401
    response = client.post(
        "/v1/speech/transcribe",
        headers=AUTH,
        files={"file": ("clip.wav", wav_bytes, "audio/wav")},
        data={"cloud_processing_consent": "true", "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 503
    assert response.json()["detail"]["code"] == "openai_speech_not_configured"


def test_speech_upload_requires_per_request_cloud_consent(monkeypatch):
    from app import main

    class FakeAdapter:
        is_configured = True

    monkeypatch.setattr(main, "OpenAISpeechAdapter", FakeAdapter)
    response = client.post(
        "/v1/speech/transcribe",
        headers=AUTH,
        files={"file": ("clip.wav", make_test_wav(), "audio/wav")},
        data={"cloud_processing_consent": "false", "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 403
    assert response.json()["detail"]["code"] == "cloud_processing_consent_required"

def test_speech_upload_rejects_outdated_consent_notice(monkeypatch):
    from app import main

    class FakeAdapter:
        is_configured = True

    monkeypatch.setattr(main, "OpenAISpeechAdapter", FakeAdapter)
    response = client.post(
        "/v1/speech/transcribe",
        headers=AUTH,
        files={"file": ("clip.wav", make_test_wav(), "audio/wav")},
        data={"cloud_processing_consent": "true", "consent_notice_version": "old-version"},
    )
    assert response.status_code == 409
    assert response.json()["detail"]["code"] == "cloud_consent_notice_outdated"

def test_speech_endpoint_returns_explicit_chunk_timestamp_limits(monkeypatch):
    import asyncio
    from app import main
    from app.speech import TranscriptResult, TranscriptSegment

    class FakeAdapter:
        is_configured = True

        async def transcribe_wav(self, audio_bytes, **kwargs):
            return TranscriptResult(
                audio_duration_ms=2000,
                detected_languages=("en",),
                segments=(
                    TranscriptSegment(
                        start_ms=500,
                        end_ms=1500,
                        text="A test transcript",
                        language="en",
                    ),
                ),
            )

    monkeypatch.setattr(main, "OpenAISpeechAdapter", FakeAdapter)
    response = client.post(
        "/v1/speech/transcribe",
        headers=AUTH,
        files={"file": ("clip.wav", make_test_wav(), "audio/wav")},
        data={"chunk_start_ms": "500", "full_audio_duration_ms": "2000", "cloud_processing_consent": "true", "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 200
    data = response.json()
    assert data["recognition_executed"] is True
    assert data["timestamp_granularity"] == "audio_chunk"
    assert data["word_timestamps_available"] is False
    assert data["speaker_diarization_available"] is False
    assert data["transcript"]["segments"][0]["start_ms"] == 500


def test_speech_endpoint_rejects_invalid_wav(monkeypatch):
    from app import main

    class FakeAdapter:
        is_configured = True

        async def transcribe_wav(self, audio_bytes, **kwargs):
            raise ValueError("bad wav")

    monkeypatch.setattr(main, "OpenAISpeechAdapter", FakeAdapter)
    response = client.post(
        "/v1/speech/transcribe",
        headers=AUTH,
        files={"file": ("bad.wav", b"not wav", "audio/wav")},
        data={"cloud_processing_consent": "true", "consent_notice_version": "2026-12-24"},
    )
    assert response.status_code == 422
    assert response.json()["detail"]["code"] == "invalid_audio_request"



def test_transcript_assembly_endpoint_merges_absolute_timeline_and_preserves_overlap():
    payload = {
        "chunks": [
            {
                "chunk_start_ms": 10000,
                "chunk_end_ms": 20000,
                "transcript": {
                    "audio_duration_ms": 30000,
                    "detected_languages": ["km-KH"],
                    "segments": [
                        {"start_ms": 10000, "end_ms": 20000, "text": "second", "language": "km-KH"}
                    ],
                },
            },
            {
                "chunk_start_ms": 0,
                "chunk_end_ms": 12000,
                "transcript": {
                    "audio_duration_ms": 30000,
                    "detected_languages": ["en"],
                    "segments": [
                        {"start_ms": 0, "end_ms": 12000, "text": "first", "language": "en"}
                    ],
                },
            },
        ]
    }
    assert client.post("/v1/transcripts/assemble", json=payload).status_code == 401
    response = client.post("/v1/transcripts/assemble", headers=AUTH, json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["recognition_executed"] is False
    assert data["overlap_duplicates_may_exist"] is True
    assert [s["text"] for s in data["transcript"]["segments"]] == ["first", "second"]
    assert data["transcript"]["detected_languages"] == ["km-KH", "en"]


def test_transcript_assembly_rejects_mismatched_audio_durations():
    payload = {
        "chunks": [
            {
                "chunk_start_ms": 0,
                "chunk_end_ms": 5000,
                "transcript": {
                    "audio_duration_ms": 10000,
                    "segments": [{"start_ms": 0, "end_ms": 5000, "text": "one", "language": "en"}],
                },
            },
            {
                "chunk_start_ms": 5000,
                "chunk_end_ms": 10000,
                "transcript": {
                    "audio_duration_ms": 11000,
                    "segments": [{"start_ms": 5000, "end_ms": 10000, "text": "two", "language": "en"}],
                },
            },
        ]
    }
    response = client.post("/v1/transcripts/assemble", headers=AUTH, json=payload)
    assert response.status_code == 422
    assert response.json()["detail"]["code"] == "incompatible_transcript_chunks"


def test_natural_khmer_narration_requires_auth_and_cloud_consent():
    payload = {
        "detail": "deep",
        "cloud_processing_consent": True,
        "consent_notice_version": "2026-12-24",
        "events": [{
            "id": "evt-1",
            "start_ms": 0,
            "end_ms": 1000,
            "observation": "A person opens a wooden door and enters.",
            "confidence": 0.95,
        }],
    }
    assert client.post("/v1/narration/compose", json=payload).status_code == 401
    payload["cloud_processing_consent"] = False
    response = client.post("/v1/narration/compose", headers=AUTH, json=payload)
    assert response.status_code == 403
    assert response.json()["detail"]["code"] == "cloud_processing_consent_required"


def test_natural_khmer_narration_endpoint_returns_khmer_only_result(monkeypatch):
    from app import main

    class FakeAdapter:
        is_configured = True

        async def compose(self, payload):
            assert payload.detail == "deep"
            assert len(payload.events) == 1
            return "បុរសម្នាក់បើកទ្វារឈើ ហើយដើរចូលក្នុងបន្ទប់។"

    monkeypatch.setattr(main, "OpenAIKhmerNarrationAdapter", FakeAdapter)
    payload = {
        "detail": "deep",
        "cloud_processing_consent": True,
        "consent_notice_version": "2026-12-24",
        "events": [{
            "id": "evt-1",
            "start_ms": 0,
            "end_ms": 1000,
            "observation": "A man opens a wooden door and enters the room.",
            "confidence": 0.95,
        }],
    }
    response = client.post("/v1/narration/compose", headers=AUTH, json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["target_language"] == "km"
    assert data["narration_km"].startswith("បុរសម្នាក់")
    assert data["source_video_analyzed"] is False


def test_natural_khmer_narration_rejects_outdated_consent(monkeypatch):
    from app import main

    class FakeAdapter:
        is_configured = True

    monkeypatch.setattr(main, "OpenAIKhmerNarrationAdapter", FakeAdapter)
    payload = {
        "detail": "balanced",
        "cloud_processing_consent": True,
        "consent_notice_version": "old",
        "events": [{
            "id": "evt-1",
            "start_ms": 0,
            "end_ms": 1000,
            "observation": "A person waves.",
            "confidence": 0.9,
        }],
    }
    response = client.post("/v1/narration/compose", headers=AUTH, json=payload)
    assert response.status_code == 409
    assert response.json()["detail"]["code"] == "cloud_consent_notice_outdated"


def test_khmer_translation_endpoint_requires_auth_and_explicit_consent(monkeypatch):
    from app import main

    payload = {
        "cloud_processing_consent": True,
        "consent_notice_version": "2026-12-24",
        "neutral_khmer": True,
        "preserve_explicit_language": False,
        "segments": [{
            "id": "seg-1",
            "start_ms": 0,
            "end_ms": 1000,
            "text": "Hello.",
            "source_language": "en",
            "speaker_id": "speaker_1",
        }],
    }
    assert client.post("/v1/speech/translate-km", json=payload).status_code == 401
    payload["cloud_processing_consent"] = False
    response = client.post("/v1/speech/translate-km", headers=AUTH, json=payload)
    assert response.status_code == 403
    assert response.json()["detail"]["code"] == "cloud_processing_consent_required"


def test_khmer_translation_endpoint_returns_timestamp_and_speaker_metadata(monkeypatch):
    from app import main
    from app.khmer_translation import KhmerTranslationResult

    class FakeAdapter:
        is_configured = True

        async def translate(self, payload):
            return (KhmerTranslationResult(
                id="seg-1", start_ms=0, end_ms=1000,
                translated_text="សួស្តី។", source_language="en",
                speaker_id="speaker_1",
            ),)

    monkeypatch.setattr(main, "OpenAIKhmerTranslationAdapter", FakeAdapter)
    response = client.post(
        "/v1/speech/translate-km",
        headers=AUTH,
        json={
            "cloud_processing_consent": True,
            "consent_notice_version": "2026-12-24",
            "neutral_khmer": True,
            "preserve_explicit_language": False,
            "segments": [{
                "id": "seg-1", "start_ms": 0, "end_ms": 1000,
                "text": "Hello.", "source_language": "en",
                "speaker_id": "speaker_1",
            }],
        },
    )
    assert response.status_code == 200
    data = response.json()
    assert data["translation_executed"] is True
    assert data["target_language"] == "km"
    assert data["timestamp_granularity"] == "source_segment"
    assert data["translations"][0]["start_ms"] == 0
    assert data["translations"][0]["speaker_id"] == "speaker_1"


def test_khmer_translation_endpoint_rejects_outdated_consent():
    response = client.post(
        "/v1/speech/translate-km",
        headers=AUTH,
        json={
            "cloud_processing_consent": True,
            "consent_notice_version": "old-version",
            "segments": [{
                "id": "seg-1", "start_ms": 0, "end_ms": 1000,
                "text": "Hello.", "source_language": "en",
            }],
        },
    )
    assert response.status_code == 409
    assert response.json()["detail"]["code"] == "cloud_consent_notice_outdated"
