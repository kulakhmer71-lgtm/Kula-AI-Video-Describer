# DubMog 2.3.13 Reference Analysis

Date: 2026-12-26  
Reference archive: `com.dubmog.app_2.3.13.zip`  
Inspection: JADX 1.5.7 decompilation of bundled APK splits; static inspection only.

## Scope and limitations

This document records observable client-side implementation evidence from the supplied APK bundle. Decompiled Java-like source is reconstructed output, not original source. It may be incomplete or inaccurate. The APK does not contain the provider's complete cloud backend, private model weights, or server-side implementation. No proprietary source is copied into Kula Dubbing by this analysis. Reuse of any proprietary material remains subject to explicit permission and its scope.

## Confirmed client-side architecture

### File dubbing translation

The reconstructed class `t9.i4` calls the Firebase Functions callable `proxyTranslate` in region `us-central1`, with a 60-second timeout. Its request fields are:

- `text`: recognized source text
- `targetLanguage`: requested target language
- `engine`: selected translation engine

The response is read from `translation`. The code distinguishes error cases including sign-in, network, empty response, quota, and server errors. The app's strings also refer to Android speech services and file-dubbing listening/transcription stages.

### File dubbing speech generation

The reconstructed class `t9.e5` calls Firebase Functions callable `proxyTTS` in `us-central1`, with a 45-second timeout. Request fields include:

- `text`: Khmer or other target-language text
- `languageCode`: target language code
- `voiceName`: selected voice
- `speakingRate`: 1.05 in the inspected call site

The response is read from `audioContent`, then passed to a local file/audio processing stage. This confirms that file-dubbing TTS is cloud-backed in this code path; it is not evidence that the app ships a standalone offline Khmer neural TTS model.

### Live translation

The client includes a Gemini Live WebSocket path. Reconstructed source contains model identifier `models/gemini-3.5-live-translate-preview` and a Google Generative Language WebSocket endpoint. The code passes a target language code into the live session. This is separate from the Firebase callable used by file dubbing.

### On-device translation dependency

The APK includes Google ML Kit Translate components and native translation JNI code. This establishes that an on-device translation path is packaged or integrated. It does not establish that ML Kit's on-device model supports Khmer as a target language in the user's tested workflow. The file-dubbing translation call shown above uses the cloud callable `proxyTranslate`.

### Device TTS fallback

The reconstructed class `t9.gd` creates Android `TextToSpeech` and attempts to set the requested locale. If the locale is unavailable, it explicitly falls back to US English. This is a device TTS fallback, not proof that device TTS provides Khmer voice output. The app's language list includes Khmer (`km-KH`), but language-list presence alone does not prove the installed TTS engine has a Khmer voice.

## What is not confirmed by this APK

- The source code or exact model/provider behind the Firebase Functions `proxyTranslate` and `proxyTTS` server endpoints.
- Whether those cloud endpoints are still active or accessible to Kula Dubbing.
- The exact implementation of speaker diarization, gender/voice assignment, and voice consistency. A `voiceName` parameter is visible, but it does not prove automatic gender detection.
- Whether a complete offline file-dubbing path supports Khmer translation and Khmer speech.
- The full original source code; JADX output is reconstructed and can be incomplete.

## Implications for Kula Dubbing

1. Preserve the user's requested DubMog-like workflow: source speech recognition, translation to Khmer, per-speaker voice selection where technically supported, audio generation, timeline synchronization, and original-audio mixing.
2. Keep Live Voice and Dub a File as separate pipelines. The inspected reference uses different client-side routes for live translation and file dubbing.
3. Do not label the current Kula Dubbing scaffold as a working dubbing engine. The current APK is only a UI/file-picker scaffold.
4. Do not silently substitute a new TTS engine or translation model. First document what the reference actually uses, then explain any unavailable cloud dependency and obtain the user's agreement before selecting a replacement.
5. Do not assume the reference's private Firebase endpoints can be reused. Their backend is not included in the APK, and access/authorization has not been established.
6. Keep the app free of ads, paywalls, subscriptions, and credit/energy locks as requested.

## Inspected reconstructed source locations

- `t9/i4.java`: file-dubbing translation callable `proxyTranslate`
- `t9/e5.java`: file-dubbing TTS callable `proxyTTS`
- `t9/gd.java`: Android TextToSpeech initialization and locale fallback
- `i0/g1.java` and `t9/i5.java`: Gemini Live WebSocket setup
- `t9/q5.java`: language list includes Khmer `km-KH`
- `com/dubmog/app/MainActivity.java`: application entry UI and lifecycle
- `com/dubmog/app/ExportService.java`: foreground export service and progress stages

## Inspection artifact

The complete JADX/static-inspection output is available as the GitHub Actions artifact **DubMog-Recursive-Inspection-Report** from run 51835114179. It contains reconstructed source and inspection reports; it is not an original source release.
