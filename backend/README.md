# Backend foundation

This is a provider-neutral FastAPI service with authentication, task routing, transcript validation, and an optional OpenAI file-transcription adapter.

## Local setup

Requires Python 3.11 or newer.

```bash
cd backend
python -m venv .venv
source .venv/bin/activate       # Windows: .venv\\Scripts\\activate
pip install -r requirements.txt
cp .env.example .env
```

Set `BACKEND_API_TOKEN` to a long random secret. Set `CLOUD_CONSENT_NOTICE_VERSION` to the current consent-notice revision (default: `2026-12-24`) so the server can reject requests that acknowledged an outdated notice. To enable OpenAI speech transcription and Khmer translation, set `OPENAI_API_KEY` in the backend environment. Optionally set `OPENAI_TRANSLATION_MODEL` to select the translation model (default: `gpt-6.3-astra`). Never put this key in the Android app or commit it to GitHub.

Run the service:

```bash
export BACKEND_API_TOKEN='your-local-test-token'
export OPENAI_API_KEY='your-private-server-key'
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Run tests:

```bash
pytest -q
```

The backend test suite runs both synchronous API validation and asynchronous provider-adapter tests.

## Endpoints

- `GET /health`: minimal liveness check.
- `GET /v1/capabilities`: authenticated capability status; OpenAI speech is reported ready only when its backend key is configured.
- `POST /v1/routing/preview`: authenticated single-provider routing preview.
- `POST /v1/speech/transcribe`: authenticated upload of one PCM16 WAV chunk, maximum 25,000,000 bytes, to OpenAI `gpt-transcribe`.
- `POST /v1/speech/translate-km`: translate supplied transcript segments into natural neutral Khmer, preserving source segment timestamps and speaker IDs. This endpoint does not analyze audio and requires explicit cloud consent.
- `POST /v1/narration/compose`: compose natural Khmer narration from timestamped, evidence-backed event observations using the OpenAI Responses API. It does not analyze raw video.
- `POST /v1/transcripts/validate`: validates a supplied timestamped transcript contract; it does not perform ASR.
- `POST /v1/transcripts/assemble`: combines up to 256 chunk-level transcript results that share one full-audio duration and absolute timeline.
- `POST /v1/jobs`: returns HTTP 501 until the general job queue and processors are implemented.

Speech upload requires a known `Content-Length`, Bearer authentication, explicit per-request `cloud_processing_consent=true`, a non-empty `consent_notice_version`, and a WAV file containing mono or stereo signed PCM16 audio. A saved app preference is not a substitute for this per-upload consent. The job request contract also requires these consent fields; consent=false is rejected with HTTP 403, and an outdated notice revision is rejected with HTTP 409. Set `CLOUD_CONSENT_NOTICE_VERSION` on the server when the notice changes. This is a request-level guard only, not a durable consent ledger or a media-processing job queue. Optional repeated `languages[]` form fields provide language hints. `chunk_start_ms` and `full_audio_duration_ms` map each independently transcribed chunk onto the original video's audio timeline.

## Speech recognition limitations

The OpenAI adapter calls the current `gpt-transcribe` file-transcription endpoint. It detects and returns language information when the provider supplies it. It currently produces one transcript segment covering the submitted audio chunk; it does **not** claim word-level timestamps, speaker diarization, or per-sentence language boundaries. If multiple languages are detected for one chunk, the segment language is marked `und` while the detected language list is retained. Khmer recognition quality and supported-language behavior still require evaluation with real Khmer recordings before the app can promise accuracy.

The API key is read only by the backend. Provider errors are returned as sanitized error codes; uploaded audio and credentials are not included in API error responses. The assembly endpoint sorts segments by their absolute start time and unions detected-language tags. It deliberately preserves overlaps and warns that duplicate text may remain: chunk-level timestamps are too coarse to safely deduplicate words or infer exact speech boundaries. This is transcript assembly only, not an automatic upload queue or end-to-end long-video processor. The endpoint does not retain audio as an application record; FastAPI may temporarily spool an upload to a temporary file, which is closed after the request. The current service has no durable media store or retention workflow.

## Provider routing

The router selects one primary adapter only when that adapter reports support for the task. OpenAI can advertise `speech_transcription` when its backend key is configured. Gemini, Claude, and Offline AI remain placeholders and report no supported tasks. The Android app now has a bounded first-60-second audio upload path to this backend. The app still requires a deployed HTTPS backend URL, a backend bearer token, an enabled server-side OPENAI_API_KEY, and explicit user consent for each upload. The live network path and Android device behavior must still be verified.

## Current audio pipeline status

The Android app has bounded audio extraction, PCM decoding/normalization, timestamped windowing, and heuristic energy VAD. Those components do not themselves recognize words, detect speaker identities, classify vocal delivery, translate speech, or synthesize Khmer voices.

## Not implemented

No Gemini or Claude API calls; no offline model; no general job queue; no video upload/storage; no automatic chunk orchestration for complete long videos; no speaker diarization; no Khmer translation, OCR, scene analysis, or Khmer synthesis. Capability responses intentionally report unavailable tasks.


## Natural Khmer narration

Set `OPENAI_NARRATION_MODEL` on the backend to choose the text-generation model (default: `gpt-6.3-astra`). The API key remains server-side. The narration endpoint accepts up to 100 chronological event observations with timestamps and confidence, plus a requested detail level (`brief`, `balanced`, or `deep`). It requires bearer authentication and explicit cloud consent on every request. The Responses API request uses `store=false`.

The narration writer is instructed to produce natural conversational Khmer only, preserve chronology and recurring references, avoid machine-like literal translation, and never invent details that are not present in the supplied event evidence. Deep mode is designed not to collapse multiple supplied actions into a vague summary. The endpoint is a language-rendering component only: it does not inspect frames, recognize actions, track characters, detect speech, translate a source transcript, or process a whole video. A real perception pipeline must supply validated observations before it can narrate what happened. The returned `source_video_analyzed=false` field makes this boundary explicit.

The provider response is checked for a completed status and non-empty output text. Provider errors are sanitized. Natural Khmer quality, model availability, costs, and latency still require evaluation with native Khmer listeners before production claims are made.
