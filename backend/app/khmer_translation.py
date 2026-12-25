"""Evidence-preserving translation of timestamped speech segments into Khmer."""
from __future__ import annotations

import json
import os
from typing import Literal

import httpx
from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator

from app.speech import LANGUAGE_TAG_PATTERN


RESPONSES_URL = "https://api.openai.com/v1/responses"
DEFAULT_MODEL = "gpt-6.3-astra"
MAX_SEGMENTS = 500
MAX_INPUT_CHARS = 48_000


class SpeechTranslationSegment(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    id: str = Field(min_length=1, max_length=64)
    start_ms: int = Field(ge=0)
    end_ms: int = Field(gt=0)
    text: str = Field(min_length=1, max_length=1200)
    source_language: str = Field(pattern=LANGUAGE_TAG_PATTERN, max_length=35)
    speaker_id: str | None = Field(default=None, pattern=r"^[A-Za-z0-9_-]{1,40}$")

    @field_validator("text")
    @classmethod
    def text_not_blank(cls, value: str) -> str:
        value = value.strip()
        if not value:
            raise ValueError("Speech segment text must not be blank.")
        return value

    @model_validator(mode="after")
    def valid_times(self):
        if self.end_ms <= self.start_ms:
            raise ValueError("Segment end_ms must be after start_ms.")
        return self


class KhmerTranslationRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    segments: tuple[SpeechTranslationSegment, ...] = Field(min_length=1, max_length=MAX_SEGMENTS)
    neutral_khmer: bool = True
    preserve_explicit_language: bool = False
    cloud_processing_consent: bool
    consent_notice_version: str = Field(min_length=1, max_length=32)

    @model_validator(mode="after")
    def unique_chronological_segments(self):
        ids: set[str] = set()
        previous_start = -1
        for segment in self.segments:
            if segment.id in ids:
                raise ValueError("Segment IDs must be unique.")
            if segment.start_ms < previous_start:
                raise ValueError("Segments must be ordered chronologically.")
            ids.add(segment.id)
            previous_start = segment.start_ms
        return self


class KhmerTranslationResult(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    id: str
    start_ms: int
    end_ms: int
    translated_text: str = Field(min_length=1, max_length=1600)
    source_language: str
    speaker_id: str | None = None


class KhmerTranslationProviderError(RuntimeError):
    """Sanitized translation-provider failure."""


def build_translation_instructions(neutral_khmer: bool, preserve_explicit_language: bool) -> str:
    style = (
        "Use natural, neutral, easy-to-understand spoken Khmer. Avoid slang, strongly regional wording, "
        "and overly formal language."
        if neutral_khmer else
        "Use clear, natural Khmer while preserving the source speaker's register and tone."
    )
    wording = (
        "Preserve source-grounded profanity and explicit wording faithfully in Khmer; never intensify or add it."
        if preserve_explicit_language else
        "Soften profanity and explicit wording while preserving the speaker's meaning."
    )
    return (
        "Translate each supplied speech segment into Khmer. Return only a JSON object with a translations "
        "array. Each item must contain exactly id and translated_text, matching one input id exactly once. "
        "Do not merge, split, reorder, omit, summarize, or add segments. Do not invent words or context. "
        "Preserve names and numbers when possible. If speech is unintelligible, use a short Khmer note that "
        "the words are unclear instead of guessing. " + style + " " + wording
    )


class OpenAIKhmerTranslationAdapter:
    def __init__(
        self,
        api_key: str | None = None,
        model: str | None = None,
        http_client: httpx.AsyncClient | None = None,
        timeout_seconds: float = 90.0,
    ):
        self._api_key = api_key if api_key is not None else os.getenv("OPENAI_API_KEY", "")
        self._model = model or os.getenv("OPENAI_TRANSLATION_MODEL", DEFAULT_MODEL)
        self._http_client = http_client
        self._timeout_seconds = timeout_seconds

    @property
    def is_configured(self) -> bool:
        return bool(self._api_key.strip() and self._model.strip())

    async def translate(self, payload: KhmerTranslationRequest) -> tuple[KhmerTranslationResult, ...]:
        if not self.is_configured:
            raise KhmerTranslationProviderError("Khmer translation provider is not configured.")
        data = {
            "segments": [
                {"id": item.id, "text": item.text, "source_language": item.source_language}
                for item in payload.segments
            ]
        }
        encoded = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        if len(encoded) > MAX_INPUT_CHARS:
            raise KhmerTranslationProviderError("Translation input is too large.")
        body = {
            "model": self._model,
            "instructions": build_translation_instructions(
                payload.neutral_khmer, payload.preserve_explicit_language
            ),
            "input": encoded,
            "max_output_tokens": 6000,
            "store": False,
        }
        owns_client = self._http_client is None
        client = self._http_client or httpx.AsyncClient(timeout=self._timeout_seconds)
        try:
            response = await client.post(
                RESPONSES_URL,
                headers={"Authorization": f"Bearer {self._api_key}", "Content-Type": "application/json"},
                json=body,
            )
            response.raise_for_status()
            response_data = response.json()
        except (httpx.HTTPError, ValueError) as exc:
            raise KhmerTranslationProviderError("Khmer translation request failed.") from exc
        finally:
            if owns_client:
                await client.aclose()

        if response_data.get("status") != "completed":
            raise KhmerTranslationProviderError("Khmer translation response was incomplete.")
        output_parts: list[str] = []
        for item in response_data.get("output", []):
            if isinstance(item, dict) and item.get("type") == "message":
                for content in item.get("content", []):
                    if isinstance(content, dict) and content.get("type") == "output_text":
                        value = content.get("text")
                        if isinstance(value, str) and value.strip():
                            output_parts.append(value.strip())
        try:
            parsed = json.loads("\n".join(output_parts))
            raw = parsed["translations"]
            if not isinstance(raw, list):
                raise ValueError("translations must be an array")
            by_id: dict[str, str] = {}
            for item in raw:
                if not isinstance(item, dict) or set(item) != {"id", "translated_text"}:
                    raise ValueError("invalid translation item")
                item_id = item["id"]
                translated = item["translated_text"]
                if not isinstance(item_id, str) or not isinstance(translated, str) or not translated.strip():
                    raise ValueError("invalid translation value")
                if item_id in by_id:
                    raise ValueError("duplicate translation id")
                by_id[item_id] = translated.strip()
            expected_ids = [segment.id for segment in payload.segments]
            if set(by_id) != set(expected_ids) or len(by_id) != len(expected_ids):
                raise ValueError("translation IDs do not match input")
            return tuple(
                KhmerTranslationResult(
                    id=segment.id,
                    start_ms=segment.start_ms,
                    end_ms=segment.end_ms,
                    translated_text=by_id[segment.id],
                    source_language=segment.source_language,
                    speaker_id=segment.speaker_id,
                )
                for segment in payload.segments
            )
        except (KeyError, TypeError, ValueError) as exc:
            raise KhmerTranslationProviderError("Khmer translation response failed validation.") from exc
