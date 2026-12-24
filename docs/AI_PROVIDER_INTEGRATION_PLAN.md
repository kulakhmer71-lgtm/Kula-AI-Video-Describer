# AI provider integration plan

## Current status

The four planned AI backends are **not integrated yet**. The repository currently contains
Android audio extraction, PCM decoding/normalization/windowing, an energy-based VAD
baseline, and analysis data models. These are foundations only; they do not call Gemini,
OpenAI, Claude, or a local model.

## Four planned AI backends

1. **Google Gemini** — candidate online provider for video/frame understanding and
   multimodal analysis, subject to confirming the selected model's current video,
   image, audio, language, region, quota, and API capabilities before implementation.
2. **OpenAI** — candidate online provider for speech/text reasoning, translation,
   structured scene analysis, and verification, subject to checking the exact model
   modality and API support for each task.
3. **Anthropic Claude** — candidate online provider for contextual reasoning,
   translation review, long-context consistency, and selective verification, subject
   to checking current API modalities and limits.
4. **Offline AI** — on-device models for supported tasks when the device has suitable
   hardware and model files. This is a separate local execution path, not an API
   provider and not guaranteed to match online quality.

These are candidate roles, not a claim that every provider already supports every
task or that all three online providers must be called for every video.

## Integration architecture

- Android app sends authenticated, bounded jobs to a backend over HTTPS.
- Backend owns provider credentials, routing, quotas, retry policy, cost controls,
  retention policy, and provider-specific adapters.
- The Android APK must never contain Gemini, OpenAI, or Anthropic secret API keys.
- A provider-neutral task contract describes inputs, output schema, timestamps,
  confidence, evidence references, cancellation, and error states.
- A task router selects one primary provider by capability, quality, latency, cost,
  privacy, and availability. A second provider may verify uncertain/high-impact
  results when enabled and within budget.
- Offline execution is selected only when the required model is installed and the
  device reports adequate capability; otherwise the app must clearly report that
  the task requires online processing.
- All provider output is validated before it becomes user-visible narration.
  Unsupported, uncertain, or conflicting claims must be marked uncertain or omitted,
  not silently invented.

## Processing order

1. Finish and evaluate audio segmentation/VAD.
2. Add a real speech-recognition adapter and automatic source-language detection.
3. Add speaker-turn/diarization support and timestamp alignment.
4. Add Khmer contextual translation and terminology consistency.
5. Add visual frame extraction, scene understanding, and OCR adapters.
6. Add provider routing, authentication, job status, upload limits, and retention
   controls in the backend.
7. Add Khmer voice generation, stable per-speaker voice assignment, and audio mixing.
8. Add optional offline model packs and capability-based fallback.

Backend authentication and the provider adapters must be implemented and tested before
any real provider key is configured. Keys must be supplied privately through backend
secret storage; never commit keys to GitHub or place them in the APK.

## What is still not implemented

- No Gemini/OpenAI/Claude API requests.
- No backend service or authenticated job API.
- No provider routing or secondary verification.
- No local neural ASR/VAD/OCR/vision model.
- No real speech recognition, automatic language detection, diarization, translation,
  OCR, scene inference, or Khmer speech synthesis connected end-to-end.

See [ROADMAP.md](ROADMAP.md) for implementation milestones.
