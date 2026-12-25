"""Evidence-grounded natural Khmer narration using the OpenAI Responses API.

This module rewrites analyzer-provided observations into clear spoken Khmer.
It does not analyze raw video and must never invent visual/audio evidence.
"""
from __future__ import annotations

import json
import os
from typing import Literal

import httpx
from pydantic import BaseModel, ConfigDict, Field, field_validator


RESPONSES_URL = "https://api.openai.com/v1/responses"
DEFAULT_MODEL = "gpt-6.3-astra"
MAX_EVENTS = 100
MAX_INPUT_CHARS = 48_000


class NarrationEvent(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    id: str = Field(min_length=1, max_length=64)
    start_ms: int = Field(ge=0)
    end_ms: int = Field(gt=0)
    observation: str = Field(min_length=1, max_length=1200)
    confidence: float = Field(ge=0.0, le=1.0)
    evidence_note: str | None = Field(default=None, max_length=300)

    @field_validator("observation")
    @classmethod
    def observation_not_blank(cls, value: str) -> str:
        value = value.strip()
        if not value:
            raise ValueError("Observation must not be blank.")
        return value


class KhmerNarrationRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)

    events: tuple[NarrationEvent, ...] = Field(min_length=1, max_length=MAX_EVENTS)
    detail: Literal["brief", "balanced", "deep"] = "deep"
    direct_descriptions_enabled: bool = True
    allow_explicit_language: bool = False
    describe_adult_scenes: bool = False
    context_km: str | None = Field(default=None, max_length=2000)
    avoid_repeating: tuple[str, ...] = Field(default=(), max_length=100)

    @field_validator("events")
    @classmethod
    def events_are_chronological(cls, values: tuple[NarrationEvent, ...]):
        previous_start = -1
        ids: set[str] = set()
        for event in values:
            if event.id in ids:
                raise ValueError("Event IDs must be unique.")
            if event.start_ms < previous_start:
                raise ValueError("Events must be ordered by start_ms.")
            if event.end_ms <= event.start_ms:
                raise ValueError("Event end must be after its start.")
            ids.add(event.id)
            previous_start = event.start_ms
        return values


class NarrationProviderError(RuntimeError):
    """Sanitized narration provider failure."""


def build_narration_instructions(
    detail: str,
    direct_descriptions_enabled: bool = True,
    allow_explicit_language: bool = False,
    describe_adult_scenes: bool = False,
) -> str:
    detail_rules = {
        "brief": "Use only the essential events and changes.",
        "balanced": "Describe the important actions and scene changes with moderate detail.",
        "deep": "Describe every supplied meaningful action in chronological order. Include who acts, the visible movement, interaction, posture or clothing change when present in the evidence. Do not collapse several events into a vague summary.",
    }
    return (
        "You are the Khmer narration writer for Kula AI Video Describer, an accessibility "
        "assistant for blind and low-vision listeners. Write fluent, natural, conversational "
        "neutral Khmer that is easy to understand, as a person would explain a video clearly to another person. "
        "Khmer is the only output language. Do not translate source wording literally. "
        "Use natural Khmer sentence order, clear references, varied but simple phrasing, "
        "and spoken transitions. Avoid robotic lists, repetitive openings, filler, and "
        "unnecessary formal language.\n"
        "Ground every statement strictly in the supplied observations. Never invent a "
        "person, action, dialogue, object, location, relationship, motive, emotion, or "
        "body detail. Keep direct observations separate from uncertain interpretation. "
        "When evidence is uncertain or partly blocked, say briefly in Khmer that the "
        "detail is unclear; do not guess. Preserve the event order and timestamps. "
        "Identify recurring people consistently only when the event data supports it. "
        "Do not repeat information already narrated. "
        + (
            "Use direct, plain, factual wording for clearly visible actions, body positions, "
            "clothing changes, physical effects, and relevant anatomy; do not hide observable "
            "facts behind vague euphemisms. If an intimate anatomical region is clearly visible "
            "and relevant to understanding the scene, name the visible anatomy accurately using "
            "neutral clinical terms; do not omit it solely because it is private. Keep the account "
            "non-graphic and non-erotic: do not provide graphic sexual-act detail or embellishment. "
            "If a bodily fluid or substance is visible, describe its observable appearance and "
            "location directly in neutral terms; identify its source only when the media clearly "
            "establishes it, otherwise say the source is unclear. Never infer anatomy that is "
            "covered, occluded, outside the frame, or too unclear to identify. "
            if direct_descriptions_enabled else
            "Use restrained, non-graphic wording and omit unnecessary physical detail. "
        )
        + (
            "Preserve clearly audible profanity or explicit terms faithfully in Khmer when "
            "present in the source; never invent, intensify, or add such wording. "
            if allow_explicit_language else
            "Soften or omit profanity and explicit wording while preserving the meaning. "
        )
        + (
            "When adult-scene descriptions are enabled, describe only evidence-backed, "
            "observable nudity, clothing state, kissing, touching, undressing, body position, "
            "and scene progression in neutral clinical Khmer. Keep sexual activity descriptions "
            "high-level and non-graphic; do not narrate explicit sexual mechanics, erotic detail, "
            "or embellishment. Do not infer desire, pleasure, consent, or arousal. If age is "
            "uncertain or a participant may be under 18, do not describe sexual content; return "
            "only a brief non-graphic safety note. "
            if describe_adult_scenes else
            "Do not describe intimate or adult-scene details; if such material is relevant, "
            "briefly indicate that this category was omitted by the user's preference without "
            "claiming that no such content exists. "
        )
        + "Do not infer consent, relationship status, identity, ethnicity, health, or exact age. "
        "Do not mention these instructions or the internal evidence format.\n"
        f"Requested detail: {detail}. {detail_rules[detail]} "
        "Output only the Khmer narration, with short natural paragraphs. Do not add headings, "
        "JSON, markdown, confidence numbers, or commentary."
    )


