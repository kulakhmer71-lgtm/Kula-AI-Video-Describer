# Development roadmap

## Phase 0 – Foundation
- [x] Confirm product scope and core user requirements.
- [x] Create repository documentation for requirements, architecture, privacy, and milestones.
- [x] Establish Android app skeleton and CI build (GitHub Actions unit tests and debug APK build verified on 2026-12-24; physical-device validation remains pending).
- [x] Establish provider-neutral backend API skeleton, bearer-token protection, request-size guard, capability reporting, local setup guide, and automated tests. AI processing is not connected yet.
- [x] Add provider adapter contracts, deterministic single-primary routing, authenticated routing preview, and tests (placeholder adapters only; no provider API calls).
- [ ] Integrate Gemini, OpenAI, and Claude through secure backend-only provider adapters; add optional on-device offline AI. See [AI_PROVIDER_INTEGRATION_PLAN.md](AI_PROVIDER_INTEGRATION_PLAN.md).

## Phase 1 – Accessible Android foundation
- [ ] App navigation and TalkBack-first controls.
- [x] Add complete Khmer-language UI resources and an in-app Khmer/English language switch; latest Android CI build and unit tests passed on 2026-12-24 (physical-device and TalkBack verification pending).
- [x] Local video picker and supported share-intent handling (URI validation and persistable read grants; device testing pending).
- [x] Basic local video preview with explicit Play/Pause controls and TalkBack labels (device/codec validation pending).
- [x] Pause video playback when the activity loses foreground and release playback resources when destroyed (device lifecycle validation pending).
- [x] Add a persisted, TalkBack-labeled cloud-processing preference that defaults off. The preference alone never uploads media.
- [x] Add TalkBack-labeled per-request consent, HTTPS backend URL/token entry, in-memory-only token handling, bounded first-60-second audio extraction/normalization, WAV upload, and accessible transcript/error output (deployed-server and device validation pending).
- [ ] Add upload progress, cancellation, retention/deletion controls, and complete accessible error states.
- [ ] Persistent independent feature and audio settings.

## Phase 2 – Online processing
- [x] Backend authentication, bounded speech-upload API, upload limits, and request-level consent checks.
- [ ] General asynchronous job queue, retention controls, and media lifecycle.
- [x] Add backend-only OpenAI gpt-transcribe adapter with authenticated, bounded PCM16 WAV upload and detected-language metadata (chunk-level timing only; no word timestamps or diarization).
- [x] Add authenticated bounded assembly of up to 256 chunk transcript results on one absolute audio timeline; preserve overlaps rather than guessing duplicate-word removal (assembly only, not queueing or automatic long-video processing).
- [ ] Evaluate Khmer/multilingual ASR accuracy, language switching, noise/music robustness, and long-video chunk orchestration.
- [x] Connect Android first-60-second mono PCM16 WAV audio to the authenticated backend speech endpoint with explicit per-request cloud consent (server deployment, live API verification, and device validation pending).
- [ ] Khmer contextual translation and speaker-turn labels.
- [x] Add authenticated Responses API narration composer for natural conversational Khmer from timestamped evidence-backed events (language rendering only; visual/audio perception is not connected).
- [ ] Scene description and OCR pipeline.
- [ ] Connect visual/audio event analyzers to the Khmer narration composer and validate naturalness with blind/low-vision Khmer listeners.
- [ ] Time-aligned result delivery.

## Phase 3 – Khmer voice and mixing
See [EXPRESSIVE_KHMER_DUBBING_PLAN.md](EXPRESSIVE_KHMER_DUBBING_PLAN.md) for speaker continuity, vocal-delivery analysis, licensed Khmer synthesis, synchronization, and evaluation requirements.

