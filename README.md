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
- Accessible launch screen, Khmer/English UI resources with system-Khmer default and persistent manual language switch, video document picker, and video share-intent entry points.
- Persistent, TalkBack-accessible main-screen settings for direct descriptions, explicit source wording, and permitted adult-scene descriptions; adult-scene preference is passed as a separate backend narration contract flag (the Android-to-narration workflow is not connected yet), and safety restrictions remain non-disableable.
- Persistent, TalkBack-labeled direct-description preference (on by default), separate from the adult-scene preference. Its value is now supported by the narration API/client contract: enabled mode requests plain, factual, evidence-grounded descriptions without vague euphemisms, while intimate/adult scenes remain clinical and non-graphic.
- Persistent, TalkBack-labeled explicit-language preference (off by default), separate from direct factual descriptions and adult-scene descriptions. Its value is now supported by the narration API/client contract: enabled mode preserves source-grounded audible profanity/explicit terms in translation; disabled mode requests softened wording. The current Android screen has not yet connected its saved preferences to an active video-analysis/narration workflow.
- Bounded first-audio-track extraction, PCM decoding/normalization, timestamped audio-window assembly, and heuristic energy-based voice activity detection.
- Experimental offline frame timeline: samples up to 60 frames at roughly 5-second intervals in chronological order; when the Anaksor OCR models are installed, it runs local OCR on each sampled frame and reports recognized on-screen text with timestamps. This does not yet describe people, actions, gestures, objects, or scene semantics, and events between sampled frames can be missed.
- The offline timeline also compares small RGB signatures between adjacent samples and reports percentage-level visual differences plus a heuristic possible-scene-transition flag. These are image-change indicators only; camera motion, lighting, object motion, and cuts can produce similar changes, so the app does not claim confirmed action recognition.
- The offline scan now adds a timestamped, one-second audio-energy timeline from bounded PCM decoding. The report identifies when frame sampling reaches its configured limit and warns that later video sections were not sampled. It reports approximate RMS level bands (very low, low, moderate, loud) and explicitly does not label them as speech, music, a person, or a sound source. It analyzes up to the first five minutes of decoded PCM (subject to the configured byte and decoder limits) and remains entirely on-device.
- Android system Text-to-Speech playback controls for reading the currently displayed transcription or offline diagnostic result aloud, with Khmer locale detection and a clear unavailable-voice message. This uses an installed system TTS voice; it does not generate a new Khmer voice or yet speak AI-generated scene narration.
- Narration API now accepts independent `direct_descriptions_enabled` (default true) and `allow_explicit_language` (default false) flags. Direct mode asks for observable physical details in neutral Khmer, while keeping intimate/adult descriptions non-graphic and avoiding guesses about fluid sources or anatomy. This is a narration-writing control only; it does not create missing visual evidence or implement the video analyzer.
- Extensive validated data models for video evidence, event timelines, human cues, speaker continuity, and expressive voice planning.
- Unit tests for the audio pipeline and data models.
- The Android app is connected to the authenticated backend speech endpoint for a bounded first-60-second audio transcription request. Each request requires both the cloud preference and a fresh explicit consent checkbox. This is only a speech-transcription path, not full video understanding or end-to-end dubbing. Physical-device and TalkBack validation remain outstanding.

### Experimental offline speech recognition
- Added the official Netra-Lab Karna-base ONNX speech model (71M parameters; Khmer and English) as an optional on-device model. The model is not bundled in the APK; the app downloads the pinned ONNX graph, vocabulary, and manifest into app-private storage.
- The installer uses the pinned upstream revision, validates the model-bundle format and required graph/vocabulary paths, enforces file-size ceilings, resumes interrupted downloads when HTTP Range is supported, and verifies payload SHA-256 values from the pinned model manifest before accepting files.
- The Android inference path feeds mono 16 kHz PCM16 audio to the official whole-utterance graph, applies utterance mean/standard-deviation normalization, computes valid CTC frame counts from the manifest convolution settings, and greedily decodes the official character vocabulary. It processes up to the first five minutes of a selected video's audio in 25-second windows with one second of left context.
- This is speech-to-text only. It does not translate English, identify speakers, separate overlapping voices, or describe video scenes. The current UI reports approximate segment time ranges. It is an initial integration and still requires validation against real Khmer/English recordings and physical Android devices.
- Karna is released under Apache-2.0. Its upstream model card notes that two corpora in the training mix have unsettled terms (one without a declared licence and one marked research-only); review the upstream attribution/terms before commercial distribution.

