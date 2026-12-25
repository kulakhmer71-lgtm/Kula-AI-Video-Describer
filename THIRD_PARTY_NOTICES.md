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
