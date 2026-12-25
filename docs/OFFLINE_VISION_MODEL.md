# Offline Vision Model Integration Decision

Status: candidate selected; verified model installer and accessible download controls are integrated. LiteRT-LM inference and video-frame analysis are not yet integrated.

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

The Android app now includes `OfflineVisionModelStore` and an accessible optional-model section. It pins the exact Hugging Face revision `307bf6d1018edd2c2d0903b92628151bdb5cc2b7`, expects exactly 363,085,824 bytes, and verifies SHA-256 `7b432bbc0a5c54ba15ecb2f039a7711c1cfb1fe38badec01397a076b5043f74e` before marking the model installed. Downloads use bounded HTTP Range resume, cancellation, app-private storage, and an explicit delete action. The UI clearly states that the model is not yet connected to video analysis and Khmer output quality is not validated.

## Important limitations and release gates

1. The model card describes the base SmolVLM family as English-language. Khmer generation quality is not established. Do not present its output as Khmer or translate it by simply asking it to write Khmer until a Khmer evaluation set demonstrates acceptable accuracy.
2. Published model size is about 363 MB, in addition to the existing OCR and ASR model downloads. Show storage requirements before download and allow cancellation/deletion.
3. The published performance figures are from newer flagship devices, not Android 8 devices or this project's target phones. No speed, memory, thermal, or battery claim is approved until measured on physical devices.
4. The current bundle's GPU graph and runtime compatibility must be tested. Provide a CPU fallback only if the exact bundle/runtime combination is verified; otherwise show an explicit unsupported-device message.
5. Preserve the project's ARM32/ARM64 build policy. If LiteRT-LM native runtime cannot support ARM32, keep the current non-VLM Offline pipeline usable on ARM32 and gate only the optional VLM feature to verified ABIs.
6. Treat each model response as an uncertain observation, not ground truth. Keep frame timestamps, avoid identity/age/relationship/motive/emotion guesses, and expose uncertainty.
7. This candidate is for single-image visual question answering. The app must sample frames independently and combine observations chronologically itself; it must not imply continuous video understanding.
8. Offline means frames and prompts stay on-device. Model installation may require an initial Internet connection; after verified installation, inference must work with network disabled.

## Prototype acceptance tests

- Verify pinned model revision, exact file size and SHA-256 before accepting the download.
- Resume interrupted downloads safely; reject partial or hash-mismatched bundles.
- Load and run one local image with network disabled.
- Run a fixed test set covering people, body posture, visible actions, objects, indoor/outdoor scenes, low light, camera motion, text overlays, and ambiguous frames.
- Check factual precision and hallucination rate; explicitly score unsupported claims.
- Measure peak RAM, cold-start time, per-frame latency, heat, and battery use on target phones.
- Test TalkBack status, progress, cancellation, storage warnings, and failure recovery.
- Do not enable this model as the default production path until Khmer output and target-device tests pass. If Khmer quality fails, keep it as an optional visual-evidence engine and add a separately validated offline Khmer translation/generation model.

## Current application behavior

The existing Offline frame timeline, OCR, audio-energy analysis, and Karna ASR remain available independently. The VLM installer is now integrated, but LiteRT-LM inference, frame-to-model calls, chronological semantic aggregation, Khmer translation, and full Offline Khmer video narration are not complete.
