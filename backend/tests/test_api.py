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


def test_capabilities_requires_auth_and_reports_placeholders():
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
        json={"task": "khmer_translation"},
    )
    assert response.status_code == 501
    assert response.json()["detail"]["code"] == "processing_not_implemented"


def test_unknown_request_fields_are_rejected():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "ocr", "api_key": "should-not-be-accepted"},
    )
    assert response.status_code == 422


def test_unsupported_task_is_rejected():
    response = client.post(
        "/v1/jobs",
        headers=AUTH,
        json={"task": "invented_task"},
    )
    assert response.status_code == 422


def test_routing_preview_is_authenticated_and_does_not_fake_provider():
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
