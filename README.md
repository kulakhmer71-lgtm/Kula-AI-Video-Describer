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
This is a clean starting scaffold, not a completed dubbing engine. Speech recognition, Khmer translation, speaker diarization, Khmer TTS synthesis, synchronization, and audio mixing must each be connected and validated before the corresponding feature is enabled.