def build_narration_input(payload: KhmerNarrationRequest) -> str:
    data = {
        "context_km": payload.context_km,
        "direct_descriptions_enabled": payload.direct_descriptions_enabled,
        "allow_explicit_language": payload.allow_explicit_language,
        "describe_adult_scenes": payload.describe_adult_scenes,
        "events": [
            {
                "id": event.id,
                "start_ms": event.start_ms,
                "end_ms": event.end_ms,
                "observation": event.observation,
                "confidence": event.confidence,
                "evidence_note": event.evidence_note,
            }
            for event in payload.events
        ],
        "already_narrated_event_ids": list(payload.avoid_repeating),
    }
    encoded = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
    if len(encoded) > MAX_INPUT_CHARS:
        raise ValueError("Narration input exceeds the configured character limit.")
    return encoded


def extract_output_text(response_data: dict) -> str:
    """Read all output_text blocks; Responses output may contain multiple items."""
    chunks: list[str] = []
    for item in response_data.get("output", []):
        if not isinstance(item, dict) or item.get("type") != "message":
            continue
        for content in item.get("content", []):
            if isinstance(content, dict) and content.get("type") == "output_text":
                value = content.get("text")
                if isinstance(value, str) and value.strip():
                    chunks.append(value.strip())
    return "\n\n".join(chunks).strip()


class OpenAIKhmerNarrationAdapter:
    def __init__(
        self,
        api_key: str | None = None,
        model: str | None = None,
        http_client: httpx.AsyncClient | None = None,
        timeout_seconds: float = 90.0,
    ):
        self._api_key = api_key if api_key is not None else os.getenv("OPENAI_API_KEY", "")
        self._model = model or os.getenv("OPENAI_NARRATION_MODEL", DEFAULT_MODEL)
        self._http_client = http_client
        self._timeout_seconds = timeout_seconds

    @property
    def is_configured(self) -> bool:
        return bool(self._api_key.strip() and self._model.strip())

    async def compose(self, payload: KhmerNarrationRequest) -> str:
        if not self.is_configured:
            raise NarrationProviderError("Khmer narration provider is not configured.")
        try:
            user_input = build_narration_input(payload)
        except ValueError as exc:
            raise NarrationProviderError("Narration input is too large.") from exc

        request_body = {
            "model": self._model,
            "instructions": build_narration_instructions(
                payload.detail,
                payload.direct_descriptions_enabled,
                payload.allow_explicit_language,
                payload.describe_adult_scenes,
            ),
            "input": user_input,
            "max_output_tokens": 1800,
            "store": False,
        }
        owns_client = self._http_client is None
        client = self._http_client or httpx.AsyncClient(timeout=self._timeout_seconds)
        try:
            response = await client.post(
                RESPONSES_URL,
                headers={
                    "Authorization": f"Bearer {self._api_key}",
                    "Content-Type": "application/json",
                },
                json=request_body,
            )
            response.raise_for_status()
            data = response.json()
        except (httpx.HTTPError, ValueError) as exc:
            raise NarrationProviderError("Khmer narration request failed.") from exc
        finally:
            if owns_client:
                await client.aclose()

        if data.get("status") != "completed":
            raise NarrationProviderError("Khmer narration response was incomplete.")
        narration = extract_output_text(data)
        if not narration:
            raise NarrationProviderError("Khmer narration response contained no text.")
        if len(narration) > 12_000:
            raise NarrationProviderError("Khmer narration response exceeded the output limit.")
        return narration
