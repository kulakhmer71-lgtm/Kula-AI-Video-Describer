# Offline ASR Model Review

## Purpose
Choose an offline speech-recognition runtime for Kula Dubbing without bundling large model weights inside the APK. Keep the 81-item source-language picker separate from verified provider/model coverage.

## Runtime candidate: whisper.cpp
- Upstream project: https://github.com/ggml-org/whisper.cpp
- Project license: MIT (verify the exact pinned release and bundled notices before distribution).
- Upstream explicitly supports Android and provides Android sample projects.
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

## Proposed architecture (not yet integrated)
1. Use whisper.cpp as the offline Android inference runtime.
2. Offer a multilingual Whisper model download on demand for supported non-Khmer source languages. Start by benchmarking tiny vs base on the actual target phones; do not claim all 81 languages work until the catalogue is cross-checked and each locale is tested.
3. When the selected source language is Khmer, optionally use the Khmer-specialized 59.7 MB GGML model after the licensing notice is included in the app's third-party notices.
4. Store models in app-private storage, verify downloads with pinned SHA-256 values, allow pause/resume or retry, and show model download/storage status to TalkBack.
5. Keep the app install small; model files are downloaded separately and retained for offline use.
6. Keep timestamps and speaker segmentation as separate capabilities. Whisper transcription alone does not prove reliable diarization or per-speaker gender/voice assignment.

## Release gates
- Pin an upstream whisper.cpp release/commit and record its license and notices.
- Verify model file checksums and license metadata before downloading or shipping.
- Test audio decode/resampling, language detection, forced-language transcription, timestamps, and long-file chunking.
- Test at least one representative sample for every advertised source locale.
- Record device, Android version, model, model size, RAM peak, processing time, and transcript quality.
- Until those tests pass, status remains candidate/unknown, not supported.

## Current status
This is a model evaluation note only. No ASR model weights or native whisper.cpp runtime have been added to the APK yet.
