# Architecture and privacy

## High-level components

### Android client
- Accessible UI and settings
- Local video selection and supported share intents
- Playback coordinator and media session
- Audio routing/mixing
- On-device processing adapters
- Secure API client
- Processing state, cache, and user consent controls

### Backend
- Authenticated job/session API
- Media ingestion with strict size/type limits and short-lived access
- AI collaboration/orchestration manager
- Speech recognition and language detection adapters
- Translation and contextual consistency layer
- Scene understanding and OCR adapters
- Speech generation adapters
- Time-alignment and result delivery
- Quotas, rate limits, audit-safe operational metrics, and cost controls

## AI provider strategy
Provider selection is an implementation decision, not a hard-coded assumption. Before integration, verify current public API documentation, model availability, video/audio input formats, language coverage, pricing, data handling, and regional availability. Gemini, OpenAI, and Claude are candidates for different tasks; do not assume every model supports every media modality or feature.

The orchestration layer should route only the required segments/tasks to each provider. Secondary review is reserved for uncertain or complex cases. Conflicting outputs should be resolved conservatively and surfaced as uncertain when needed.

## Offline strategy
Use replaceable interfaces for local OCR, speech recognition, language detection, scene analysis, and TTS. Select models only after measuring Android ABI compatibility, memory, storage, latency, battery use, and Khmer quality on real devices. Offline mode must report capability limits rather than silently pretending to provide cloud-equivalent results.

## Privacy and security
- Never place provider API keys or backend secrets in the APK or public repository.
- Use TLS, authenticated short-lived sessions, scoped upload URLs, and server-side secret storage.
- Ask before cloud upload; explain what media is sent and why.
- Minimize retention; provide deletion and cancellation paths.
- Do not log raw video, audio, transcripts, or sensitive tokens by default.
- Do not use user media for model training without separate explicit consent.
- Use licensed or original synthetic voices. Do not clone identifiable actors or other people without permission.

## External playback constraints
Android capture and source-app policies vary. DRM-protected media, authenticated streams, and apps that disallow playback capture may not be accessible. Prefer local files and explicit share flows; present clear compatibility feedback for unsupported sources.
