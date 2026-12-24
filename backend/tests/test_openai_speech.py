import io
import json
import wave

import httpx
import pytest

from app.openai_speech import OpenAISpeechAdapter, SpeechProviderError


def make_wav(duration_ms=1000, sample_rate=16000, channels=1, sample_width=2):
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(channels)
        wav.setsampwidth(sample_width)
        wav.setframerate(sample_rate)
        frame_count = sample_rate * duration_ms // 1000
        wav.writeframes(b"\x00" * frame_count * channels * sample_width)
    return buffer.getvalue()


@pytest.mark.asyncio
async def test_openai_adapter_posts_wav_and_maps_chunk_timeline():
    requests = []

    async def handler(request):
        requests.append(request)
        return httpx.Response(
            200,
            json={"text": "Hello from the clip.", "languages": [{"code": "en"}]},
        )

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAISpeechAdapter(api_key="test-secret", http_client=client)
    result = await adapter.transcribe_wav(
        make_wav(duration_ms=1500),
        chunk_start_ms=2500,
        full_audio_duration_ms=5000,
        language_hints=["en", "km"],
    )
    await client.aclose()

    assert len(requests) == 1
    request = requests[0]
    assert request.url.path == "/v1/audio/transcriptions"
    assert request.headers["authorization"] == "Bearer test-secret"
    body = request.content.decode("latin1")
    assert "gpt-transcribe" in body
    assert "languages[]" in body
    assert result.audio_duration_ms == 5000
    assert result.segments[0].start_ms == 2500
    assert result.segments[0].end_ms == 4000
    assert result.segments[0].language == "en"
    assert result.segments[0].speaker_id is None


@pytest.mark.asyncio
async def test_multiple_detected_languages_are_not_falsely_assigned_to_one_segment():
    async def handler(request):
        return httpx.Response(
            200,
            json={"text": "Mixed language phrase", "languages": [{"code": "en"}, {"code": "km"}]},
        )

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAISpeechAdapter(api_key="test-secret", http_client=client)
    result = await adapter.transcribe_wav(make_wav())
    await client.aclose()

    assert result.detected_languages == ("en", "km")
    assert result.segments[0].language == "und"


@pytest.mark.asyncio
async def test_empty_transcript_returns_no_fabricated_segment():
    async def handler(request):
        return httpx.Response(200, json={"text": "", "languages": []})

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAISpeechAdapter(api_key="test-secret", http_client=client)
    result = await adapter.transcribe_wav(make_wav())
    await client.aclose()

    assert result.segments == ()
    assert result.detected_languages == ()


@pytest.mark.asyncio
async def test_missing_api_key_fails_before_network_call():
    adapter = OpenAISpeechAdapter(api_key="")
    with pytest.raises(SpeechProviderError):
        await adapter.transcribe_wav(make_wav())


@pytest.mark.asyncio
async def test_invalid_wav_is_rejected_before_network_call():
    adapter = OpenAISpeechAdapter(api_key="test-secret")
    with pytest.raises(ValueError):
        await adapter.transcribe_wav(b"not a wav file")


@pytest.mark.asyncio
async def test_provider_failure_is_sanitized():
    async def handler(request):
        return httpx.Response(429, json={"error": {"message": "private provider detail"}})

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAISpeechAdapter(api_key="test-secret", http_client=client)
    with pytest.raises(SpeechProviderError) as error:
        await adapter.transcribe_wav(make_wav())
    await client.aclose()

    assert "private provider detail" not in str(error.value)



@pytest.mark.asyncio
async def test_openai_adapter_implements_provider_router_contract():
    from app.providers import ProviderName

    async def handler(request):
        return httpx.Response(200, json={"text": "Hello", "languages": [{"code": "en"}]})

    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    adapter = OpenAISpeechAdapter(api_key="test-secret", http_client=client)
    assert adapter.name == ProviderName.OPENAI
    assert adapter.supports("speech_transcription") is True
    assert adapter.supports("khmer_translation") is False
    result = await adapter.execute("speech_transcription", {"audio_wav": make_wav()})
    await client.aclose()
    assert result["segments"][0]["text"] == "Hello"


def test_openai_adapter_does_not_advertise_without_api_key():
    adapter = OpenAISpeechAdapter(api_key="")
    assert adapter.supports("speech_transcription") is False
