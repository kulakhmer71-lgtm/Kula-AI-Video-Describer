# Product requirements

## Purpose
Build an Android app that makes video content more understandable to blind and low-vision users by providing synchronized Khmer scene description, translated dialogue, and readable on-screen text.

## Core user journeys
1. Select a video stored on the device and start accessible playback/analysis.
2. Share a supported video or URL into the app and receive a clear compatibility result.
3. Enable or disable scene description, dialogue translation/dubbing, and OCR independently.
4. Listen in Khmer and adjust original-audio and Khmer-voice levels separately.
5. Choose a compatible output engine and voice mode; settings persist between sessions.
6. Use supported on-device features when offline and see which capabilities are unavailable or reduced.

## Functional requirements

### Video sources
- Support Android's system file picker for local video selection.
- Accept Android Sharesheet intents for supported media and URLs.
- Validate media type, source accessibility, and playback restrictions before processing.
- External-app capture is best-effort only. DRM, app policies, authentication, and Android capture restrictions may block it.

### Understanding and language
- Detect speech language automatically when possible.
- Handle multiple languages and language changes within one video.
- Transcribe speech, identify speaker turns, and translate supported speech into natural Khmer.
- Preserve names, places, numbers, technical terms, intent, and tone where context permits.
- Generate time-aligned descriptions of visible scenes, actions, setting, and meaningful changes.
- Read subtitles and other visible text with OCR; translate recognized text into Khmer.
- Mark low-confidence results and avoid inventing dialogue or visual details.
- Never infer a person's ethnicity or identity from appearance.

### Khmer audio
- Khmer is the target language for translated speech, descriptions, and translated OCR.
- Provide a standard Android TTS option when an installed engine supports Khmer.
- Provide an app-supported voice option when a compatible voice is available.
- Provide an enhanced AI voice pipeline only after voice, licensing, and API support are validated.
- Allow voice, rate, style, and volume controls only where the selected engine supports them.
- Keep a stable synthetic voice per detected speaker when possible; speaker and emotion classification are estimates, not facts.

### Audio mix
- Offer original speech audio: mute, reduce, equal, or custom level.
- Offer independent Khmer voice volume.
- Prefer Khmer dubbing as the prominent layer by default.
- Preserve background music/ambience when technically possible; dialogue/music separation is not guaranteed.
- Synchronize translated speech and descriptions with playback and avoid overlapping narration where possible.

### Accessibility
- TalkBack labels, roles, states, focus order, headings, and scalable text are required.
- Do not rely on color, animation, or visual-only status.
- Provide spoken or accessible status for processing, errors, and offline limitations.
- Avoid unexpectedly interrupting TalkBack audio.

### Online and offline
- Cloud mode may use multiple AI providers behind a secure orchestration backend.
- Use secondary model review selectively for ambiguous or high-impact segments rather than sending every segment to every provider.
- Offline mode should use locally available models for supported tasks such as OCR, limited speech recognition, basic scene processing, and TTS.
- Clearly distinguish full, reduced, and unavailable capabilities in offline mode.

## Non-functional requirements
- Protect user media and minimize retention.
- Require explicit consent before uploading private video/audio for cloud processing.
- Keep provider secrets on the server.
- Apply authentication, rate limits, quotas, abuse protection, and cost monitoring.
- Handle network loss and processing cancellation safely.
- Keep playback responsive and process media in bounded chunks.

## Acceptance principles
A feature is not complete merely because its UI exists. It must be implemented, tested on supported devices, verified with TalkBack, and documented with known limitations.
