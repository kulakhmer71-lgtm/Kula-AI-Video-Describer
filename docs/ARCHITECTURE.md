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


## Deep semantic understanding pipeline

The AI must build a time-aware representation of the whole video rather than independently captioning isolated frames.

### Processing stages
- **Ingest and inspect:** validate source, probe tracks/duration, preserve timestamps, and establish a bounded processing plan.
- **Segment:** split into timestamped visual scenes and audio speech/non-speech regions; keep overlapping context windows at boundaries.
- **Perception:** run visual scene/action recognition, OCR, ASR, language identification, speaker-turn estimation, and audio-event detection through replaceable adapters.
- **Fusion:** align frame, speech, OCR, and sound evidence on a common timeline. Store observations separately from interpretations.
- **Memory/context:** maintain a compact event graph/timeline, temporary visual entity references, speaker map, vocabulary glossary, and unresolved ambiguities across chunks.
- **Reasoning:** infer topic, activity, causal sequence, and intent only when evidence supports it. Use selective verifier/reviewer calls for contradictions or low-confidence/high-impact content.
- **Narration planning:** rank information by importance to a blind listener, avoid dialogue duplication, fit descriptions into pauses, and preserve critical action/context.
- **Khmer rendering:** translate and generate natural Khmer descriptions/dialogue with stable terminology and timestamp alignment.
- **Quality gate:** check unsupported claims, contradictions, timestamp drift, missing segments, duplicate narration, and Khmer text/audio consistency before delivery.

### Internal result contract
Each event should include start/end timestamps, event type, concise observation, optional interpretation, evidence references (frame/audio/OCR IDs), confidence, speaker/entity references when justified, and narration priority. The client should receive only user-facing results and necessary playback timing; provider prompts, credentials, and internal chain-of-thought must never be exposed.

### Model routing and safeguards
Use task-specific model adapters and a capability registry. Select a video-capable model only when its current API supports the required input. For long videos, use chunked processing with overlap and context summaries. Apply deterministic checks and a separate reviewer to uncertain claims; do not ask multiple models to vote on every frame. If providers disagree, prefer directly grounded observations and downgrade or omit uncertain interpretation.

### Cost, privacy, and reliability
Use adaptive frame sampling, audio VAD, caching of non-sensitive derived metadata, bounded concurrency, cancellation, and per-job budgets. Obtain explicit consent before cloud media transfer. Make no silent cloud fallback from offline mode. Delete raw uploads and temporary derivatives according to a disclosed retention policy. Never log raw media or full transcripts by default.
