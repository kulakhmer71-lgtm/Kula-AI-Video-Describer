# Kula AI Video Describer – Khmer Voice

An accessibility-focused Android project intended to help blind and low-vision users understand videos through Khmer scene narration, multilingual speech translation, and optional Khmer dubbing.

## Product principles
- Khmer is the target language for translated dialogue, narration, and recognized on-screen text.
- Detect spoken languages, including language changes within a video, where supported and validated.
- Keep scene description, speech transcription/translation, speaker labels, OCR, and dubbing independently configurable.
- Support expressive Khmer narration while distinguishing observable vocal delivery from uncertain emotion or intent.
- Preserve speaker-to-voice consistency across scenes; use licensed or synthetic voices rather than unauthorized voice cloning.
- Mix Khmer speech with original video audio using independent volume controls.
- Clearly distinguish cloud-assisted capabilities from genuinely on-device/offline capabilities.
- Make every screen and control usable with TalkBack.
- Require explicit consent before cloud media processing; Offline mode must keep media on-device.

## Current implementation status

This is an active engineering foundation, not a finished end-user application.

### Android
- Accessible launch screen, video document picker, and video share-intent entry points.
- Persistent user toggle for adult-scene descriptions; safety restrictions remain non-disableable.
- Bounded first-audio-track extraction, PCM decoding/normalization, timestamped audio-window assembly, and heuristic energy-based voice activity detection.
- Extensive validated data models for video evidence, event timelines, human cues, speaker continuity, and expressive voice planning.
- Unit tests for the audio pipeline and data models.
- The Android app is **not yet connected** to the backend; selected videos are not yet processed end-to-end. Physical-device and TalkBack validation remain outstanding.

### Backend
- FastAPI foundation with Bearer-token authentication, request-size limits, capability reporting, and provider routing preview.
- Optional backend-only OpenAI `gpt-transcribe` adapter for bounded PCM16 WAV chunks.
- Authenticated transcript validation and bounded assembly of up to 256 chunk results on one absolute audio timeline.
- Automated backend tests.
- Transcript assembly is not an automatic long-video upload/processing queue. The backend does not yet provide scene analysis, OCR, Khmer translation, diarization, or Khmer speech synthesis.
- Gemini, Claude, and offline provider adapters remain placeholders until their processing implementations are added and validated.

### Build verification
GitHub Actions Android unit tests/debug APK build and backend tests have passed on the latest recorded CI runs. A successful CI build does not establish physical-device compatibility or end-to-end feature readiness. The debug APK is available from the latest successful Android CI run's artifact.

## Project documentation
- [Product requirements](docs/PRODUCT_REQUIREMENTS.md)
- [Architecture and privacy](docs/ARCHITECTURE.md)
- [Privacy policy and data protection](docs/PRIVACY_POLICY.md)
- [Development roadmap](docs/ROADMAP.md)
- [Expressive Khmer dubbing plan](docs/EXPRESSIVE_KHMER_DUBBING_PLAN.md)
- [Complete visual truth policy](docs/COMPLETE_VISUAL_TRUTH_POLICY.md)

## Important limitations
Support depends on source-app restrictions, DRM, device resources, network access, language-model coverage, and audio-capture permissions. Offline processing will not necessarily match cloud quality. Speaker identity, apparent affect, and vocal-delivery interpretation require calibrated evidence and must not be presented as certain facts.

## Security
Provider credentials must remain on the backend and must never be embedded in the Android APK. Do not commit API keys, signing keys, private user videos, or personal recordings. Cloud processing must not begin without clear user consent.
