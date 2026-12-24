# Kula AI Video Describer – Khmer Voice

An accessible Android application designed to help blind and low-vision users understand videos through Khmer audio description, translation, and optional Khmer dubbing.

## Product principles
- Khmer is the target language for translated dialogue, narration, and recognized on-screen text.
- Automatically detect spoken languages, including language changes within a video, where supported.
- Provide scene descriptions, speech transcription/translation, speaker labels, and OCR as independently configurable features.
- Offer user-selectable speech output: a compatible Android TTS engine, an app-supported voice, or the enhanced AI voice pipeline.
- Mix Khmer speech with original video audio using independent volume controls.
- Provide cloud-assisted and on-device modes, clearly communicating capability differences.
- Make every screen and control usable with TalkBack.
- Require explicit consent before cloud media processing; Offline mode must keep media on-device.

## Current status
This repository is in the foundation phase. The Android app currently provides a basic accessible launch screen and video selection/share entry points. AI processing, backend services, cloud consent, deletion controls, and offline models are not yet integrated. No AI provider, model, or offline capability is considered integrated until implemented and tested.

## Project documentation
- [Product requirements](docs/PRODUCT_REQUIREMENTS.md)
- [Architecture and privacy](docs/ARCHITECTURE.md)
- [Privacy policy and data protection](docs/PRIVACY_POLICY.md)
- [Development roadmap](docs/ROADMAP.md)

## Important limitations
Support depends on source-app restrictions, DRM, device resources, network access, language-model coverage, and audio-capture permissions. Offline processing will not necessarily match cloud quality. Emotion and speaker identification are estimates and must not be presented as certain facts.

## Security
Provider credentials must remain on the backend and must never be embedded in the Android APK. Do not commit API keys, signing keys, private user videos, or personal recordings.
