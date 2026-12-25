# Kula Dubbing — Product and Engineering Plan

## Product promise
A free Android dubbing app that translates supported speech into Khmer and plays Khmer synthetic speech. No advertisements, ad SDKs, Pro subscription, paywalls, energy/credit limits, or paid feature locks.

## First implementation scope
Build and validate these two modes first:
1. **Live Voice** — capture speech from the device microphone, recognize the selected source language, translate into Khmer, and speak the Khmer result.
2. **Dub a File** — let the user select a local video/audio file, extract and process its speech, translate it into Khmer, synthesize Khmer speech, align it to the media timeline, and mix it with the original audio.

Both modes are product requirements. Work through their end-to-end paths and report any unsupported step honestly; do not label a mode ready until it actually produces usable Khmer audio.

## Reference and code-use policy
- Use DubMog as a behavioral reference for the capabilities and workflow the user selected.
- Reuse code extracted from its APK only where the user has the necessary permission and the extracted code is technically usable.
- If code cannot be lawfully or technically reused, implement an independent replacement with equivalent intended behavior.
- Do not reuse DubMog branding, paid-service restrictions, advertising, Pro/paywall/credit systems, or unrelated video-service UI.
- Keep the legacy experimental project untouched in `archive/legacy-video-describer`; do not port its old modules into this new app.

## App identity and accessibility
- App name: Kula Dubbing.
- Package: com.kula.dubbing.
- Khmer-first interface, independently designed.
- TalkBack support is a core requirement: meaningful control labels, logical focus order, headings, accessible status/error announcements, large touch targets, and no icon-only controls.
- Do not claim accessibility readiness until tested with TalkBack on physical devices.

## Initial source languages
Thai, Chinese, Korean, Japanese, English (including US English as an English variant), and Lao. Khmer is the output language. Keep the language pipeline extensible.

## Processing architecture
Live Voice:
microphone permission → speech capture/recognition → source text → Khmer-capable translation provider → Khmer TTS → accessible playback and transcript.

Dub a File:
document picker → media validation → audio extraction/decoding → timestamped speech recognition → speaker segmentation/identity → Khmer-capable translation provider → Khmer TTS → timeline alignment → original/dub audio mixer → playback/export.

## Translation and speech constraints
- A translation engine must explicitly support Khmer as a target language. Do not assume Google ML Kit Translation can translate into Khmer; its published translation-language list does not include Khmer.
- Android SpeechRecognizer may rely on a remote recognition service and is not a guaranteed continuous/offline recognizer. Use it only with clear user consent and disclose device/service limitations.
- Verify Khmer TTS availability on the target device before announcing that speech output is ready.
- Keep translation, recognition, and synthesis behind provider interfaces so supported engines can be replaced without redesigning the UI.
- Maintain stable speaker IDs and allow manual voice assignment where reliable automatic classification is unavailable.

## Privacy and platform constraints
- Request microphone permission only when Live Voice is started.
- File access uses Android Storage Access Framework and only user-selected files.
- Explain when audio/text may be sent to an external recognition or translation provider.
- Some codecs, protected media, and device policies may prevent processing.

## Acceptance gates — Live Voice
1. Start/stop microphone capture accessibly.
2. Recognize each initial source language on supported devices.
3. Translate recognized speech into Khmer using a verified Khmer-capable provider.
4. Generate and play actual Khmer speech.
5. Show source transcript, Khmer translation, processing state, and recoverable errors.
6. Verify privacy disclosure and TalkBack operation.

## Acceptance gates — Dub a File
1. Select common audio/video formats through Android document picker.
2. Read metadata and extract/decode audio safely.
3. Run verified speech recognition for the initial source languages.
4. Translate recognized speech into Khmer.
5. Generate actual Khmer speech and align it to source timestamps.
6. Mix dubbed and original audio with independent volume controls.
7. Verify output on real Android devices with TalkBack.

## Build and release
- GitHub Actions builds a versioned APK artifact.
- CI success is not proof that the media pipeline or device TTS works.
- Do not publish a test APK as feature-complete until its stated acceptance gates pass.
