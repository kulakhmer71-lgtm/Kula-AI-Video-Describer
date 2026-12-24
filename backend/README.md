# Backend foundation

This is a provider-neutral FastAPI service and routing-contract scaffold. It is **not** an AI processing backend yet.

## Local setup

Requires Python 3.11 or newer.

```bash
cd backend
python -m venv .venv
source .venv/bin/activate       # Windows: .venv\\Scripts\\activate
pip install -r requirements.txt
cp .env.example .env
```

Set `BACKEND_API_TOKEN` in `.env` to a long, random secret. Do not commit `.env`, API keys, or user media.

Run the service:

```bash
export BACKEND_API_TOKEN='your-local-test-token'
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Run tests:

```bash
pytest -q
```

## Initial endpoints

- `GET /health`: minimal liveness check.
- `GET /v1/capabilities`: authenticated, explicit capability status.
- `POST /v1/jobs`: validates a provider-neutral task request, then returns HTTP 501 until a real queue, storage policy, and processor are implemented.

Protected routes require `Authorization: Bearer <BACKEND_API_TOKEN>`. Request bodies are size-limited. Unknown JSON fields are rejected. The current API accepts task metadata only; it does not accept or store video uploads.

## Provider routing foundation

`app/providers.py` defines a provider-neutral adapter contract and deterministic primary-provider selection. It prefers an explicitly requested provider only when that adapter actually supports the requested task; otherwise it selects the first capable adapter. It never fans a task out to all providers.

The Gemini, OpenAI, Claude, and offline entries are currently deliberate placeholders. They report no supported tasks and make no network requests. This prevents a planned integration from being mistaken for a working AI feature.

## Not implemented

No Gemini, OpenAI, or Claude API calls; no offline model; no job queue; no video upload/storage; no speech recognition, translation, OCR, scene analysis, or Khmer synthesis. Capability responses intentionally report these as unavailable.