### Experimental offline visual understanding
- Added an optional SmolVLM2-500M model installer (about 363 MB) using a pinned Hugging Face revision, exact file-size limit, SHA-256 verification, resumable HTTP Range downloads, cancellation, and deletion from app-private storage.
- Connected LiteRT-LM Android 0.19.0 to an experimental local frame-analysis path. The separate adult-scene preference is passed into its Khmer/English prompt; this is prompt-level guidance only and does not establish participant age or guarantee model compliance. On ARM64 devices with the verified model installed, the app samples up to 12 frames at 10-second intervals from the first two minutes, runs one image per fresh conversation on CPU, and reports each description with its timestamp. The selected video and sampled frames stay on-device; they are not uploaded.
- The model is not a continuous video model in this integration. It can miss brief actions and events between samples. Khmer generation quality, speed, memory use, heat, and battery impact are not yet validated on target devices. ARM32 keeps the existing Offline features but does not run LiteRT-LM inference.

### Experimental offline video analysis
- Chronological frame sampling, optional Anaksor Khmer/English OCR, image-change estimates, and a bounded first-60-second one-second audio-energy timeline are available as diagnostic foundations. They do not yet identify people, actions, speech, speakers, or sound sources.
- Anaksor OCR model files are downloaded on demand into app-private storage, are not bundled in the APK, and are SHA-256 checked against a pinned upstream revision. Interrupted model downloads now resume with HTTP Range where supported; if the server ignores Range, the download restarts safely. Partial files are size-bounded and never loaded as models.
- The OCR model set is about 95 MB, so an initial internet connection is required. Once verified and installed, OCR inference runs locally.

### Backend
- FastAPI foundation with Bearer-token authentication, request-size limits, capability reporting, and provider routing preview.
- Optional backend-only OpenAI `gpt-transcribe` adapter for bounded PCM16 WAV chunks.
- Authenticated transcript validation and bounded assembly of up to 256 chunk results on one absolute audio timeline.
- Automated backend tests.
- Transcript assembly is not an automatic long-video upload/processing queue. The backend does not yet provide scene analysis, OCR, Khmer translation, diarization, or Khmer speech synthesis.
- Gemini, Claude, and offline provider adapters remain placeholders until their processing implementations are added and validated.

### Build verification
GitHub Actions Android unit tests and debug APK build/upload passed for commit `b54e7a367d31e09ece6d780ba5a3c36a0c990df9` on 2026-12-24. The uploaded debug APK was retrieved and verified as an Android package (1,002,010 bytes). A successful CI build does not establish physical-device compatibility or end-to-end feature readiness. Backend CI has not yet been verified for this commit.

## Project documentation
- [Product requirements](docs/PRODUCT_REQUIREMENTS.md)
- [Architecture and privacy](docs/ARCHITECTURE.md)
- [Privacy policy and data protection](docs/PRIVACY_POLICY.md)
- [Development roadmap](docs/ROADMAP.md)
- [Expressive Khmer dubbing plan](docs/EXPRESSIVE_KHMER_DUBBING_PLAN.md)
- [Offline English-to-Khmer translation](docs/OFFLINE_TRANSLATION.md)
- [Complete visual truth policy](docs/COMPLETE_VISUAL_TRUTH_POLICY.md)

## Important limitations
Support depends on source-app restrictions, DRM, device resources, network access, language-model coverage, and audio-capture permissions. Offline processing will not necessarily match cloud quality. Speaker identity, apparent affect, and vocal-delivery interpretation require calibrated evidence and must not be presented as certain facts.

## Security
Provider credentials must remain on the backend and must never be embedded in the Android APK. Do not commit API keys, signing keys, private user videos, or personal recordings. Cloud processing must not begin without clear user consent.

## Offline-first operation

The Android app can scan a selected local video without an API key or network connection after optional model files have been installed. The offline scan reads local media metadata, samples up to five minutes of video at five-second intervals, estimates visual changes, optionally recognizes visible Khmer/Latin text with the installed Anaksor OCR model, and measures audio level for up to 60 seconds. These are bounded local analysis signals, not semantic scene understanding.

Optional offline models:
- Anaksor Khmer OCR: approximately 95 MB; install once while online. When installed, OCR is included automatically in sampled-frame scans.
- Karna-base Khmer/English ASR: several hundred MB; install once while online. After installation, speech recognition runs locally on up to the first five minutes of audio.
- Netra-NMT English-to-Khmer translation: approximately 189 MB; install once while online. After installation, recognized English speech segments can be translated locally into Khmer. This experimental path preserves ASR segment timestamps, but does not yet synchronize generated audio with video playback.
- Khmer speech output uses the Android system TTS engine and requires a Khmer voice installed on the device.

The app verifies installed model files at startup and restores their ready state. No video or audio is uploaded by offline operations. The offline translation step operates only on text returned by ASR; recognition errors may affect its result. It does not yet diarize speakers, create synthesized Khmer dubbing, or synchronize speech with video playback. Offline visual analysis remains sampled-frame analysis rather than continuous video understanding. Results explicitly distinguish measured signals and recognized text from capabilities that are not yet implemented.
