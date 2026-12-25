# Kula Dubbing — Product and Engineering Plan

## Product promise
A free Android dubbing app that translates supported speech into Khmer and plays Khmer synthetic speech. No advertisements, ad SDKs, Pro subscription, paywalls, energy/credit limits, or paid feature locks.

## First implementation scope
Build and validate these two modes first:
1. **Live Voice** — capture speech from the device microphone, recognize the selected source language, translate into Khmer, and speak the Khmer result.
2. **Dub a File** — let the user select a local video/audio file, extract and process its speech, translate it into Khmer, synthesize Khmer speech, align it to the media timeline, and mix it with the original audio.

Both modes are product requirements. Do not label a mode ready until it actually produces usable Khmer audio.

## Reference language catalogue
- Kula Dubbing exposes the same 81 source-language locale choices found in the inspected DubMog 2.3.13 client catalogue, preserving display names, flags, BCP-47 locale tags, and base language codes.
- Region variants remain separate (English AU/UK/US, French CA/FR, Chinese Mandarin/Taiwan, Spanish ES/US).
- Khmer (km-KH) is included in the source catalogue and remains the fixed target/output language.
- A matching selector does not prove every speech-recognition or translation provider supports every entry. Track provider capabilities separately and test them; never hide catalogue choices or claim universal engine support.

## Reference and code-use policy
- Use DubMog as a behavioral reference.
- Reuse extracted code only within confirmed permission and technically usable scope; otherwise independently implement equivalent behavior.
- Do not reuse DubMog branding, ads, Pro/paywall/credit systems, or unrelated UI.
- Keep archive/legacy-video-describer untouched; do not port old modules.

## App identity and accessibility
- App name: Kula Dubbing. Package: com.kula.dubbing.
- Khmer-first interface, independently designed.
- TalkBack support requires meaningful labels, logical focus order, headings, accessible status/error announcements, and large touch targets.
- Do not claim accessibility readiness until tested with TalkBack on physical devices.

## Processing architecture
Live Voice: microphone permission → speech capture/recognition → selected source locale → Khmer-capable translation → Khmer TTS → accessible playback and transcript.
Dub a File: document picker → media validation → audio extraction/decoding → timestamped recognition → speaker segmentation → Khmer translation → Khmer TTS → timeline alignment → original/dub mixer → playback/export.

## Translation and speech constraints
- Translation must explicitly support Khmer as target. Do not assume Google ML Kit Translation supports Khmer.
- The 81-entry selector is the catalogue, not a guarantee of provider coverage. Check current recognition and translation capability per provider.
- Android SpeechRecognizer may rely on remote service and is not guaranteed offline or continuous.
- Verify actual Khmer TTS output before claiming speech is ready.
- Keep recognition, translation, and synthesis behind provider interfaces.
- Maintain stable speaker IDs and manual voice assignment where automatic classification is unreliable.

## Privacy and platform constraints
- Request microphone permission only when Live Voice starts.
- File access uses Android Storage Access Framework and user-selected files only.
- Disclose when audio/text is sent to external providers.
- Codecs, protected media, and device policies may prevent processing.

## Acceptance gates
- Live: accessible microphone start/stop; recognition for every claimed supported catalogue language; Khmer translation; actual Khmer speech playback; transcript/status/errors; privacy and TalkBack checks.
- File: common audio/video selection; metadata and audio extraction; verified recognition; Khmer translation and TTS; timestamp alignment; independent original/dub volume; real-device and TalkBack tests.

## Build and release
- GitHub Actions builds a versioned APK artifact.
- CI success is not proof that media processing or Khmer speech works.
- Do not publish a test APK as feature-complete before acceptance gates pass.
