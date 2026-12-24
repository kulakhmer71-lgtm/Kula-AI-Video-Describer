"""Provider adapter contracts and deterministic routing.

These adapters intentionally make no network calls. Real API clients are a later,
separately tested milestone.
"""
from __future__ import annotations

from dataclasses import dataclass
from enum import Enum
from typing import Protocol


class ProviderName(str, Enum):
    GEMINI = "gemini"
    OPENAI = "openai"
    CLAUDE = "claude"
    OFFLINE = "offline"


class NoProviderAvailable(RuntimeError):
    """Raised when no implemented adapter can perform the requested task."""


class ProviderAdapter(Protocol):
    name: ProviderName

    def supports(self, task: str) -> bool:
        """Return true only for a task actually implemented by this adapter."""

    async def execute(self, task: str, payload: dict) -> dict:
        """Execute a validated task and return provider-neutral output."""


@dataclass(frozen=True)
class AdapterStatus:
    name: ProviderName
    implemented: bool
    supported_tasks: tuple[str, ...]


class PlannedProviderAdapter:
    """Explicit placeholder; never claims support or contacts a provider."""

    def __init__(self, name: ProviderName):
        self.name = name

    def supports(self, task: str) -> bool:
        return False

    async def execute(self, task: str, payload: dict) -> dict:
        raise NoProviderAvailable(f"{self.name.value} adapter is not implemented")


class ProviderRouter:
    """Chooses one primary adapter by explicit preference then stable fallback order."""

    def __init__(self, adapters: list[ProviderAdapter] | None = None):
        self.adapters = adapters or [
            PlannedProviderAdapter(ProviderName.GEMINI),
            PlannedProviderAdapter(ProviderName.OPENAI),
            PlannedProviderAdapter(ProviderName.CLAUDE),
            PlannedProviderAdapter(ProviderName.OFFLINE),
        ]

    def statuses(self) -> list[AdapterStatus]:
        statuses = []
        known_tasks = (
            "video_analysis",
            "speech_transcription",
            "khmer_translation",
            "ocr",
            "khmer_dubbing",
        )
        for adapter in self.adapters:
            supported = tuple(task for task in known_tasks if adapter.supports(task))
            statuses.append(AdapterStatus(
                name=adapter.name,
                implemented=bool(supported),
                supported_tasks=supported,
            ))
        return statuses

    def select(self, task: str, preferred: ProviderName | None = None) -> ProviderAdapter:
        ordered = list(self.adapters)
        if preferred is not None:
            ordered.sort(key=lambda adapter: adapter.name != preferred)
        for adapter in ordered:
            if adapter.supports(task):
                return adapter
        raise NoProviderAvailable(f"No implemented provider supports task: {task}")
