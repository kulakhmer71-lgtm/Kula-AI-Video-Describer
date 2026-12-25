# Offline Vision Model Integration Decision

Status: LiteRT-LM inference and an experimental bounded video-frame analysis path are integrated on ARM64. Khmer quality and target-device runtime behavior remain unvalidated.

## Goal

Add genuine on-device image understanding to the existing chronological frame/OCR/audio pipeline. The model must receive only locally decoded frames, return a short evidence-grounded observation, and never be described as having analyzed the full video when only sampled frames were inspected.

## Candidate

- Model: `litert-community/SmolVLM2-500M`
- Runtime: Google LiteRT-LM Android Kotlin API
- Model bundle: `SmolVLM2-500M.litertlm`
- Published bundle size: approximately 363 MB
- License stated by the model repository: Apache-2.0
- Base model: HuggingFaceTB/SmolVLM2-500M-Video-Instruct (image path)

References:
- Model card: https://huggingface.co/litert-community/SmolVLM2-500M
- Android runtime guide: https://developers.google.com/edge/litert-lm/android
- Multimodal API overview: https://developers.google.com/edge/litert-lm/api_overview

## Why this candidate

The model accepts image-plus-text input and can produce grounded text responses. LiteRT-LM provides a documented Android Kotlin API for local model loading and image attachments. The model is small relative to larger VLMs and has a quantized published bundle.

## Installer implementation

The Android app includes `OfflineVisionModelStore` and an accessible optional-model section. It pins the exact Hugging Face revision `307bf6d1018edd2c2d0903b92628151bdb5cc2b7`, expects exactly 363,085,824 bytes, and verifies SHA-256 `7b432bbc0a5c54ba15ecb2f039a7711c1cfb1fe38badec01397a076b5043f74e` before marking the model installed. Downloads use bounded HTTP Range resume, cancellation, app-private storage, and an explicit delete action.

The app now uses LiteRT-LM Android `0.19.0`, matching the runtime version range reported by the model card for this bundle. `OfflineVisionVideoAnalyzer` initializes the engine on a worker thread with CPU text and vision backends, sets `maxNumImages=1`, samples up to 12 frames at 10-second intervals from the first two minutes, compresses each frame to a private cache JPEG, and creates a fresh conversation for each image. The model card explicitly recommends one image per conversation. Analysis supports cancellation between frame calls, reports timestamps and truncation, and does not upload video or frames. LiteRT-LM native inference is gated to `arm64-v8a`; ARM32 OCR/ASR and other offline functions remain available.

This is an experimental image-by-image pipeline, not continuous video understanding. Khmer output quality and inference performance on target phones remain unvalidated.

## Important limitations and release gates

1. The model card provides image-caption examples in English and no validated Khmer benchmark. Khmer generation quality is not established. The app asks for Khmer when Khmer is selected, but output quality must be treated as experimental and checked against a curated Khmer evaluation set.
2. Published model size is about 363 MB, in addition to the existing OCR and ASR model downloads. Show storage requirements before download and allow cancellation/deletion.
3. The published performance figures are from newer flagship devices, not Android 8 devices or this project's target phones. No speed, memory, thermal, or battery claim is approved until measured on physical devices.
4. The initial integration uses CPU for both text and vision to avoid requiring vendor OpenCL libraries. GPU acceleration is not enabled. Runtime initialization, memory, latency, thermal behavior, and battery use still require physical-device tests.
5. LiteRT-LM Android native inference is treated as ARM64-only. The app keeps its ARM32/ARM64 package policy and gates only the VLM feature on `arm64-v8a`; verify the final APK's native libraries and install behavior on ARM32 devices.
6. Treat each model response as an uncertain observation, not ground truth. Keep frame timestamps, avoid identity/age/relationship/motive/emotion guesses, and expose uncertainty.
7. This bundle is treated as single-image visual question answering. The app samples frames independently and reports each observation chronologically; it must not imply continuous video understanding. Current limit: 12 frames, 10-second spacing, first two minutes only.
8. Offline means frames and prompts stay on-device. Model installation may require an initial Internet connection; after verified installation, inference must work with network disabled.

## Prototype acceptance tests

- Verify pinned model revision, exact file size and SHA-256 before accepting the download.
- Resume interrupted downloads safely; reject partial or hash-mismatched bundles.
- Load and run one local image with network disabled.
- Verify that each sampled frame is analyzed in a new conversation and that `maxNumImages=1` is set.
- Run a fixed test set covering people, body posture, visible actions, objects, indoor/outdoor scenes, low light, camera motion, text overlays, and ambiguous frames.
- Check factual precision and hallucination rate; explicitly score unsupported claims.
- Measure peak RAM, cold-start time, per-frame latency, heat, and battery use on target phones.
- Test TalkBack status, progress, cancellation, storage warnings, and failure recovery.
- Do not enable this model as the default production path until Khmer output and target-device tests pass. If Khmer quality fails, keep it as an optional visual-evidence engine and add a separately validated offline Khmer translation/generation model.

## Current application behavior

The existing Offline frame timeline, OCR, audio-energy analysis, and Karna ASR remain available independently. LiteRT-LM image inference and bounded chronological frame descriptions are now wired into the app for ARM64. Full-length video analysis, continuous motion understanding, validated Khmer generation/translation, speech translation, diarization, and Khmer narration remain incomplete.
