# Backend foundation

This is a provider-neutral FastAPI service with authentication, task routing contracts, and speech-transcript validation. It is **not** an AI processing backend yet.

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
- `POST /v1/routing/preview`: authenticated routing preview; it never executes a provider.
- `POST /v1/transcripts/validate`: validates a supplied timestamped transcript contract; it does not recognize speech.
- `POST /v1/jobs`: validates task metadata, then returns HTTP 501 until a real queue, storage policy, and processor are implemented.

Protected routes require `Authorization: Bearer <BACKEND_API_TOKEN>`. Request bodies are size-limited. Unknown JSON fields are rejected. The current API accepts task metadata and transcript test data only; it does not accept or store video/audio uploads.

## Speech transcript contract

`app/speech.py` defines a provider-neutral ASR interface and immutable transcript schema. Each segment includes start/end milliseconds, text, a BCP-47 language tag, optional confidence, and optional stable speaker reference. Segments must be ordered by start time and remain within the audio duration. Overlapping segments are allowed so simultaneous speakers are not discarded. The schema validates provider output; it does not itself perform recognition, language identification, or diarization.

The audio pipeline currently present in the Android app extracts and decodes audio, normalizes PCM, assembles timestamped windows, and runs a heuristic energy VAD. It does not yet produce recognized words or identify speakers.

## Provider routing foundation

`app/providers.py` defines a provider-neutral adapter contract and deterministic primary-provider selection. It prefers an explicitly requested provider only when that adapter actually supports the requested task; otherwise it selects the first capable adapter. It never fans a task out to all providers.

The Gemini, OpenAI, Claude, and offline entries are currently deliberate placeholders. They report no supported tasks and make no network requests. This prevents a planned integration from being mistaken for a working AI feature.

## Not implemented

No Gemini, OpenAI, or Claude API calls; no offline model; no job queue; no media upload/storage; no real ASR, automatic language identification, speaker diarization, translation, OCR, scene analysis, or Khmer synthesis. Capability responses intentionally report these as unavailable.
