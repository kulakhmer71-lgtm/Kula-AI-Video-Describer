import pytest

from app.providers import (
    NoProviderAvailable,
    PlannedProviderAdapter,
    ProviderName,
    ProviderRouter,
)


class FakeAdapter:
    def __init__(self, name, tasks):
        self.name = name
        self.tasks = set(tasks)

    def supports(self, task):
        return task in self.tasks

    async def execute(self, task, payload):
        return {"task": task, "provider": self.name.value}


def test_planned_adapters_never_claim_real_capabilities():
    router = ProviderRouter()
    assert all(not status.implemented for status in router.statuses())
    with pytest.raises(NoProviderAvailable):
        router.select("speech_transcription")


def test_router_selects_preferred_supported_provider():
    gemini = FakeAdapter(ProviderName.GEMINI, ["video_analysis"])
    openai = FakeAdapter(ProviderName.OPENAI, ["video_analysis", "speech_transcription"])
    router = ProviderRouter([gemini, openai])
    assert router.select("video_analysis", ProviderName.OPENAI) is openai
    assert router.select("video_analysis") is gemini


def test_router_falls_back_when_preferred_provider_cannot_do_task():
    gemini = FakeAdapter(ProviderName.GEMINI, ["video_analysis"])
    openai = FakeAdapter(ProviderName.OPENAI, ["speech_transcription"])
    router = ProviderRouter([gemini, openai])
    assert router.select("speech_transcription", ProviderName.GEMINI) is openai


def test_unknown_task_is_not_routed():
    router = ProviderRouter([FakeAdapter(ProviderName.OPENAI, ["speech_transcription"])])
    with pytest.raises(NoProviderAvailable):
        router.select("unknown_task")


@pytest.mark.asyncio
async def test_placeholder_adapter_never_sends_requests():
    adapter = PlannedProviderAdapter(ProviderName.CLAUDE)
    with pytest.raises(NoProviderAvailable):
        await adapter.execute("khmer_translation", {"text": "hello"})
