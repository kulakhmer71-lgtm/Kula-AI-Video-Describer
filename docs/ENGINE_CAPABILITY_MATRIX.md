# Kula Dubbing — Provider Capability Matrix

This matrix separates the 81 visible source-language choices from the languages that a concrete recognition or translation provider has actually been verified to support.

## Status meanings
- `verified`: tested end-to-end with the named provider and a representative sample.
- `provider-documented`: provider documentation lists the language, but Kula has not yet completed an end-to-end test.
- `unknown`: no verified evidence yet; do not advertise this capability as working.
- `unsupported`: provider explicitly does not support the language.

## Current implementation status

| Pipeline stage | Current adapter/provider | Khmer support | Status |
|---|---|---:|---|
| Source speech recognition | Not integrated yet | N/A | unknown |
| Speech recognition offline | Not integrated yet | N/A | unknown |
| Text translation | Google Cloud Translation Advanced v3 adapter in backend | Target `km` requested by adapter | Adapter code present; cloud project, IAM, deployment and real tests pending |
| Khmer speech synthesis | Gemini TTS adapter in backend | Khmer requested by adapter | Adapter code present; cloud project, IAM, deployment and real audio tests pending |
| Media extraction and timestamp alignment | Not integrated yet | N/A | unknown |
| Live microphone streaming | Not integrated yet | N/A | unknown |

## Catalogue policy
The Android selector retains all 81 reference locale choices. A catalogue entry is not proof that any selected ASR provider supports it. Keep each locale visible, but report provider availability separately and fail clearly when a provider cannot process a selected language. Never silently substitute English or another language.

## Required per-locale validation
For every locale, record:
1. Exact BCP-47 locale tag and provider language code.
2. Recognition provider/model and whether it supports batch and streaming audio.
3. Translation provider/model support into Khmer.
4. Khmer TTS provider/model and whether returned audio is valid and intelligible.
5. Offline/online requirement, network disclosure, and tested device/OS.
6. Sample result, date, and pass/fail reason.

## Release gate
Do not mark a language supported until speech recognition, Khmer translation, and actual Khmer audio playback pass together. Do not mark Live Voice or Dub a File ready until its complete user flow passes on a physical Android device with TalkBack.
