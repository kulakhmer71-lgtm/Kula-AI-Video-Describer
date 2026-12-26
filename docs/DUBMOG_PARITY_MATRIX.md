# DubMog 2.3.13 Functional Parity Matrix

Date: 2026-12-26  
Reference: inspected APK bundle `com.dubmog.app_2.3.13.zip` and JADX 1.5.7 output.  
Rule: a feature is not marked complete merely because a label or button exists. "Implemented" requires working Kula code; "verified" requires an end-to-end test. Unknown details remain unknown until source/resource evidence or direct reference-app observation resolves them.

## Current parity count (2026-12-26)

Five major DubMog workflows are in scope: Live Voice, Dub Another App, Dub Website, Dub a File, and DubTheater. Dub a File is partially implemented; DubTheater now has a working entry route into the file/transcription/editor flow but is not a complete independent theater workspace. The other three workflows remain unimplemented beyond honest launcher/status entries. Therefore **all five workflows still have parity work remaining**, with File and Theater having partial foundations. The 81-entry language catalogue is implemented and covered by unit tests; exact picker interaction parity and physical-device accessibility still require verification.

## Language catalogue and picker

| Requirement | DubMog evidence | Kula status | Verification / gap |
|---|---|---|---|
| Full 81-entry language catalogue | `t9/q5.java` contains 81 ordered records with name, flag, locale tag, translation code, recognizer code. | Implemented as 81 ordered records in `LanguageCatalog.java`. | Data count and visible entries ported (81 total). Needs automated field-by-field regression test and UI picker test. |
| Locale variants and order | Reference records include separate Chinese, English, French, Portuguese and Spanish variants. | Same 81 names, flags, locale tags and translation codes are present in the port. | Preserve order and variant distinction; do not collapse regional variants. |
| Recognizer availability filtering | Reference helper `q5.d(u1)` filters records with a non-null recognizer code for one enum mode and returns all records for the other. | Kula preserves all 81 choices and maps 78 entries to language IDs present in pinned whisper.cpp v1.9.6. The multilingual base model serves those 77 entries; Khmer uses a dedicated Khmer-specialized model path. | The exact meaning and UI mapping of the obfuscated enum `u1` remains unknown. Akan, Kinyarwanda, and Zulu remain selectable and visible but are marked unavailable to this recognizer. Automated regression tests cover all 81 entries, regional variants, all 78 recognizer mappings, and the three unavailable entries. This is not 81-language offline ASR support, and engine-level language availability does not establish transcript quality. |
| Khmer source recognition | Reference catalogue has Khmer `km-KH` with a null recognizer code. | Kula maps Khmer to Whisper code `km` for its own offline Whisper path. | Intentional engine-specific difference, not an assertion about DubMog. Must be tested with actual Khmer audio and exposed clearly if unsupported. |
| Khmer target translation and speech | Reference language list includes Khmer; file pipeline uses cloud translation and cloud TTS callables. | Kula has independent Gemini 3.8 Flash Translation and Gemini 3.8 Flash TTS adapters in source; Firebase backend is not deployed or configured. | No verified Khmer speech output yet. |

## Workflow parity

| DubMog workflow | Confirmed reference evidence | Kula implementation status | Remaining work |
|---|---|---|---|
| Live Voice / conversation translation | Live Gemini WebSocket client classes and live translation UI strings. | Home route exists; no end-to-end live session. | Map exact controls/modes; implement secure WebSocket bridge; connect a currently Khmer-capable live model; test two-way audio and translated speech. |
| Dub Another App | `SystemDubService` and strings describe system/media capture and foreground service stages. | Home route exists; no working capture service. | Rebuild service lifecycle and media capture; map permissions, audio focus, start/stop and failure states; device-test supported apps. |
| Dub Website | Website dubbing workflow appears in reference resources. | Home route exists; no working browser/media pipeline. | Inspect exact web workflow and controls; implement supported browser/media capture; test navigation, playback and interruption. |
| Dub a File | Reference translation callable `proxyTranslate`, TTS callable `proxyTTS`, audio processing and export stages. | Partial pipeline exists: file import, audio extraction, Whisper ASR, cloud client interface, Khmer TTS interface, mixing and WAV/MP4 export code. | Backend is not deployed; no confirmed Khmer audio; no device validation; speaker diarization and duration-aware alignment are missing. |
| DubTheater | Reference strings describe imported video, language selection, timing adjustment and export. | Partial: the home-screen DubTheater entry now launches the file workflow in theater mode; after transcription it opens the manual editor for segment text, start/end time, and speaker A/B/C, then returns to dubbing/export. | Still missing a dedicated theater workspace, continuous timeline playback/seek synchronization, waveform or track view, richer segment navigation, and end-to-end comparison against the reference. The manual editor now includes per-segment source-audio preview using the selected start/end times. |