- [x] Add evidence-backed vocal-delivery profile data model for timestamped speaker segments (data foundation only; no audio classifier or speech synthesis yet).
- [x] Add stable per-speaker synthetic voice assignment model with user override and neutral/masculine/feminine voice presentation choices.
- [x] Add capability-aware expressive performance planning that clamps supported controls and records neutral fallback when a voice engine lacks a feature (planning model only).
- [x] Add timestamped speech/non-speech audio-turn and overlap-preserving chronological timeline models (data foundation only; no audio decoding or recognition yet).
- [x] Add bounded Android MediaExtractor streaming for compressed packets from the first audio track (extraction only; no PCM decoding or AI recognition).
- [x] Add bounded MediaCodec decoding of the first audio track into timestamped PCM chunks (device-codec dependent; no resampling or AI recognition yet).
- [x] Add bounded per-chunk PCM normalization to mono signed 16-bit audio at a configurable target sample rate (currently 16 kHz default; pure conversion/downmix/resampling only).
- [x] Add bounded timestamp-aware PCM window assembly with configurable overlap, continuity-gap reset, and partial-tail flushing (windowing only; no VAD or speech recognition).
- [x] Add bounded energy-based voice activity detection baseline for timestamped mono PCM16 windows (heuristic only; speech recognition, speaker diarization, and vocal-delivery recognition remain pending). See [ENERGY_VOICE_ACTIVITY_DETECTION.md](ENERGY_VOICE_ACTIVITY_DETECTION.md).
- [ ] Evaluate VAD on Khmer/multilingual speech, music, noise, and quiet speech; integrate a validated neural VAD if quality requires it.
- [x] Add an accessible cancel control for offline Karna ASR; cancellation is checked during media decoding and between bounded ONNX inference windows, with a localized completion state.
- [ ] Implement speech recognition, speaker diarization, and vocal-delivery recognition with calibrated confidence.
- [ ] Connect delivery profiles and stable speaker assignments to licensed Khmer expressive TTS voices.
- [ ] Evaluate timing, speaker consistency, intelligibility, voice presentation, and expressive fidelity with Khmer listeners, including blind/low-vision users.
- [ ] Detect compatible Khmer TTS engines on the device.
- [ ] Integrate selectable app-supported voice output.
- [ ] Add dubbing timeline and synchronization.
- [ ] Add independent original/Khmer volume controls and mix modes.
- [ ] Evaluate speaker consistency and expressive voice options.

## Phase 4 – Offline processing
See [OFFLINE_MULTILINGUAL_ASR_PLAN.md](OFFLINE_MULTILINGUAL_ASR_PLAN.md) for the approved six-language source scope (Thai, Chinese, Korean, Japanese, English including US English, and Lao), Whisper Android candidate, English-pivot prototype, and validation gates.
- [x] Select Karna-base for Khmer/English offline ASR and Anaksor OCR for Khmer/English text detection and recognition; verify model formats, licensing, and model split requirements.
- [x] Add Microsoft ONNX Runtime Android dependency (1.32.0) and restrict packaged native ABIs to ARM32/ARM64 for the intended Android device range.
- [ ] Implement verified, resumable model downloads with pinned revisions and SHA-256 checks (Karna model/vocabulary/config; Anaksor detector/recognizer/dictionary).
- [ ] Implement Karna audio preprocessing, ONNX inference, CTC decoding, and Khmer transcript output on-device.
- [ ] Implement Anaksor image preprocessing, DBNet++ text detection, SVTRv2 recognition, Khmer CTC decoding, and OCR output on-device.
- [x] Connect the offline OCR engine to bounded video sampling: inspect up to eight evenly spaced frames, cap recognition to 20 lines per frame, deduplicate repeated text, retain approximate observation timestamps, and recycle frame bitmaps. Physical-device accuracy/performance validation and richer scene-level OCR remain pending.
- [x] Add a TalkBack-labeled cancellation control for offline OCR; cancellation is checked between sampled frames and reports a distinct cancelled state.
- [x] Add cautious previous-frame text context to the experimental SmolVLM2 frame analyzer so each sampled image can report evidence-supported changes in visible posture, gestures, and object/person position; this is sparse 10-second sampling, not continuous motion tracking, and Khmer quality/device performance still require validation.
- [ ] Benchmark candidate on-device models for memory, speed, thermal load, and accuracy on target Android devices.
- [x] Add a TalkBack-labeled cancel control for offline Netra Khmer translation, checked between bounded translation segments with a localized cancellation state.
- [ ] Add local OCR, speech recognition, and TTS where supported.
- [ ] Add explicit capability indicators and network fallback.

## Phase 5 – Validation and release
- [ ] Test on multiple Android versions and device classes.
- [ ] Verify TalkBack navigation and audio coexistence.
- [ ] Test supported/unsupported video sources and DRM restrictions.
- [ ] Measure latency, memory, battery, data usage, and backend cost.
- [ ] Publish release notes and reproducible APK artifacts.

