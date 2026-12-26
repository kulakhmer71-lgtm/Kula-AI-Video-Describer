# Gemini Translation and Khmer TTS integration

## Selected models

- Translation: `gemini-3.8-flash` through Vertex AI `generateContent`.
- Speech synthesis: `gemini-3.8-flash-tts` through Vertex AI `generateContent`.
- Endpoint location: `global`.

These are the models explicitly selected for Kula Dubbing. This does not imply that the private server-side provider used by DubMog has been identified.

## Khmer language support

Google's current Gemini 3.8 TTS supported-language table explicitly lists Khmer. The TTS model automatically detects the input language; Kula sends Khmer transcript text and validates that the response is a WAV file before passing it to the timeline mixer.

## Request contract

The TTS request follows Google's documented REST schema:

```json
{
  "contents": [{
    "role": "user",
    "parts": [{
      "text": "សួស្តី",
      "speechMetadata": { "style": "warm, natural Khmer speech" }
    }]
  }],
  "generationConfig": {
    "responseModalities": ["AUDIO"],
    "speechConfig": {
      "voiceConfig": { "voice": "Kore" }
    }
  }
}
```

Unary `generateContent` returns complete WAV audio (16-bit PCM, 24 kHz, mono) by default. Kula decodes the Base64 inline data, verifies the RIFF/WAVE header, then decodes the PCM for timeline fitting and mixing.

## Speaker voice handling

Kula currently sends one TTS request for each transcript segment and selects the voice assigned to Speaker A, B, or C. This preserves each character's selected voice across the timeline and supports more than two speakers. Google's native multi-speaker TTS request supports exactly two speakers per request; for more than two voices, Google's guidance is to synthesize each speaker turn individually and concatenate the audio. Kula's per-segment approach is therefore intentional.

## Speaking rate and expressive delivery

The Kula speaking-rate slider is sent as a rate value and converted into a concise pace instruction in `speechMetadata.style`, because Gemini TTS controls pacing through style metadata rather than a numeric `speakingRate` request property. Emotion and delivery style are also carried in turn-level style metadata. The transcript itself is kept verbatim so that instructions are not accidentally spoken aloud.

## Verification status

- [x] Model IDs and Vertex AI REST endpoint match Google's current documentation.
- [x] Khmer is listed among supported Gemini 3.8 Flash TTS languages.
- [x] Request/response fields match the documented single-speaker REST contract.
- [x] WAV output format matches the existing timeline decoder's 24 kHz input.
- [ ] Firebase project and Vertex AI API configured.
- [ ] Cloud Functions deployed with App Check and runtime IAM.
- [ ] Real Khmer synthesis tested using the deployed Kula backend.
- [ ] Speaker A/B/C voice consistency, emotional styles, and long-form timeline synchronization tested on an Android device.

## References

- [Google Cloud: Generate speech with Gemini TTS](https://docs.cloud.google.com/gemini/platform/models/text-to-speech)
- [Google Cloud: Gemini 3.8 Flash](https://docs.cloud.google.com/gemini/platform/models/gemini/3-8-flash)
