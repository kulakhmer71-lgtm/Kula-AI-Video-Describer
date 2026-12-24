"""OpenAI file-transcription adapter using the current gpt-transcribe model.

The API key is read only from backend environment configuration. The adapter
returns chunk-level timing because gpt-transcribe's current file response does
not provide word or speaker timestamps.
"""
from __future__ import annotations

import io
import os
import wave
import uuid
from typing import Sequence

import httpx

from app.speech import TranscriptResult, TranscriptSegment
from app.providers import ProviderName


OPENAI_TRANSCRIPTIONS_URL = "https://api.openai.com/v1/audio/transcriptions"
OPENAI_MODEL = "gpt-transcribe"
MAX_AUDIO_BYTES = 25_000_000


class SpeechProviderError(RuntimeError):
    """Sanitized provider failure; never includes credentials or uploaded audio."""


class OpenAISpeechAdapter:
    name = ProviderName.OPENAI

    def supports(self, task: str) -> bool:
        return task == "speech_transcription" and self.is_configured

    async def execute(self, task: str, payload: dict) -> dict:
        if not self.supports(task):
            raise SpeechProviderError("OpenAI adapter does not support this task.")
        audio_wav = payload.get("audio_wav")
        if not isinstance(audio_wav, bytes):
            raise ValueError("audio_wav bytes are required.")
        result = await self.transcribe_wav(
            audio_wav,
            chunk_start_ms=payload.get("chunk_start_ms", 0),
            full_audio_duration_ms=payload.get("full_audio_duration_ms"),
            language_hints=payload.get("language_hints", ()),
        )
        return result.model_dump(mode="json")

    def __init__(
        self,
        api_key: str | None = None,
        http_client: httpx.AsyncClient | None = None,
        timeout_seconds: float = 120.0,
    ):
        self._api_key = api_key if api_key is not None else os.getenv("OPENAI_API_KEY", "")
        self._http_client = http_client
        self._timeout_seconds = timeout_seconds

    @property
    def is_configured(self) -> bool:
        return bool(self._api_key.strip())

    def supports_language(self, language_tag: str) -> bool:
        # Language coverage must be verified against representative Khmer and
        # multilingual clips before this adapter advertises per-language support.
        return False

    async def transcribe_wav(
        self,
        audio_wav: bytes,
        *,
        chunk_start_ms: int = 0,
        full_audio_duration_ms: int | None = None,
        language_hints: Sequence[str] = (),
    ) -> TranscriptResult:
        if not self.is_configured:
            raise SpeechProviderError("OpenAI speech transcription is not configured.")
        if not audio_wav or len(audio_wav) > MAX_AUDIO_BYTES:
            raise ValueError("WAV upload must be between 1 byte and 25 MiB.")
        if chunk_start_ms < 0:
            raise ValueError("chunk_start_ms must not be negative.")
        if len(language_hints) > 10:
            raise ValueError("At most 10 language hints are allowed.")

        try:
            with wave.open(io.BytesIO(audio_wav), "rb") as wav:
                channels = wav.getnchannels()
                sample_width = wav.getsampwidth()
                sample_rate = wav.getframerate()
                frame_count = wav.getnframes()
                if channels not in (1, 2) or sample_width != 2:
                    raise ValueError("Audio must be mono or stereo signed PCM16 WAV.")
                if sample_rate < 8_000 or sample_rate > 96_000 or frame_count <= 0:
                    raise ValueError("WAV sample rate or duration is outside supported bounds.")
                duration_ms = round(frame_count * 1000 / sample_rate)
        except (wave.Error, EOFError) as exc:
            raise ValueError("Uploaded audio is not a valid PCM16 WAV file.") from exc

        chunk_end_ms = chunk_start_ms + duration_ms
        total_duration_ms = full_audio_duration_ms or chunk_end_ms
        if total_duration_ms < chunk_end_ms:
            raise ValueError("Audio chunk exceeds full_audio_duration_ms.")

        form_data: list[tuple[str, str]] = [
            ("model", OPENAI_MODEL),
            ("response_format", "json"),
        ]
        for language in language_hints:
            if not language or len(language) > 12 or not language.replace("-", "").isalnum():
                raise ValueError("Language hints must be short language codes.")
            form_data.append(("languages[]", language))

        boundary = "----KulaAudio" + uuid.uuid4().hex
        body_parts: list[bytes] = []
        for field_name, field_value in form_data:
            body_parts.extend([
                f"--{boundary}\\r\\n".encode("ascii"),
                f'Content-Disposition: form-data; name="{field_name}"\\r\\n\\r\\n'.encode("ascii"),
                field_value.encode("utf-8"),
                b"\\r\\n",
            ])
        body_parts.extend([
            f"--{boundary}\\r\\n".encode("ascii"),
            b'Content-Disposition: form-data; name="file"; filename="audio.wav"\\r\\n',
            b"Content-Type: audio/wav\\r\\n\\r\\n",
            audio_wav,
            b"\\r\\n",
            f"--{boundary}--\\r\\n".encode("ascii"),
        ])
        headers = {
            "Authorization": f"Bearer {self._api_key}",
            "Content-Type": f"multipart/form-data; boundary={boundary}",
        }
        owns_client = self._http_client is None
        client = self._http_client or httpx.AsyncClient(timeout=self._timeout_seconds)
        try:
            response = await client.post(
                OPENAI_TRANSCRIPTIONS_URL,
                headers=headers,
                content=b"".join(body_parts),
                timeout=self._timeout_seconds,
            )
            response.raise_for_status()
            payload = response.json()
        except (httpx.HTTPError, ValueError, KeyError, TypeError) as exc:
            raise SpeechProviderError("OpenAI transcription request failed.") from exc
        finally:
            if owns_client:
                await client.aclose()

        if not isinstance(payload, dict):
            raise SpeechProviderError("OpenAI returned an invalid transcription response.")
        text = payload.get("text")
        if not isinstance(text, str):
            raise SpeechProviderError("OpenAI returned an invalid transcription response.")
        raw_languages = payload.get("languages", [])
        detected_languages = []
        if isinstance(raw_languages, list):
            for item in raw_languages:
                if isinstance(item, dict) and isinstance(item.get("code"), str):
                    code = item["code"]
                    if 2 <= len(code) <= 35 and code.replace("-", "").isalnum():
                        detected_languages.append(code)

        # gpt-transcribe returns a chunk transcript and language detections, not
        # per-word timestamps or speaker labels. Never invent those details.
        segment_language = detected_languages[0] if len(detected_languages) == 1 else "und"
        segments = ()
        if text.strip():
            segments = (
                TranscriptSegment(
                    start_ms=chunk_start_ms,
                    end_ms=chunk_end_ms,
                    text=text,
                    language=segment_language,
                    confidence=None,
                    speaker_id=None,
                ),
            )

        try:
            return TranscriptResult(
                audio_duration_ms=total_duration_ms,
                segments=segments,
                detected_languages=tuple(dict.fromkeys(detected_languages)),
            )
        except Exception as exc:
            raise SpeechProviderError("OpenAI returned transcript data that failed validation.") from exc
