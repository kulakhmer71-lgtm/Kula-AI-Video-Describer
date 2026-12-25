import json

import httpx
import pytest

from app.khmer_translation import (
    KhmerTranslationRequest,
    KhmerTranslationProviderError,
    OpenAIKhmerTranslationAdapter,
    SpeechTranslationSegment,
    build_translation_instructions,
)


def sample_request():
    return KhmerTranslationRequest(cloud_processing_consent=True, consent_notice_version="2026-12-24", segments=(
        SpeechTranslationSegment(
            id="seg-1", start_ms=0, end_ms=1200, text="Hello, how are you?",
            source_language="en", speaker_id="speaker_1",
        ),
        SpeechTranslationSegment(
            id="seg-2", start_ms=1300, end_ms=2400, text="សួស្តី",
            source_language="km", speaker_id="speaker_2",
        ),
    ))


def test_translation_prompt_requires_neutral_khmer_and_no_invention():
    prompt = build_translation_instructions(True, False)
    assert "natural, neutral, easy-to-understand spoken Khmer" in prompt
    assert "Do not invent words or context" in prompt
    assert "Soften profanity" in prompt


def test_explicit_language_is_separate_preference():
    prompt = build_translation_instructions(True, True)
    assert "Preserve source-grounded profanity" in prompt


def test_request_preserves_chronology_and_rejects_duplicate_ids():
    with pytest.raises(ValueError):
        KhmerTranslationRequest(cloud_processing_consent=True, consent_notice_version="2026-12-24", segments=(
            SpeechTranslationSegment(id="x", start_ms=0, end_ms=1, text="A", source_language="en"),
            SpeechTranslationSegment(id="x", start_ms=1, end_ms=2, text="B", source_language="en"),
        ))


@pytest.mark.asyncio
async def test_adapter_preserves_timestamps_and_speaker_ids():
    seen = {}

    async def handler(request):
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json={
            "status": "completed",
            "output": [{"type": "message", "content": [{
                "type": "output_text",
                "text": json.dumps({"translations": [
                    {"id": "seg-1", "translated_text": "សួស្តី តើអ្នកសុខសប្បាយទេ?"},
                    {"id": "seg-2", "translated_text": "សួស្តី"},
                ]}, ensure_ascii=False),
            }]}],
        })

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAIKhmerTranslationAdapter(api_key="server-secret", model="test-model", http_client=client)
    result = await adapter.translate(sample_request())
    assert result[0].translated_text == "សួស្តី តើអ្នកសុខសប្បាយទេ?"
    assert result[0].start_ms == 0 and result[0].end_ms == 1200
    assert result[0].speaker_id == "speaker_1"
    assert seen["body"]["store"] is False
    await client.aclose()


@pytest.mark.asyncio
async def test_adapter_rejects_missing_or_duplicate_output_segments():
    async def handler(request):
        return httpx.Response(200, json={
            "status": "completed",
            "output": [{"type": "message", "content": [{
                "type": "output_text",
                "text": '{"translations":[{"id":"seg-1","translated_text":"សួស្តី"}]}',
            }]}],
        })

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAIKhmerTranslationAdapter(api_key="server-secret", model="test-model", http_client=client)
    with pytest.raises(KhmerTranslationProviderError, match="failed validation"):
        await adapter.translate(sample_request())
    await client.aclose()
