import os

from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)
TOKEN = "test-secret-token"


def setup_function():
    os.environ["BACKEND_API_TOKEN"] = TOKEN


def test_health_is_available_without_auth():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_capabilities_requires_auth():
    assert client.get("/v1/capabilities").status_code == 401
    response = client.get("/v1/capabilities", headers={"Authorization": f"Bearer {TOKEN}"})
    assert response.status_code == 200
    data = response.json()
    assert data["provider_processing"] is False
    assert data["providers"]["gemini"]["configured"] is False
    assert data["providers"]["openai"]["configured"] is False
    assert data["providers"]["claude"]["configured"] is False
    assert data["providers"]["offline"]["available"] is False


def test_job_submission_does_not_claim_to_process():
    response = client.post(
        "/v1/jobs",
        headers={"Authorization": f"Bearer {TOKEN}"},
        json={"task": "khmer_translation"},
    )
    assert response.status_code == 501
    assert response.json()["detail"]["code"] == "processing_not_implemented"


def test_unknown_request_fields_are_rejected():
    response = client.post(
        "/v1/jobs",
        headers={"Authorization": f"Bearer {TOKEN}"},
        json={"task": "ocr", "api_key": "should-not-be-accepted"},
    )
    assert response.status_code == 422


def test_oversized_request_is_rejected(monkeypatch):
    monkeypatch.setattr("app.main.MAX_REQUEST_BYTES", 32)
    response = client.post(
        "/v1/jobs",
        headers={"Authorization": f"Bearer {TOKEN}"},
        json={"task": "video_analysis", "client_request_id": "x" * 100},
    )
    assert response.status_code == 413
