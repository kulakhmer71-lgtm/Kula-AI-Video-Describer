# Offline English-to-Khmer translation

## Current implementation

The app can optionally download and run the pinned Netra-NMT ONNX model locally:

- Upstream code/model project: https://github.com/netra-ai-lab/Netra-NMT
- Model repository: https://huggingface.co/Netra-Lab/Netra-NMT
- Model revision: `7c650316bdd92a7039383e7108cf066cb0b9d108`
- Runtime: ONNX Runtime Android, CPU execution provider
- Tokenizer: SentencePiece4J 1.0.2 (pure Java)
- Approximate model payload: 189 MB (encoder, decoder-step graph and SentencePiece model)

The model is not bundled into the APK. The user explicitly downloads it from the app. Files are stored in app-private storage. The downloader reads the manifest from the pinned Hugging Face revision, checks every required graph/tokenizer payload against the manifest SHA-256, supports HTTP range resume, and refuses to open an incomplete or mismatched bundle.

## Processing flow

1. Decode the selected video's audio locally and run the existing Karna-base ASR.
2. Keep the recognized text segments and their approximate ASR time ranges.
3. Normalize each English segment, add the Netra `<2km>` target-language marker, and encode with the matching SentencePiece model.
4. Run the ONNX encoder once per segment and autoregressively run the decoder-step graph on CPU.
5. Decode generated tokens and remove model-inserted spaces between Khmer script characters.
6. Display the Khmer translation beside the original recognized text, retaining the ASR segment time range.

No video, audio, transcript, or translation request is uploaded by this workflow. Model download requires internet once; inference can run offline after successful installation.

## Important limitations

- This is an experimental English-to-Khmer translation path. The model also supports Khmer-to-English upstream, but this app integration currently exposes only English-to-Khmer.
- It translates only text returned by ASR. Recognition errors, missed speech, and incorrect language assumptions can therefore affect translation.
- The app preserves ASR segment timestamps. They are not word-level forced alignment and do not yet synchronize synthesized Khmer speech with video playback.
- The current integration uses greedy decoding and translates one ASR segment at a time.
- Translation quality, tokenizer parity against upstream SentencePiece, memory use, speed, and ONNX graph compatibility still require validation on supported Android devices with the downloaded model.
- This feature does not generate audio. Android system TTS can read the displayed Khmer text only if a Khmer voice is installed; synchronized dubbed audio is a separate future stage.
- It does not perform speaker diarization.

## Third-party notices

- Netra-NMT: MIT License (see the upstream repository and model card for their current notices).
- SentencePiece4J: Apache License 2.0.
- ONNX Runtime: MIT License.

This document describes the implementation and does not claim that physical-device translation tests have passed.
