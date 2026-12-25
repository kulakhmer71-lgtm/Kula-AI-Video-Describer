# Kula Dubbing — Product and Engineering Plan

## Product promise
An Android dubbing and accessibility app that translates supported speech into Khmer and plays Khmer synthetic speech. The app must remain free: no advertisements, ad SDKs, Pro subscription, paywalls, or paid feature locks.

## Independence and preservation
- Implement features independently; do not copy DubMog proprietary source code, assets, model weights, private APIs, or branding.
- The original experimental video-describer project remains preserved in `archive/legacy-video-describer`.
- Reintroduce old modules selectively after each is reviewed and tested.

## Modes
1. File/Video Dubbing — first implementation target.
2. Web Dubbing — only where Android playback capture and source-app rules permit.
3. Live System Dubbing — requires MediaProjection consent and device-specific validation.

## First source languages
Thai, Chinese, Korean, Japanese, English (including US English as an English variant), and Lao. Khmer is the output language. Keep the pipeline extensible for additional languages.

## Processing pipeline
Input video/audio → media validation and decoding → timestamped speech segments → speech recognition (ASR) → speaker diarization and stable speaker IDs → Khmer translation → Khmer TTS → timestamp alignment → audio mixer and playback.

## Voice and playback
- Assign consistent synthetic voice identities to speakers; offer manual correction.
- Prefer voice presentation matching when supported by reliable speaker classification; never claim certainty when unavailable.
- Reflect observable vocal delivery (e.g. soft, loud, whispering, intense) without cloning identifiable voices without authorization.
- Provide independent original-audio and Khmer-dub volume controls.

## Accessibility and truthfulness
- Khmer-first interface and TalkBack labels/headings.
- Describe processing state and errors clearly.
- Never mark a mode ready until its end-to-end path works and produces actual Khmer audio.
- Distinguish observed facts from uncertainty; do not invent content.

## Platform constraints
- Android Storage Access Framework for user-selected files.
- Web/live capture requires MediaProjection permission; some apps, DRM-protected content, or device policies may block capture.
- CI build success does not replace physical-device and TalkBack testing.

## Acceptance gates for File/Video Dubbing
1. Select common video formats through Android document picker.
2. Read metadata and decode audio safely.
3. Run a verified ASR engine for the initial source languages.
4. Translate recognized speech into Khmer.
5. Generate actual Khmer speech with a verified offline-capable TTS path.
6. Align dubbed speech with source timestamps and provide original/dub volume controls.
7. Test on real Android devices with TalkBack.