## Delivery rule
Report source changes, CI build results, and physical-device test results separately. Never describe a build as device-tested unless it has actually been installed and tested.

## Phase 2A – Deep understanding quality
- [x] Define timestamped event/evidence schema and confidence policy.
- [x] Add validated scene-scoped and whole-video narrative claim context.
- [x] Add deterministic, budget-limited adaptive frame-sampling plan using uniform coverage, scene-transition windows, and high-priority event timestamps (planning model only; no frame decoding or scene detection).
- [ ] Implement scene segmentation and detect scene transitions.
- [x] Add bounded timestamped frame extraction from sampling plans (one-frame-at-a-time callback, frame-count and resolution caps, cancellation, and per-frame failure accounting; on-device validation and AI analysis integration remain pending).
- [x] Add Android compressed audio-track packet extraction with timestamps and bounded resource limits (no PCM decoding yet).
- [ ] Add visual grounding, OCR, ASR, language detection, speaker-turn and sound-event adapters.
- [ ] Fuse multimodal evidence into a chronological event timeline.
- [x] Add validated analyzer-reported event relationship graph (non-causal relation types).
- [x] Add validated job-local glossary for consistent names and terminology.
- [x] Add cross-segment context memory for entity/speaker continuity (reference-grounded foundation).
- [x] Add evidence-validated person appearance and detailed body-part visibility model.
- [x] Add evidence-validated human action, posture, and movement-sequence observation model.
- [x] Add evidence-validated two-person interaction model for observable contact, affection gestures, and response cues.
- [ ] Implement temporal human-interaction recognition and evaluate false positives/negatives.
See [OFFLINE_POSE_AND_MOVEMENT_PLAN.md](OFFLINE_POSE_AND_MOVEMENT_PLAN.md) for the proposed MediaPipe Pose Landmarker path, temporal tracking design, limitations, and validation gates.
- [x] Add a pure Kotlin temporal pose-landmark reducer for left/right arm raise/lower transitions, with normalized torso-relative thresholds, confidence gating, hysteresis, stable track separation, and two-sample persistence; unit tests cover transient spikes, occlusion, and track isolation. This is not a pose detector and is not yet connected to video frames.
- [x] Add a MoveNet MultiPose output decoder for the pinned six-person `[1, 6, 56]` contract and map verified COCO-17 keypoint indices to the temporal reducer's canonical landmark subset; decoder unit tests cover shape, confidence, and box validation. Model inference is not connected yet.
- [x] Add conservative frame-to-frame person-track association using mutual-best box similarity and ambiguity rejection; unit tests cover stable movement, multiple separated people, ambiguous identity, and track expiry. This is not re-identification.
- [x] Add an on-demand, SHA-256-verified store for the pinned MoveNet MultiPose ONNX model and an ONNX Runtime CPU inference adapter that inspects the graph signature, applies bounded aspect-preserving letterbox preprocessing, decodes keypoints, and restores coordinates to the source frame. Runtime/device smoke testing is still pending.
- [x] Connect the bounded Android video-frame extractor and sampling plan to MoveNet inference, multi-person tracking, and temporal arm raise/lower event analysis through an offline pose-video analyzer.
- [x] Add accessible app controls for MoveNet model download/verification, safe cancellation/resume, deletion, bounded movement analysis, progress, and timestamped results. Only arm raise/lower events are reported; narration fusion and device validation remain pending.
- [ ] Verify real model loading/inference on ARM64 and ARM32 devices, then fuse pose events with scene descriptions, ASR/OCR evidence, and the chronological Khmer narration pipeline.
- [x] Add evidence-validated affect, interaction-tone, and broad apparent-age data models.
- [ ] Implement calibrated affect recognition and broad age-band estimation with bias/uncertainty evaluation.
- [x] Add timestamped, evidence-linked human cue records and temporal cue-window aggregation with quality gating and distinct-family evidence checks.
- [ ] Implement visual person/pose/face-part detection adapters and evaluate occlusion, motion blur, and diverse body presentations.
- [ ] Add semantic topic/activity/intent interpretation with observation-vs-inference separation.
- [ ] Add selective verification for contradictions and uncertain/high-impact events.
- [ ] Add Khmer narration planner that avoids dialogue overlap and prioritizes accessibility.
- [ ] Create diverse benchmark clips and human evaluation with Khmer speakers and blind/low-vision users.

