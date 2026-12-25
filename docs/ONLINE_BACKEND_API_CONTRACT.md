# Online Backend API Contract

Status: client-side request code exists; a production backend is not included or verified.

This document records the exact contract the Android client currently expects. It is not a claim that a hosted service or API key is already available.

## Authentication and security

- Both endpoints must use HTTPS.
- The Android client sends `Authorization: Bearer <token>`.
- The token is an application/backend access token. Do not put a paid model-provider secret API key inside the APK.
- Keep provider API keys on the backend server, in server-side secret storage. The backend validates the app token, enforces quotas, and calls the selected provider.
- The user must explicitly enable cloud processing and consent for each cloud operation.
- The current speech endpoint receives extracted audio only, not the original video file.
- The current client clears the token input after each request; persistent credential storage is not implemented.

## 1. Speech transcription

Request:

`POST {BASE_URL}/v1/speech/transcribe`

Headers:
- `Authorization: Bearer <token>`
- `Content-Type: multipart/form-data`
- `Accept: application/json`

Multipart fields:
- `cloud_processing_consent=true`
- `consent_notice_version=<version>`
- `chunk_start_ms=0`
- `full_audio_duration_ms=<duration>`
- `file=<mono PCM WAV audio>`

The client currently limits the uploaded WAV to 25,000,000 bytes and expects a successful JSON response with this shape:

```json
{
  "transcript": {
    "audio_duration_ms": 12000,
    "detected_languages": ["en"],
    "segments": [
      {
        "start_ms": 0,
        "end_ms": 2400,
        "text": "Example spoken words.",
        "language": "en",
        "speaker_id": "speaker_1"
      }
    ]
  }
}
```

Each segment must contain valid `start_ms`, `end_ms`, and non-empty `text`. Speaker and language fields may be omitted by the backend, but then continuity/language information is unavailable.

## 2. English-to-Khmer transcript translation

Request:

`POST {BASE_URL}/v1/speech/translate-km`

Headers:
- `Authorization: Bearer <token>`
- `Content-Type: application/json; charset=utf-8`
- `Accept: application/json`

JSON body:
- `segments`: 1–500 ordered timestamped source segments. Each contains `id`, `start_ms`, `end_ms`, `text`, and `source_language`; `speaker_id` is optional.
- `neutral_khmer=true`
- `preserve_explicit_language=<user setting>`
- `cloud_processing_consent=true`
- `consent_notice_version=<version>`

The backend must return:

```json
{
  "translation_executed": true,
  "target_language": "km",
  "translations": [
    {
      "id": "segment_0",
      "start_ms": 0,
      "end_ms": 2400,
      "translated_text": "ឧទាហរណ៍អត្ថបទដែលបានបកប្រែ។",
      "speaker_id": "speaker_1"
    }
  ]
}
```

The client rejects responses unless translation is explicitly confirmed, target language is `km`, the number/order of segments is unchanged, and every translated segment is non-empty.

## Current limitations

- No production backend URL, provider credentials, deployment, or live endpoint has been configured or tested.
- Supplying an API key alone will not make Online work. A backend implementing both contracts above is required.
- The existing client currently transcribes and translates text only. It does not synthesize Khmer dubbing audio or synchronize it with video playback.
- Cloud requests are separate from Offline processing. Offline must continue to work without a network connection or API key.
- Before exposing Online controls again, test authentication, consent enforcement, upload limits, timeouts, malformed responses, server errors, privacy retention, and actual Khmer translation quality.
