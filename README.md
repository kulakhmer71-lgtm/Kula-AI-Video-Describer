# Kula Dubbing

An ad-free, TalkBack-first Android dubbing app. This branch is the clean implementation line for the new product.

## Product rules
- No advertisements, ad SDKs, subscriptions, Pro tier, paywalls, or paid feature locks.
- Khmer is the primary target language.
- Reimplement desired dubbing workflows independently; do not copy proprietary source code, assets, or private APIs.
- Never label an unfinished engine as working.
- Existing video-analysis code is preserved on `archive/legacy-video-describer` and will be reviewed and integrated selectively after the new dubbing pipeline is validated.

## Planned modes
- File / Video Dubbing
- Web Dubbing (where capture is permitted)
- Live System Dubbing (with Android capture permission and source-app restrictions explained)
- Source-language selection and Khmer translation
- Stable synthetic voice assignment per speaker
- Independent original and dubbed audio volume controls
- Khmer-first TalkBack-accessible interface

Initial source-language target: Thai, Chinese, Korean, Japanese, English (including US English as a variant), and Lao.

## Engineering status
- File/video dubbing pipeline: implemented in stages; still requires real-device validation.
- Offline ASR: Whisper-based transcription with the initial source-language set.
- Offline speaker diarization: sherpa-onnx with a quantized Pyannote segmentation model and 3D-Speaker embedding model. Model weights download on demand; the segmentation model is about 1.5 MB and the embedding model about 40 MB. Both downloaded model files are checked against pinned SHA-256 digests before inference. Audio is loaded into one normalized float buffer, with a heap guard before inference.
- Khmer translation and Gemini 3.8 Flash TTS: backend adapters are staged but are not live until Firebase/Vertex AI is configured and deployed.
- Timeline editing, speaker A/B/C assignment, dubbed audio/video export, and original-audio mixing: implemented but require device-level verification.
- Web dubbing and live system dubbing: not implemented yet.

A successful CI build verifies compilation and JVM tests only; it does not prove native inference, model download, diarization quality, cloud availability, or device compatibility.
