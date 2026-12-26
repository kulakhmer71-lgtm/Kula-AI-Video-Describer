# Offline ASR Model Review

## Purpose
Choose an offline speech-recognition runtime for Kula Dubbing without bundling large model weights inside the APK. Keep the 81-item source-language picker separate from the set of language IDs accepted by the pinned recognizer and from languages whose accuracy has been device-verified.

## Runtime integrated: whisper.cpp
- Upstream project: https://github.com/ggml-org/whisper.cpp
- Pinned release: v1.9.6, commit `96ec4d9823e9d0211944172da35f9f29134af990`.
- Project license: MIT; attribution and notice are in `THIRD_PARTY_NOTICES.md`.
- Android NDK/CMake build is configured for arm64-v8a and armeabi-v7a.
- GitHub Actions fetches the pinned source archive during the build; the full upstream source is not copied into this repository.
- JNI bridge and Java adapter are connected to the visible file-dubbing flow. Physical-device inference and TalkBack UI validation remain unverified.
- Upstream Android sample and build approach: https://github.com/ggml-org/whisper.cpp/tree/v1.9.6/examples/whisper.android
- It accepts 16 kHz, mono, 16-bit PCM WAV input in its CLI workflow; Android integration must convert/extract audio into the model's required PCM representation.
- Upstream recommends tiny/base model sizes for Android.
- Reference model sizes: multilingual tiny 75 MiB; multilingual base 142 MiB. Reported approximate memory use: tiny 273 MB; base 388 MB.
- These are upstream reference sizes, not a promise of performance on every phone.

## Khmer-specialized model candidate
- Model: https://huggingface.co/sengtha/whisper-base-khmer
- Model card describes Khmer ASR for 16 kHz mono audio and provides a GGML file for whisper.cpp.
- Mobile GGML quantized file: `ggml-base-khmer-q5_1.bin`, listed as 59.7 MB.
- Model card reports 72.6M parameters and self-reported FLEURS Khmer CER around 22.8 space-normalized / 23.9 raw. These are model-card results, not independent Kula tests.
- License shown by the model card: CC BY-SA 4.0. If redistributed, provide attribution, link the license, identify changes, and respect ShareAlike requirements for adapted material. CC BY-SA permits commercial use subject to its conditions.
- The model is specialized for Khmer; it is not the universal 81-language recognizer.

## Implemented model/runtime foundation
1. whisper.cpp JNI bridge runs CPU inference from a model file and returns segment text with timestamps.
2. Java adapter reads the normalized 16 kHz mono PCM16 WAV and passes floating-point samples to native inference.
3. Model downloader supports the multilingual base Q5_1 model and Khmer-specialized base Q5_1 model. Downloads are stored in app-private storage and SHA-256 verified before installation.
4. Model weights are not bundled in the APK; the APK stays small and models are downloaded separately.
5. The adapter processes audio in 30-second windows with 2-second overlap and can handle multi-minute recordings; the file dubbing preflight currently caps source audio at 10 minutes. Physical-device memory and processing-time measurements remain pending.
6. The language catalogue maps 78 of its 81 entries to language IDs present in the pinned Whisper.cpp v1.9.6 runtime. Regional variants share the engine language ID where appropriate; Filipino maps to `tl`, Javanese to `jw`, and Norwegian Bokmål to `no`. Akan, Kinyarwanda, and Zulu remain visible but are unavailable in this recognizer build. This mapping is engine-level availability, not proof of acceptable recognition quality for every language.
7. Timestamps are returned by Whisper. Speaker diarization and per-speaker gender/voice assignment remain separate capabilities and are not implemented automatically.

## Release gates
- Pin an upstream whisper.cpp release/commit and record its license and notices.
- Verify model file checksums and license metadata before downloading or shipping.
- Test audio decode/resampling, language detection, forced-language transcription, timestamps, and long-file chunking.
- Test at least one representative sample for every advertised source locale.
- Record device, Android version, model, model size, RAM peak, processing time, and transcript quality.
- Until those tests pass, status remains candidate/unknown, not supported.

## Current status
The native runtime bridge, WAV-to-float adapter, checksum-verified on-demand model downloader, long-file chunking, and visible Dub a File integration are in source. The language catalogue now enables 78 engine-recognized entries. CI and JVM mapping tests are the first validation layer; real-device inference, per-language quality, Khmer accuracy, memory use, and TalkBack behavior remain unverified.
