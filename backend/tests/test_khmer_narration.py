import json

import httpx
import pytest

from app.khmer_narration import (
    KhmerNarrationRequest,
    NarrationEvent,
    NarrationProviderError,
    OpenAIKhmerNarrationAdapter,
    build_narration_input,
    build_narration_instructions,
    extract_output_text,
)


def sample_request():
    return KhmerNarrationRequest(
        detail="deep",
        context_km="បន្ទប់បែបប្រពៃណីជប៉ុន",
        events=(
            NarrationEvent(
                id="evt-1",
                start_ms=0,
                end_ms=1200,
                observation="A person opens a wooden door and enters the room.",
                confidence=0.94,
                evidence_note="Visible in three consecutive frames.",
            ),
            NarrationEvent(
                id="evt-2",
                start_ms=1300,
                end_ms=2400,
                observation="The person places a cup on the low table.",
                confidence=0.91,
            ),
        ),
    )


def test_prompt_requires_natural_khmer_and_evidence_grounding():
    prompt = build_narration_instructions("deep")
    assert "natural, conversational neutral Khmer" in prompt
    assert "Never invent" in prompt
    assert "chronological order" in prompt


def test_direct_and_explicit_language_preferences_are_applied_separately():
    direct_prompt = build_narration_instructions(
        "deep", direct_descriptions_enabled=True, allow_explicit_language=False
    )
    explicit_prompt = build_narration_instructions(
        "deep", direct_descriptions_enabled=True, allow_explicit_language=True
    )
    restrained_prompt = build_narration_instructions(
        "deep", direct_descriptions_enabled=False, allow_explicit_language=False
    )
    assert "direct, plain, factual wording" in direct_prompt
    assert "name the visible anatomy accurately using" in direct_prompt
    assert "neutral clinical terms" in direct_prompt
    assert "graphic sexual-act detail" in direct_prompt
    assert "source is unclear" in direct_prompt
    assert "Preserve clearly audible profanity" not in direct_prompt
    assert "Preserve clearly audible profanity" in explicit_prompt
    assert "direct, plain, factual wording" not in restrained_prompt


def test_explicit_language_preferences_default_off_and_are_in_input():
    payload = sample_request()
    assert payload.direct_descriptions_enabled is True
    assert payload.allow_explicit_language is False
    assert payload.describe_adult_scenes is False
    data = json.loads(build_narration_input(payload))
    assert data["direct_descriptions_enabled"] is True
    assert data["allow_explicit_language"] is False
    assert data["describe_adult_scenes"] is False



def test_adult_scene_preference_is_separate_and_never_enables_graphic_narration():
    default_prompt = build_narration_instructions("deep")
    enabled_prompt = build_narration_instructions(
        "deep", direct_descriptions_enabled=True,
        allow_explicit_language=True, describe_adult_scenes=True,
    )
    assert "Do not describe intimate or adult-scene details" in default_prompt
    assert "observable nudity, clothing state" in enabled_prompt
    assert "high-level and non-graphic" in enabled_prompt
    assert "Do not infer desire, pleasure, consent, or arousal" in enabled_prompt
    assert "do not narrate explicit sexual mechanics" in enabled_prompt
    assert "If age is uncertain" in enabled_prompt


def test_input_preserves_khmer_and_timestamps():
    encoded = build_narration_input(sample_request())
    data = json.loads(encoded)
    assert data["context_km"] == "បន្ទប់បែបប្រពៃណីជប៉ុន"
    assert data["events"][1]["start_ms"] == 1300


def test_rejects_duplicate_or_out_of_order_events():
    with pytest.raises(ValueError):
        KhmerNarrationRequest(events=(
            NarrationEvent(id="same", start_ms=0, end_ms=1, observation="A", confidence=1),
            NarrationEvent(id="same", start_ms=1, end_ms=2, observation="B", confidence=1),
        ))
    with pytest.raises(ValueError):
        KhmerNarrationRequest(events=(
            NarrationEvent(id="later", start_ms=10, end_ms=20, observation="A", confidence=1),
            NarrationEvent(id="earlier", start_ms=5, end_ms=15, observation="B", confidence=1),
        ))


def test_extracts_multiple_output_text_items():
    data = {"output": [
        {"type": "reasoning", "summary": []},
        {"type": "message", "content": [
            {"type": "output_text", "text": "ស្ត្រីដើរចូលបន្ទប់។"},
            {"type": "refusal", "refusal": "not text"},
        ]},
        {"type": "message", "content": [
            {"type": "output_text", "text": "នាងដាក់ពែងលើតុ។"}
        ]},
    ]}
    assert extract_output_text(data) == "ស្ត្រីដើរចូលបន្ទប់។\n\nនាងដាក់ពែងលើតុ។"


@pytest.mark.asyncio
async def test_adapter_sends_privacy_flag_and_returns_narration():
    seen = {}

    async def handler(request):
        seen["body"] = json.loads(request.content)
        seen["auth"] = request.headers["Authorization"]
        return httpx.Response(200, json={
            "status": "completed",
            "output": [{"type": "message", "content": [
                {"type": "output_text", "text": "បុរសបើកទ្វារ ហើយដើរចូលបន្ទប់។"}
            ]}],
        })

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAIKhmerNarrationAdapter(
        api_key="server-secret",
        model="test-model",
        http_client=client,
    )
    result = await adapter.compose(sample_request())
    assert result == "បុរសបើកទ្វារ ហើយដើរចូលបន្ទប់។"
    assert seen["body"]["store"] is False
    assert seen["body"]["model"] == "test-model"
    assert seen["auth"] == "Bearer server-secret"
    await client.aclose()


@pytest.mark.asyncio
async def test_adapter_sanitizes_provider_error():
    async def handler(request):
        return httpx.Response(500, json={"error": {"message": "secret details"}})

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAIKhmerNarrationAdapter(
        api_key="server-secret",
        model="test-model",
        http_client=client,
    )
    with pytest.raises(NarrationProviderError, match="request failed"):
        await adapter.compose(sample_request())
    await client.aclose()
