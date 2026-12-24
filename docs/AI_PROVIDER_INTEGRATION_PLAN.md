# AI provider integration plan

## Current status

A secure FastAPI backend foundation now exists on `main`, including bearer-token authentication, request-size limits, a provider-neutral task contract, provider adapter interfaces, a deterministic single-primary-provider router, capability reporting, and automated tests.

An OpenAI `gpt-transcribe` file-ASR adapter and authenticated WAV upload endpoint are now implemented. The backend calls it only when `OPENAI_API_KEY` is configured. It returns text and detected-language metadata, but only chunk-level timing; it does not provide word timestamps, diarization, or sentence-level code-switch boundaries. Khmer quality has not yet been validated with representative recordings. Gemini, Claude, and offline adapters remain placeholders. The Android app is not yet connected to this backend. Audio extraction, PCM decoding/normalization/windowing, and a heuristic energy VAD baseline exist in Android, but these are not speech recognition or speaker/emotion analysis.

## Four planned AI backends

1. **Google Gemini** — candidate online provider for video/frame understanding and multimodal analysis, subject to confirming the selected model's current video, image, audio, language, region, quota, and API capabilities before implementation.
2. **OpenAI** — backend-only file transcription is implemented using `gpt-transcribe`; translation, scene reasoning, verification, and word/speaker alignment are not integrated. Check exact model/API capabilities before each additional task.
3. **Anthropic Claude** — candidate online provider for contextual reasoning, translation review, long-context consistency, and selective verification, subject to checking current API modalities and limits.
4. **Offline AI** — on-device models for supported tasks when the device has suitable hardware and model files. This is a separate local execution path, not an API provider and not guaranteed to match online quality.

These are candidate roles, not a claim that every provider already supports every task or that all three online providers must be called for every video.

## Integration architecture

- Android app will send authenticated, bounded jobs to a backend over HTTPS after client authentication and consent UX are implemented.
- Backend owns provider credentials, routing, quotas, retry policy, cost controls, retention policy, and provider-specific adapters.
- The Android APK must never contain Gemini, OpenAI, or Anthropic secret API keys.
- A provider-neutral task contract describes inputs, output schema, timestamps, confidence, evidence references, cancellation, and error states.
- The current router selects at most one primary adapter by task capability and optional preference. A second provider may verify uncertain/high-impact results later when explicitly enabled and within budget.
- OpenAI file transcription is the first real provider adapter, gated by a backend-only API key and bounded PCM16 WAV upload. Its current output is chunk-level only and requires real Khmer quality evaluation. Gemini, Claude, and Offline AI remain placeholders. No other model/task is considered integrated until a real adapter, schema validation, timeout/cancellation, quota handling, and tests exist.
- Offline execution is selected only when the required model is installed and the device reports adequate capability; otherwise the app must clearly report that the task requires online processing.
- All provider output is validated before it becomes user-visible narration. Unsupported, uncertain, or conflicting claims must be marked uncertain or omitted, not silently invented.

## Processing order

1. Evaluate Android audio segmentation/VAD on Khmer/multilingual speech, music, noise, and quiet speech.
2. Evaluate the OpenAI ASR adapter with Khmer, multilingual/code-switching, accents, noise, music, names, and numbers; improve chunk orchestration and language boundaries before production use.
3. Add speaker-turn/diarization support and timestamp alignment.
4. Add Khmer contextual translation and terminology consistency.
5. Add visual frame extraction, scene understanding, and OCR adapters.
6. Complete backend authentication, job queue, bounded media upload, retention/deletion, quotas, and observability.
7. Add Khmer voice generation, stable per-speaker voice assignment, and audio mixing.
8. Add optional offline model packs and capability-based fallback.
9. Connect the Android client to the backend with explicit cloud consent and accessible job/error states.

Backend authentication and the provider adapters must be implemented and tested before any real provider key is configured. Keys must be supplied privately through backend secret storage; never commit keys to GitHub or place them in the APK.

## What is still not implemented

- No Gemini or Claude API requests; no Offline AI model.
- OpenAI is integrated for bounded file speech transcription only; no Khmer quality benchmark or production key validation has been completed.
- No job queue, media upload/storage, retention/deletion workflow, or Android-to-backend integration.
- No local neural ASR/VAD/OCR/vision model.
- No real speech recognition, automatic language detection, diarization, translation, OCR, scene inference, or Khmer speech synthesis connected end-to-end.

See [ROADMAP.md](ROADMAP.md) for implementation milestones.
