# Offline Khmer TTS engine evaluation

Updated: 2026-12-26

## Decision status

No model has been integrated or shipped yet. The app currently has no verified offline Khmer speech synthesis. The file-dubbing pipeline still calls the configured Kula cloud TTS callable. This document compares public model candidates before selecting one for Android.

## Candidates

| Candidate | Android-relevant format / size | Voices and capability | License / limitations | Assessment |
|---|---|---|---|---|
| sombochea/zio-tts | ONNX, about 121 MB | Khmer VITS, 23 voices, 24 kHz; speed and expressive scale inputs | CC BY-SA 4.0; research release; known mispronunciations, no published objective evaluation, neutral emotion only | Best first on-device multi-voice prototype candidate if ShareAlike obligations are accepted and device benchmarks pass. |
| sengtha/khmer-tts-female-v2 | ONNX, about 115 MB | Khmer VITS, one female voice, 22.05 kHz | CC BY-SA 4.0; attribution and ShareAlike requirements; single speaker | Good single-voice fallback candidate, but does not meet multi-speaker voice choice. |
| sethartykun/kh-tts Bopha | ONNX Piper voice, about 64 MB downloaded separately | One female voice; Khmer phonemizer normalizes Khmer to IPA | Code MIT; voice CC BY-SA 4.0; preview quality, some robotic sound and rare-word errors | Smaller model, but requires porting or implementing the Khmer phonemizer and license notices. |
| VannethYann/VoxPocket-TTS-Khmer-onnx | Multiple ONNX graphs, about 3.4 GB total | Khmer/English expressive voice-cloning architecture | Apache-2.0 for the conversion; generation loop is not included in the ONNX bundle and must be implemented; too large for the initial Android target | Not suitable for the first mobile offline build. |
| khmerttsopensource/khmer-tts | Transformers safetensors, about 332 MB | Khmer VITS, one model | CC BY-NC 4.0; requires PyTorch/Transformers or a separate ONNX export | Do not use for a general-purpose public app because of non-commercial license restriction and Android integration work. |

## Recommended engineering path

1. Prototype Zio TTS as a separately downloaded ONNX model, not bundled in the APK. Keep download optional and show model size, voice count, license attribution, and storage requirement before download.
2. Verify the model's tokenizer, speaker IDs, and ONNX input/output contract against the upstream reference implementation. Do not infer or invent the runtime contract.
3. Add a small Android ONNX Runtime / sherpa-onnx inference adapter only after the model can be executed reproducibly in CI.
4. Add model integrity verification (pinned revision, file size, SHA-256), cancellation, resume/retry, and accessible progress announcements.
5. Test Khmer spelling coverage, numbers/dates, punctuation, long text, pronunciation, speed, voice separation, RAM, latency, battery and thermal behavior on a physical Android phone.
6. Keep cloud TTS available as a separate option. Do not silently substitute cloud for offline or claim offline mode when the model is absent.

## License gate

The leading Zio and sengtha candidates are CC BY-SA 4.0. Before distributing their weights or derivative model files, include the required attribution and preserve the applicable ShareAlike terms. The repository currently has no root LICENSE file, so the app's distribution license and model-license compatibility must be decided before shipping either candidate. No model weights have been copied into this repository.

## Sources

- Zio TTS model card and file listing: https://huggingface.co/sombochea/zio-tts
- sengtha Khmer VITS ONNX model card and file listing: https://huggingface.co/sengtha/khmer-tts-female-v2
- kh-tts package and voice-license details: https://pypi.org/project/kh-tts/
- VoxPocket ONNX conversion and size/architecture notes: https://huggingface.co/VannethYann/VoxPocket-TTS-Khmer-onnx
- Khmer VITS Transformers model and license: https://huggingface.co/khmerttsopensource/khmer-tts
