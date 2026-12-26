# DubMog 2.3.13 Decompiled-Code Reuse Audit

Date: 2026-12-26
Reference: `com.dubmog.app_2.3.13.zip`
Inspection source: JADX 1.5.7 output in the GitHub Actions artifact `DubMog-Recursive-Inspection-Report` (run 51835114179).
Authorization scope stated by the project owner: inspect code extracted from the APK, identify usable portions, reuse what works, and rebuild problematic or unusable portions. This audit does not assume permission for unrelated assets, private backend access, model weights, credentials, or third-party libraries beyond their own licenses.

## Decision summary

The extracted application code is **not a drop-in Android source project**. Most app logic is obfuscated and depends on many renamed internal classes, Firebase services, Compose-generated code, and proprietary backend behavior. We should selectively port stable algorithms and protocol contracts into Kula's own package and architecture, and rewrite parts whose decompilation is incomplete or unsafe.

## Reuse classification

| Decompiled component | What inspection shows | Decision for Kula |
|---|---|---|
| `t9/q5.java` | 81 language records (display name, flag, locale, translation code, recognizer code). The extracted class itself depends on obfuscated helpers. | **Data already ported.** `LanguageCatalog.java` contains the same 81 locale choices. Kula intentionally uses `km` for Khmer Whisper recognition, while the reference record has no Android recognizer code for Khmer. |
| `t9/i4.java` | 1,742-line reconstructed file translation implementation. Firebase callable `proxyTranslate`, region `us-central1`, fields `text`, `targetLanguage`, `engine`, response `translation`; extensive account, quota, error and analytics handling. | **Do not copy wholesale.** Extract the callable contract and error categories only. Reimplement a clean client for Kula's own authorized backend; do not reuse DubMog's private endpoint or account/quota code. |
| `t9/e5.java` | 734-line reconstructed TTS/audio pipeline. Firebase callable `proxyTTS`, fields `text`, `languageCode`, `voiceName`, `speakingRate`, response `audioContent`; mixes Android TTS, Firebase auth/firestore and local media processing. | **Do not copy wholesale.** Keep the observed request/response contract as a behavioral reference. Rebuild the Kula TTS adapter and audio pipeline without DubMog's account, energy, or billing logic. |
| `t9/i5.java` and `i0/g1.java` | Gemini Live WebSocket implementation and callbacks; old model string `models/gemini-3.5-live-translate-preview`; heavily coupled to obfuscated callbacks, OkHttp internals, and app state. | **Port protocol behavior, rewrite implementation.** Preserve session setup, bidirectional audio, transcripts, server events, resumption and error handling where confirmed. Use a current Khmer-capable model and Kula's secure backend; never embed provider credentials in the APK. |
| `t9/gd.java` | Small Android TextToSpeech wrapper with locale selection and fallback behavior. | **Potentially reusable after clean-room rewrite.** The class is short but still has obfuscated fields and fallback behavior that may speak English when Khmer is unavailable. Kula must fail clearly rather than silently claim Khmer audio. |
| `com/dubmog/app/SystemDubService.java` | 643-line system/media capture foreground service. JADX failed to reconstruct `onStartCommand`; output contains `UnsupportedOperationException` for the missing method. It depends on many obfuscated service/state classes. | **Rewrite.** Use the service lifecycle and MediaProjection/audio-capture behavior as a specification only. Do not copy this incomplete class. |
| `com/dubmog/app/MainActivity.java` | Compose activity shell; UI content is generated through obfuscated Compose functions and app-state classes. | **Rebuild UI.** Use the inspected strings and behavior map to reproduce screens/workflows in Kula's accessible UI. Direct source copy will not compile independently. |
| `com/dubmog/app/ExportService.java` | Foreground export notification/progress service; tied to app-specific helpers and resource IDs. | **Rewrite with Android APIs.** Reproduce user-visible progress, cancellation and foreground execution; do not bring over unrelated billing/branding behavior. |
| `res/values/strings.xml` | Useful labels, warnings, stages, and descriptions reveal the user workflows and edge cases. Also includes ads, Pro, Energy, credits and watermark/paywall messaging. | **Use as behavioral evidence only.** Translate/adapt relevant functional labels to Khmer. Exclude all ads, subscriptions, paywalls, energy and watermark restrictions from Kula. |

## Confirmed DubMog workflows found in resources

The extracted strings describe more than a single file picker:
1. Live voice/conversation translation (Standard and Pro Live modes).
2. Dub another app's media live using system/media capture.
3. Dub a website live.
4. Dub a selected video file and export a dubbed copy.
5. DubTheater workflow for an imported video, including language selection, timing adjustment, and export.

These workflows must be included in the parity checklist. Their exact screen-by-screen behavior still needs to be mapped from the reconstructed UI and any available visual reference; strings alone do not prove every control or screen.

## Current Kula gap assessment

- Kula already has the 81-entry language data catalogue, with Khmer Whisper recognition explicitly enabled for its own ASR path.
- Kula currently has a file-based offline Whisper transcription path, translation/TTS pipeline interfaces, WAV output and an MP4 muxer implementation. Build success does not prove these features work on a physical phone.
- Kula's current main screen is a single programmatic Android Activity. It is not yet a screen/workflow match for DubMog's Compose UI.
- Kula's Live Voice control is explicitly unavailable; no working live session is implemented.
- Kula does not yet implement Dub Another App, Dub Website, or a full DubTheater editor/timeline workflow.
- Kula has no speaker diarization or stable per-speaker voice assignment yet.
- Kula's cloud functions are not deployed or configured. DubMog's private Firebase functions cannot be assumed accessible to Kula.

## Implementation order

1. Build a feature-by-feature reference parity matrix from the decompiled strings, app code, manifest, and available screenshots. Mark each item as confirmed, inferred, or unknown.
2. Reproduce the home navigation and separate Live Voice, Dub Another App, Dub Website, Dub a File, and DubTheater flows in Kula's Khmer-first TalkBack-accessible UI.
3. Reimplement file pipeline stages with independently testable interfaces: audio extraction, ASR, translation, speaker segmentation, Khmer TTS, timeline alignment, mixing, and export.
4. Implement Live Voice with a secure server-side session bridge and a currently supported Khmer-capable live model.
5. Implement media projection/capture and website dubbing only after their permissions, lifecycle, audio routing and UX are mapped.
6. Validate each workflow with automated tests and physical-device tests. Do not claim parity until the workflows have been exercised end-to-end.

## Safety and provenance rules

- Keep the original DubMog APK and extracted inspection archive unchanged as references.
- Do not copy private endpoints, Firebase project identifiers, secrets, user data, ad/billing systems, or private model weights.
- Do not copy decompiled files wholesale when they depend on unavailable obfuscated classes or contain JADX reconstruction failures.
- When a small algorithm is independently understandable and compatible, port only that portion, document its source/provenance, and add tests.
- All Kula implementation changes remain on the existing `main` branch. Do not touch the legacy archive.
