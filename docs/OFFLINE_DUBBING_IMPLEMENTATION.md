# Offline Dubbing Implementation

## Goal

Provide a complete on-device pipeline for foreign-language video playback with Khmer speech:
1. Decode the selected video's audio locally.
2. Recognize speech and preserve segment timestamps.
3. Translate recognized speech to neutral Khmer locally.
4. Synthesize Khmer speech locally.
5. Play the generated speech in synchronization with the video, with play, pause, seek, stop, and original-audio controls sharing one playback clock.

No API key, remote inference, or upload of the selected media is required in Offline mode.

## Verified current state (2026-12-25)

- `OfflineKarnaAsrEngine` runs ONNX CTC speech recognition on-device and returns coarse window-level segments. Its source explicitly states that it does not diarize or translate.
- `runOfflineKarnaAsr()` displays recognized text and creates a transcript JSON response, but does not invoke any local translator or speech synthesizer.
- The existing `TextToSpeech` object is Android system TTS. It is initialized for Khmer and only reads the current transcript view when the user presses the read button. It is not an application-bundled voice model and is not connected to video playback.
- The existing video player starts and pauses independently of TTS. Therefore pressing Play currently cannot produce a Khmer dubbed track.
- The current ASR processing limit is five minutes per run. The vision model is image-by-image analysis and is not part of the speech dubbing path.

## Candidate local components evaluated

### English ↔ Khmer translation

Candidate: Netra NMT (77M parameters).
- Project: https://github.com/netra-ai-lab/Netra-NMT
- Model repository: https://huggingface.co/Netra-Lab/Netra-NMT
- ONNX assets documented by the project: encoder 136 MB, decoder-step 52 MB, SentencePiece tokenizer about 0.9 MB; approximately 189 MB total.
- CPU inference is supported by its reference implementation.
- The model is designed for English ↔ Khmer; English → Khmer is its stronger direction.
- Model/code license is MIT. Some upstream training datasets have separate third-party terms; review those terms before commercial redistribution.
- Important engineering requirement: this is a custom ONNX encoder/decoder with KV-cache decoding, SentencePiece tokenization, Khmer word segmentation, and de-segmentation. It cannot be integrated by merely adding two ONNX files or calling a generic single-graph API. The Android port must reproduce the reference preprocessing and decoding and pass parity tests.

### Khmer speech synthesis

Candidate: Zio TTS.
- Model repository: https://huggingface.co/sombochea/zio-tts
- ONNX inference inputs documented by the model: token IDs, input lengths, scales, and speaker ID; 24 kHz output.
- Includes several Khmer voice IDs, allowing stable character-to-voice assignments.
- Code is Apache-2.0; model is CC BY-SA 4.0 because of share-alike training data.
- The model card describes it as a research release with some mispronunciations, no published MOS/CER evaluation, neutral voices only, and best results with short utterances (under about 15 seconds). It does not provide emotional voice control yet.
- It must be evaluated on real film dialogue before becoming the default. The app must provide attribution and comply with CC BY-SA 4.0 if this model is distributed.

## Required implementation sequence

1. **Offline translation runtime**: port Netra NMT preprocessing, SentencePiece tokenization, encoder, and incremental decoder to Android ONNX Runtime. Pin an immutable model revision and verify every downloaded file with SHA-256. Use CPU as the safe baseline. Test English → Khmer parity against the upstream reference examples before exposing the feature.
2. **Khmer TTS runtime**: integrate a compatible multi-speaker ONNX model with verified model metadata, tokenizer, speaker map, checksums, and license attribution. Generate PCM/WAV locally and test Khmer pronunciation, memory use, and synthesis speed.
3. **Timestamped dubbing data**: replace coarse 25-second ASR windows as the sole timing unit. Split speech into sentence/utterance intervals with reliable start/end times; translate each utterance separately and retain its original timing and speaker assignment. Do not pretend window boundaries are sentence boundaries.
4. **Synchronized player**: create a single playback controller for video and dubbed audio. Schedule utterances from the video position, pause/resume/seek both together, cancel stale queued speech on seek, and handle TTS generation that finishes after its intended start. Offer original audio, Khmer dubbing, and mixed audio modes.
5. **Long-video/resource handling**: process in bounded chunks, cache generated audio in app-private storage, show progress and cancel controls, clean temporary files, and avoid loading an entire feature-length film into memory.
6. **Validation**: automated tokenizer/model parity tests, audio timestamp tests, cancellation/seek tests, ARM32/ARM64 build tests, and real-device checks for CPU load, battery, memory, playback drift, and TalkBack accessibility.

## Current delivery status

This document records the implementation plan and verified model candidates only. The offline translation, local Khmer voice synthesis, and synchronized dubbing playback are **not yet implemented**. Do not label Offline dubbing as complete until all five pipeline stages work end-to-end with network disabled and a real video test passes.