## File dubbing pipeline parity

| Stage | Kula status | Evidence-based limitation |
|---|---|---|
| Import media | Implemented in code | Physical-device file-picker and codec coverage not verified. |
| Extract/decode audio | Implemented in code | Device/container/codec compatibility not verified. PCM downmix now uses stateful linear interpolation to 16 kHz across decoder buffers; JVM tests cover upsampling, downsampling, chunk continuity, and 44.1 kHz frame count. |
| Offline speech recognition | Whisper.cpp path, 30-second chunking with 2-second overlap, and 78 language-ID mappings implemented | Model must be downloaded; per-language accuracy, Khmer recognition quality, and device performance not verified. |
| Translation to Khmer | Gemini 3.8 Flash Translation adapter implemented | Firebase backend not deployed; no end-to-end response verified. |
| Khmer TTS | Gemini 3.8 Flash TTS adapter implemented behind Firebase callable `proxyTTS`: sends Khmer text, `km-KH`, voice ID, style and speaking rate; validates returned WAV. Android system Khmer TTS is retained only as a local fallback. | DubMog's actual server-side provider is not embedded in its APK and remains unidentified. Kula explicitly selected Gemini 3.8 Flash TTS per the owner's direction; backend is not deployed, so real Khmer WAV output and device playback remain unverified. |
| Speaker diarization | Manual speaker assignment A/B/C is implemented in the accessible timeline editor; automatic diarization is not implemented. | Speaker tags are retained per segment and select independent Khmer voice slots A/B/C during synthesis. | Automatic speaker detection/diarization and speaker-identity verification remain required; manual labels must not be described as automatic. |
| Per-speaker voice assignment | Implemented for three manually assigned speaker slots A/B/C. | Each slot has an independent Khmer voice selector; output must still be verified with actual Khmer TTS and multi-speaker source files. |
| Timeline editing | Manual segment text, start/end time, and A/B/C speaker assignment implemented in the editor | No timeline waveform, seek/playback synchronization, visual per-speaker tracks, or pitch-preserving time-stretch alignment. Synthesized clips are now fitted to each transcript start/end window using WSOLA overlap/add (0.60x–1.67x duration ratio), with a linear fallback for very short clips. Synthetic-tone pitch stability has a unit test; real-voice quality and device timing remain unverified. |
| Original audio mix | Three mix presets implemented in code | Must test actual output levels and synchronization on device. |
| WAV export | Implemented in code | End-to-end output not verified on device. |
| MP4 export | AAC encode + original video remux implemented in code | Codec/container/device compatibility and final playback not verified. |

## TTS engine evidence and implementation boundary\n\nThe reference APK inspection confirms a Firebase callable named `proxyTTS` and on-device Android TextToSpeech discovery. The observable callable contract is Khmer text, language code `km-KH`, voice name, style and speaking rate, returning WAV audio content. Kula restores this callable as the primary TTS route and retains Android system Khmer TTS only as a fallback. The provider/model behind DubMog's server-side callable is not present in the APK and has not been identified. At the owner's explicit direction, Kula independently implements Gemini 3.8 Flash TTS behind its own callable; this is not claimed as an exact match to DubMog. Actual audio output remains unverified until Firebase is configured and deployed.\n\n## Reference-code reuse boundaries

- Reuse only inspected behavior, protocol contracts, and independently understandable algorithms within the user's stated authorization.
- Do not copy DubMog's private Firebase endpoints, project identifiers, credentials, account/quota/energy/paywall logic, private backend, model weights, or unrelated assets.
- Rebuild obfuscated or incomplete components, including the system dubbing service and app UI.
- Keep Kula free of ads, subscriptions, paywalls, credits, energy limits, and watermark restrictions.
- Keep the legacy archive untouched and do not use its code.

## Release gate

Do not claim DubMog parity or a finished app until:
1. All five workflows have been mapped screen-by-screen and implemented.
2. The 81-language catalogue and both picker modes are regression-tested against the reference.
3. Translation and Khmer TTS produce correct real output through a configured Kula backend.
4. Speaker handling, timeline alignment, mixing and export are exercised with representative files.
5. Accessibility is checked with TalkBack.
6. Each workflow passes end-to-end testing on a physical Android device.
