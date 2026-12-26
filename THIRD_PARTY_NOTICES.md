# Third-party notices

## whisper.cpp

Kula Dubbing builds against whisper.cpp v1.9.6, pinned to commit
96ec4d9823e9d0211944172da35f9f29134af990. whisper.cpp is distributed under the MIT License.
Upstream: https://github.com/ggml-org/whisper.cpp

## Multilingual Whisper base Q5_1 model

The optional `ggml-base-q5_1.bin` model is provided by the ggerganov/whisper.cpp model
repository under the MIT license. The app downloads it on demand and verifies SHA-256
before installing it into app-private storage.
Model source: https://huggingface.co/ggerganov/whisper.cpp

## Khmer Whisper base Q5_1 model

The optional `ggml-base-khmer-q5_1.bin` model is provided by
sengtha/whisper-base-khmer under CC BY-SA 4.0. The model card requires attribution to
DDD-Cambodia and the model contributors and requires derivatives to be shared alike.
Kula Dubbing downloads the model on demand rather than bundling its weights.
Model source: https://huggingface.co/sengtha/whisper-base-khmer

Attribution: Khmer ASR model trained and released by iAny (E-KHMER Technology), using
DDD-Cambodia Khmer speech data and community-contributed voice data. Model card:
https://huggingface.co/sengtha/whisper-base-khmer
License: https://creativecommons.org/licenses/by-sa/4.0/

## sherpa-onnx Android runtime

Kula Dubbing uses sherpa-onnx Android runtime v1.13.5 for offline speaker diarization.
The runtime is distributed under the Apache License 2.0.
Upstream: https://github.com/k2-fsa/sherpa-onnx

## pyannote segmentation 3.0 ONNX model

The optional speaker-segmentation ONNX model is converted from pyannote/segmentation-3.0.
The upstream model is distributed under the MIT License, Copyright (c) 2023 CNRS.
The model is downloaded on demand and is not bundled in the APK.
Upstream: https://huggingface.co/pyannote/segmentation-3.0

## 3D-Speaker ERes2Net speaker-embedding ONNX model

The optional 3D-Speaker ERes2Net model is distributed under the Apache License 2.0.
The model is downloaded on demand and SHA-256 verified before use.
Upstream: https://huggingface.co/csukuangfj/speaker-embedding-models
SHA-256: f1ee61be04000b50392a63442e5dd9feaea7e81dddd494d3647cf1c3d88a1498
