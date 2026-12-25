# Kula Dubbing — Product Rebuild Plan

## Product direction
Build an original, TalkBack-first Android dubbing app using the functional feature set observed in DubMog as the product reference. Reimplement behavior independently; do not copy proprietary source code, assets, branding, private APIs, or model files.

## Non-negotiable product rules
- No advertisements, ad SDKs, subscriptions, Pro tier, paywalls, or paid feature locks.
- Khmer is the primary target/output language.
- Keep controls accessible with TalkBack and provide Khmer UI.
- Do not show an engine as available until its end-to-end path is implemented and validated.
- Preserve existing useful analysis source code; disconnect unfinished engines from the active user workflow rather than deleting valuable analysis work.
- Clearly disclose Android capture limitations: other apps may block playback capture or use DRM; system-wide dubbing requires user-granted capture permission.
- Do not claim offline or real-time capability until the relevant models/services work on supported devices.

## Main user-facing modes
1. **Web Dubbing** — open a web page/video inside the app and translate audible speech into Khmer where capture is permitted.
2. **Live System Dubbing** — user-started Android playback capture through MediaProjection/AudioPlaybackCapture where the source app allows it.
3. **File / Video Dubbing** — select a local video/audio file, recognize speech, translate it into Khmer, synthesize dubbed speech, and play it with the source.
4. **Language Settings** — choose source language or automatic detection; Khmer is the initial target. Initial source-language plan: Thai, Chinese, Korean, Japanese, English (including US English as a variant), and Lao.
5. **Speaker Voice Settings** — maintain stable synthetic voice assignment per speaker; offer male-presenting and female-presenting voice choices based on audible voice characteristics, with manual override.
6. **Audio Mix** — independently control original audio and Khmer dubbed audio, including mute-original and balanced/lowered-original presets.
7. **Playback & Accessibility** — play, pause, seek, stop, progress/status announcements, readable transcript, and TalkBack labels/headings.

## Existing code to preserve, but not expose as working until validated
- Video frame and audio timeline extraction.
- Timestamped PCM decoding, normalization, windowing, and voice activity segmentation.
- OCR and sampled-frame analysis.
- Pose/movement analysis and speaker/voice continuity data models.
- Evidence, event, and timeline models for future scene narration.
- Existing model downloaders and experimental inference engines, retained in an isolated legacy/experimental area until individually verified.
- Backend client and API contracts retained separately; no API key or backend is assumed to exist.

## Active workflow architecture
Input (Web / Android playback capture / File)
-> capture permission and source validation
-> audio decoding and timestamped speech segmentation
-> speech recognition with selected/detected source language
-> speaker diarization and stable speaker IDs
-> Khmer translation
-> Khmer TTS voice selection/synthesis
-> timestamp alignment and playback mixer
-> accessible playback controls and transcript.

Each processing stage must expose explicit capability and failure state. A failed stage must stop dependent stages and explain the reason in Khmer; never present a fabricated transcript or audio result.

## Implementation sequence
### Phase 1 — Foundation and safe separation
- Record the new product scope and feature acceptance criteria.
- Inventory all existing UI, engine entry points, model assets, and permissions.
- Introduce a clean dubbing workflow boundary.
- Keep old analysis code intact while removing unfinished engines from the primary navigation only after confirming the UI wiring and dependencies.

### Phase 2 — File dubbing vertical slice
- Select and inspect a local media file.
- Extract audio and timestamped speech segments.
- Connect one verified speech recognition path, one verified Khmer translation path, and one available Khmer TTS path.
- Produce synchronized Khmer playback and original/dubbed volume controls.
- Test on real Android devices and with TalkBack.

### Phase 3 — Speaker continuity and language coverage
- Add speaker diarization, persistent speaker IDs, stable synthetic voice assignment, and manual correction.
- Expand validated source languages: Thai, Chinese, Korean, Japanese, English, and Lao.

### Phase 4 — Web and live system dubbing
- Add in-app web playback/capture where permitted.
- Add explicit MediaProjection permission flow for system playback capture.
- Handle blocked capture, DRM, unsupported source apps, buffering, latency, and stop/revoke lifecycle.

### Phase 5 — Reconnect video understanding
- Integrate preserved scene/frame/pose/OCR analysis into optional Khmer scene narration.
- Keep dialogue dubbing and visual scene description separately configurable.

## Acceptance criteria
- No ad SDK, ad placement, Pro/subscription/paywall screen, or locked feature.
- Every visible action performs a real operation or is clearly marked unavailable/under development.
- File dubbing produces actual Khmer audio, not merely displayed text.
- Speaker voice assignment remains stable across segments and can be manually changed.
- Original and dubbed audio volumes are independently adjustable.
- Web/system capture clearly reports when Android/source-app policy prevents capture.
- TalkBack can identify and operate every control in Khmer.
- CI success is reported separately from physical-device validation.