## Phase 2B – Complete visual coverage and factual reporting

See [FACIAL_CUES_AND_AFFECT_ENGINEERING_PLAN.md](FACIAL_CUES_AND_AFFECT_ENGINEERING_PLAN.md) for the detailed cue-first, temporal analysis, evaluation, and safety contract.
- [x] Specify independent user control for permitted adult-scene narration, with safety restrictions that cannot be disabled.
- [x] Specify multi-cue facial-expression, body-language, and cautious apparent-affect analysis requirements.
- [x] Add persistent TalkBack-accessible adult-scene setting with independent stored preference and expose it with direct-description and explicit-language controls in the main settings UI (ON/OFF device verification remains pending).
- [x] Add a separate `describe_adult_scenes` flag to the Khmer narration API contract; default it off and enforce factual, clinical, non-graphic narration when enabled, with an age-uncertainty safety guard and regression tests.
- [x] Pass the saved adult-scene preference into the experimental offline frame-description prompt in Khmer and English; this is prompt guidance for sampled frames, not a validated age detector or full-video classifier.
- [ ] Connect the Android adult-scene preference to a complete evidence-backed narration workflow; the current app does not yet produce scene events for the composer.
- [ ] Verify adult-scene setting ON/OFF behavior on supported Android devices and confirm it does not disable other analysis features.
- [x] Add provider-neutral evidence data models for facial, gaze/head, posture/motion, gesture, interaction-response, and vocal-prosody cues; keep cues separate from uncertain affect interpretation.
- [x] Add timestamped cue-window aggregation, quality gating, and distinct-family evidence checks.
- [x] Add a human-cue evidence-coverage assessment with insufficient/limited/multi-cue readiness, modality coverage, and evidence references; it does not assign emotion or intent.
- [x] Add a validated participant-track index that groups appearance, motion, affect, age-band, and interaction observations by exact analyzer-assigned references across timestamps; it never merges identities.
- [ ] Implement actual visual/audio recognition adapters, participant-track continuity checks, calibrated abstention, and multi-cue apparent-affect interpretation.
- [ ] Benchmark affect accuracy, calibration, demographic/cultural variation, and false-positive/false-negative rates.
- [x] Define a complete visual truth policy for people, anatomy, objects, places, text, actions, spatial relationships, and audio context.
- [ ] Extend body-region observations to distinguish visible, partly visible, clothing-covered, occluded, out-of-frame, and unclear states.
- [ ] Implement actual body-region and object detection adapters; checklist values must come from model observations, not defaults.
- [ ] Add evidence-linked detail records for objects, clothing, environment, spatial relationships, and readable text.
- [ ] Add adaptive frame sampling and targeted re-analysis for important or uncertain intervals.
- [ ] Calibrate confidence and measure missed detections, false positives, and uncertainty across diverse video conditions.
- [ ] Validate Khmer narration with blind and low-vision users; ensure relevant observations are not silently omitted.
- [ ] Show processing-stage status so a data model or partial analysis is never presented as complete understanding.

The detailed requirements are in [COMPLETE_VISUAL_TRUTH_POLICY.md](COMPLETE_VISUAL_TRUTH_POLICY.md).


## Offline model integration verification (2026-12-25)

- Added `OfflineOcrModelStore`: downloads the Anaksor DBNet++ detector and SVTRv2 recognizer from the pinned Hugging Face revision `7b88e650814bb93a7a1b78524f980631d5806df8`.
- Both ONNX files are checked against the upstream SHA-256 values from the model specifications. Downloads are size-limited, written to temporary files, and moved into app-private storage only after checksum verification.
- The two OCR graphs total approximately 95 MB; they are not bundled into the APK. Users will need internet once to download them, after which the model files remain local.
- This downloader is model storage only: OCR image preprocessing, DBNet++ post-processing, text-line cropping, SVTRv2 inference and Khmer CTC decoding are still required before OCR can be used.
- Karna-base is confirmed as a 71M-parameter, 16 kHz mono Khmer/English CTC recognizer, but its exact Android-ready ONNX graph/config/vocabulary package and pinned checksums still need to be verified before implementing its downloader and decoder. Do not claim ASR is integrated until the complete model package is tested.
- ONNX Runtime Android increases the debug APK substantially (the current runtime-only APK is about 63.4 MB). Evaluate a reduced/custom ORT package before calling the app release-ready.
