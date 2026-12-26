# Kula Dubbing implementation status

Updated: 2026-12-26

## Reference-aligned file dubbing workflow

The reference APK analysis confirms a file path with speech recognition, translation through a callable named `proxyTranslate`, speech generation through `proxyTTS`, then local audio processing. Kula Dubbing implements an independent pipeline with the same broad stages; it does not reuse decompiled proprietary source.

1. Select a source video with Android's document picker.
2. Decode its first audio track to 16 kHz, mono, PCM16 WAV.
3. Run the pinned whisper.cpp native runtime with a downloaded model.
4. Keep Whisper segment start/end timestamps in the transcript.
5. Send each segment to Kula's `proxyTranslate` callable using Gemini 3.8 Flash, a selected source-language code, and target Khmer.
6. Send each translated segment to `proxyTTS` using Gemini 3.8 Flash TTS with Khmer locale, selected voice, style, and speaking rate.
7. Verify the returned WAV data, then fit each Khmer clip to its Whisper start/end window with WSOLA overlap/add, preserving pitch more effectively than resampling. Ratios outside 0.60x–1.67x are rejected.
8. Mix Khmer narration with the original audio using the selected mode: muted original (0% original / 92% Khmer), equal mix (55% / 55%), or reduced original (20% / 92%).
9. Play the dubbed audio in-app or export it as a WAV file. An MP4 export path now encodes the mixed WAV to AAC and remuxes that audio with the original compressed video track, preserving video samples without re-encoding.

## Current implementation status

| Capability | Source status | Validation status |
|---|---|---|
| 81-item source-language picker | Implemented | Exact list still requires line-by-line comparison against the reference picker |
| Video selection and metadata | Implemented | Android device test pending |
| Audio decode and 16 kHz PCM WAV | Implemented | Device/codec matrix pending |
| Offline Whisper JNI runtime | Integrated, pinned source | Latest CI must confirm; physical-device inference pending |
| On-demand multilingual and Khmer model download | Implemented with SHA-256 checks | Download and inference test pending |
| Timestamped segment transcription | Implemented in native adapter with 30-second windows and 2-second overlap | Real audio accuracy test pending |
| Gemini 3.8 Flash segment translation | Client and callable adapter implemented | Firebase deployment and live API test pending |
| Gemini 3.8 Flash TTS WAV generation | Client and callable adapter implemented | Firebase deployment and actual Khmer audio test pending |
| Timeline placement and original-audio mixing | Start/end-aware clip placement and three selectable modes implemented in source: muted (0%/92%), equal (55%/55%), reduced original (20%/92%) | WSOLA pitch-stability unit test included; listening quality and physical-device synchronization tests pending |
| Khmer voice selection | 30 prebuilt voice choices exposed in UI | Khmer pronunciation/voice quality test pending |
| Speaking-rate control | UI slider (50%-200%, default 105%) passed to backend style instruction | Perceived rate control needs audio test |
| Translated Khmer text display | Implemented per segment | UI/TalkBack device test pending |
| Playback and WAV export | Implemented in source | Device test pending |\n| MP4 export | AAC encode plus original video-track remux implemented; supports AVC, HEVC, and MPEG-4 Visual video tracks | CI build and physical-device playback/export test pending |
| Live Voice | Not implemented yet | Requires a separate live session/streaming pipeline |
| Speaker diarization and automatic per-speaker voice assignment | Not implemented | Requires a dedicated diarization/validation stage |
| Multi-minute file chunking | Implemented in 30-second windows with 2-second overlap; file preflight caps source at 10 minutes | Physical-device memory/performance test pending |

## Cloud deployment configuration

The app never contains a Google provider API key. The backend obtains credentials from its Firebase Cloud Functions runtime service account.

Before online translation/TTS can run:
- Deploy `backend/functions` to a Firebase project in `us-central1`.
- Enable Cloud Translation and Vertex AI APIs.
- Grant the Functions runtime service account `roles/cloudtranslate.user` and `roles/aiplatform.user`.
- Set GitHub Actions repository secret `KULA_FUNCTIONS_BASE_URL` to the deployed Functions base URL, for example `https://us-central1-PROJECT_ID.cloudfunctions.net`.
- Pass it to Gradle as project property `KULA_FUNCTIONS_BASE_URL` when building.

The backend is currently source-only and has not been deployed because no Firebase project or authorized deployment credentials have been configured in this workspace. Do not expect cloud translation or TTS to work until that setup is completed.

## Accuracy and safety gates

- A visible 81-language choice is not proof that offline ASR supports all 81 languages. The pinned Whisper.cpp v1.9.6 runtime exposes language IDs for 78 catalogue entries; Akan, Kinyarwanda, and Zulu remain unavailable. Engine language-ID availability is not a guarantee of recognition quality.
- The multilingual Whisper model and Khmer-specialized model have different intended roles; both require real-device accuracy and performance checks. Filipino uses Whisper's `tl` ID, Javanese uses `jw`, and Norwegian Bokmål uses `no`.
- Segment timing is preserved at the ASR start timestamp. Current alignment uses WSOLA-style overlap/add to fit synthesized speech to the ASR segment duration, with a short-clip linear fallback. A synthetic-tone unit test checks approximate pitch stability. Real voice quality and physical-device listening/synchronization tests are still required. Segments requiring a duration ratio outside 0.60x–1.67x fail explicitly.
- The current mixer uses the user's selected single Khmer voice for all segments. It does not yet identify individual speakers or maintain different voices per person. The UI exposes the file-dubbing workflow and a clearly marked Live Voice placeholder; the redundant web-dubbing placeholder was removed.
- The app can export the mixed WAV as a separate audio file or create an MP4 by encoding the mixed audio to AAC and copying the original supported video track without re-encoding. MP4 compatibility, rotation metadata, duration alignment, and playback still require physical-device tests. Unsupported video codecs are rejected rather than silently re-encoded.
- No feature should be described as device-verified until tested on physical Android hardware with TalkBack.


## Per-job request cost protection

The file dubbing pipeline now memoizes identical source-text translation requests and identical Khmer speech requests within a single dubbing job. A repeated translation line is sent to Gemini only once per source-language/text pair; repeated identical Khmer text is synthesized only once per text/voice/style/rate combination. The cache is memory-only, is discarded when the job ends, limits translations to 512 entries, and limits cached WAV audio to 8 MiB total (2 MiB per clip). Larger audio responses are used normally but are not cached. This reduces duplicate billable requests without changing the selected Gemini models, voice, speaking-rate, or TTS workflow. It is not a price estimate or a global quota; Firebase billing alerts and backend-wide quotas are still required.


## Streaming audio timeline mixer

The WAV timeline mixer now writes the 24 kHz output in bounded 4,096-frame chunks. It reads only the matching source-audio window for each chunk and mixes overlapping Khmer voice clips into that window. It no longer allocates a full-length source PCM array and a full-duration float mix array at the same time. The output remains 24 kHz mono PCM16 WAV, with original-audio and voice gains preserved. JVM tests cover source duration/sample alignment and voice overlay. Device profiling with long recordings and multiple simultaneous clips is still required; the 10-minute duration limit remains.
