# Offline multilingual speech recognition plan

## Initial source-language scope

The first multilingual release target is exactly these six source languages:

| User-facing language | Whisper language code | Notes |
|---|---|---|
| Thai | `th` | Automatic detection and manual override |
| Chinese | `zh` | Initial scope means the general Chinese token; regional/script quality must be evaluated |
| Korean | `ko` | Automatic detection and manual override |
| Japanese | `ja` | Automatic detection and manual override |
| English | `en` | Includes US English; US English is not a separate language |
| Lao | `lo` | Must be tested with real Lao speech; language-token support is not an accuracy guarantee |

The application UI language (Khmer or English) is independent from the video's spoken source language. The default source-language mode should be automatic detection, with a user override available when detection is wrong. Future languages must be addable without changing the core pipeline.

## Candidate on-device ASR runtime

Use the official `ggml-org/whisper.cpp` implementation as the leading candidate, not as a completed integration. Its upstream project documents Android support, a C API, CPU inference, quantized models, and an Android sample. The Android sample demonstrates native CMake/NDK compilation and JNI-based inference.

- Upstream: https://github.com/ggml-org/whisper.cpp
- Android sample: https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android
- Model repository: https://huggingface.co/ggerganov/whisper.cpp
- Upstream license: MIT (verify the exact pinned source and model files again before distribution).

Whisper's multilingual tokenizer includes `th`, `zh`, `ko`, `ja`, `en`, and `lo`. This establishes language-token coverage only. It does not establish useful recognition accuracy for every accent, dialect, noisy soundtrack, or Lao recording.

## Model-size and device strategy

Do not bundle model weights inside the APK. Download the selected model on demand into app-private storage, pin the exact revision/file, verify SHA-256, support resumable downloads, and permit deletion.

Benchmark at least:
- multilingual `tiny` / quantized tiny as the low-memory fallback;
- multilingual `base` / quantized base as the initial quality-versus-memory candidate;
- multilingual `small` only on devices with sufficient RAM after measured peak-memory and thermal tests.

Upstream reference memory figures are approximate and vary by runtime, quantization, audio duration, and device. Do not use desktop figures as proof of Android suitability. Keep model loading and inference off the UI thread. The existing app supports ARM32 and ARM64; verify the chosen native build for both ABIs. If a model/runtime combination is ARM64-only, expose that capability explicitly and preserve the existing ARM32 functions.

## Speech-to-Khmer pipeline

The current Karna model is an English/Khmer recognizer and must not be presented as supporting the six-language scope. Keep it as a separate fallback only where its actual language coverage applies.

Proposed first offline route:

1. Decode the video's audio to bounded mono PCM at the sample rate expected by the selected Whisper model.
2. Detect the source language, or honor the user's manual source-language override.
3. Run Whisper multilingual transcription for source-language text and segment timestamps when the user needs a source transcript.
4. For the initial translation prototype, evaluate Whisper's multilingual `translate` task, which produces English text, then pass those English segments through the existing Netra English-to-Khmer model.
5. Preserve source segment start/end timestamps through the English-to-Khmer stage. Never fabricate word-level alignment when the models only provide segment timing.
6. Compare the translated Khmer against native-speaker reference translations for all six source languages before enabling the route by default.

The English pivot is a pragmatic prototype, not the final preferred architecture. It can compound ASR and translation errors, may lose idioms and culturally specific meaning, and must be evaluated separately for each source language. English input can go directly to Netra. If a direct multilingual-to-Khmer model with an acceptable commercial license, Android runtime, memory footprint, and quality is validated later, replace the pivot behind the same translation interface.

Whisper's `translate` task translates speech into English; it does not translate directly into Khmer. A source-language transcript and an English-pivot translation may require separate inference passes if both outputs are needed.

## Validation gate before claiming support

Build a test set for each language with clean dialogue, fast speech, overlapping speakers, background music, accents/dialects, and noisy audio. Include English varieties, Thai, Simplified/Traditional Chinese samples, Korean, Japanese, and Lao. Measure:
- language detection accuracy and wrong-language confidence;
- ASR error rate / human-rated transcript correctness;
- Khmer translation adequacy, omissions, names, numbers, and idioms;
- segment timestamp drift and overlap handling;
- peak RAM, inference speed versus audio duration, heat, battery, and cancellation;
- behavior on ARM32 and ARM64 Android 8+ devices.

Do not mark a language complete merely because Whisper exposes its language token. In particular, Lao remains a release-blocking validation item until real Lao test clips have been reviewed by competent speakers.

## Privacy and user experience

All offline audio remains on-device. The first model download requires internet; subsequent inference must work without a network connection. Clearly show model download size/progress, installed state, cancellation, deletion, and the fact that inference is offline. Never silently upload video or audio as a fallback.
