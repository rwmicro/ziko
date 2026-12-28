"""Tests de l'agent : `python -m pytest`.

Le dernier test utilise le vrai moteur : il est sauté sans TINYASR_DIR (dossier du Dockerfile) et
TINYASR_TEST_WAV (un fichier .wav 16 bits mono en français).
"""

from __future__ import annotations

import asyncio
import os
import wave
from pathlib import Path

import pytest
from livekit import rtc
from livekit.agents import APIConnectionError, stt

import agent
import engines
import tinyasr_stt
from tinyasr_engine import Models, TinyAsrError, text_of


def word(text: str, start: float = 0.0, end: float = 0.4, **more) -> dict:
    return {"text": text, "start": start, "end": end, **more}


class FakeSession:
    """Rejoue des réponses de TinyASR, une par appel."""

    def __init__(self, pushes: list, finish: list) -> None:
        self.pushes, self.finished, self.received, self.closed = list(pushes), finish, b"", False

    def push(self, pcm: bytes) -> list:
        self.received += pcm
        reply = self.pushes.pop(0) if self.pushes else []
        if isinstance(reply, Exception):
            raise reply
        return reply

    def finish(self) -> list:
        return self.finished

    def close(self) -> None:
        self.closed = True


class FakeModels:
    languages = frozenset({"fr"})

    def __init__(self, session) -> None:  # noqa: ANN001
        self._session = session

    def session(self, _language: str):  # noqa: ANN201
        if isinstance(self._session, Exception):
            raise self._session
        return self._session


async def run(engine: stt.STT, pcm: bytes, rate: int = 16_000, pace: float | None = 0) -> list[tuple[str, str]]:
    """Envoie [pcm] au moteur. Sans [pace], tout arrive d'un coup, sans lui laisser le temps de suivre."""
    stream = engine.stream()
    step = rate // 50 * 2
    for i in range(0, len(pcm), step):
        data = pcm[i : i + step]
        stream.push_frame(rtc.AudioFrame(data, rate, 1, len(data) // 2))
        if pace is not None:
            await asyncio.sleep(pace)
    stream.end_input()
    heard = [(e.type.value, e.alternatives[0].text) async for e in stream if e.alternatives]
    await stream.aclose()
    return heard


def test_language_comes_from_the_room() -> None:
    assert agent.language_of('{"language": "id"}') == "id"
    assert agent.language_of('{"language": "xx"}') == "multi"
    assert agent.language_of("pas du json") == "multi"
    assert agent.language_of(None) == "multi"


def test_words_are_joined() -> None:
    assert text_of([word("Bonjour"), word("à"), word("tous"), word("!", join=True)]) == "Bonjour à tous!"
    assert text_of([]) == ""


def test_model_is_found_by_language(tmp_path: Path) -> None:
    assert tinyasr_stt.model_for(tmp_path, "fr") is None
    for name in ("libtinyasr.so", "silero_vad.onnx", "fr-de.tzf", "id-ms.tzf"):
        (tmp_path / name).touch()
    assert tinyasr_stt.model_for(tmp_path, "id").name == "id-ms.tzf"
    assert tinyasr_stt.model_for(tmp_path, "ja") is None
    # Installé mais illisible : on s'en passe, sans faire tomber l'agent.
    assert tinyasr_stt.load(tmp_path, "fr") is None


def test_sentences_and_interims() -> None:
    session = FakeSession(
        pushes=[
            [{"type": "partial", "open": [], "tail": []}],
            [{"type": "partial", "open": [word("Bonjour")], "tail": [word("à")]}],
            [{"type": "commit", "words": [word("Bonjour"), word("à"), word("tous.")]}, {"type": "eou", "at": 1, "p": 0.9}],
        ],
        finish=[{"type": "commit", "words": [word("Merci.", 9.96, 10.0)]}],
    )
    heard = asyncio.run(run(tinyasr_stt.TinyAsrSTT(FakeModels(session), "fr"), b"\1\0" * 4_800))
    # Le « Merci » dit en 40 ms est une invention du modèle sur le silence final.
    assert heard == [("interim_transcript", "Bonjour à"), ("final_transcript", "Bonjour à tous.")]
    assert session.received == b"\1\0" * 4_800
    assert session.closed


def test_audio_is_brought_to_16_khz() -> None:
    session = FakeSession([], [])
    asyncio.run(run(tinyasr_stt.TinyAsrSTT(FakeModels(session), "fr"), bytes(96_000), rate=48_000))
    assert abs(len(session.received) - 32_000) < 1_600


def test_falls_back_when_the_first_engine_fails() -> None:
    broken = tinyasr_stt.TinyAsrSTT(FakeModels(TinyAsrError("cassé")), "fr")
    spare = FakeSession([], [{"type": "commit", "words": [word("Ça marche.")]}])
    adapter = stt.FallbackAdapter([broken, tinyasr_stt.TinyAsrSTT(FakeModels(spare), "fr")])
    assert asyncio.run(run(adapter, bytes(6_400))) == [("final_transcript", "Ça marche.")]


def test_a_machine_too_slow_gives_up() -> None:
    engine = tinyasr_stt.TinyAsrSTT(FakeModels(FakeSession([], [])), "fr")
    with pytest.raises((APIConnectionError, RuntimeError)):
        asyncio.run(run(engine, bytes(16_000 * 2 * 30), pace=None))


def test_a_failure_alone_is_reported() -> None:
    with pytest.raises(APIConnectionError):
        asyncio.run(run(tinyasr_stt.TinyAsrSTT(FakeModels(TinyAsrError("cassé")), "fr"), b""))


@pytest.mark.parametrize(
    ("first", "key", "local", "expected"),
    [
        ("", "k", True, ["deepgram", "tinyasr"]),
        ("tinyasr", "k", True, ["tinyasr", "deepgram"]),
        ("", "k", False, ["deepgram"]),
        ("", "", True, ["tinyasr"]),
    ],
)
def test_engine_order(monkeypatch, first, key, local, expected) -> None:  # noqa: ANN001
    tiny = tinyasr_stt.TinyAsrSTT(FakeModels(FakeSession([], [])), "fr")
    monkeypatch.setenv("DEEPGRAM_API_KEY", key)
    monkeypatch.setenv("CAPTIONS_ENGINE", first)
    monkeypatch.setattr(engines, "_tinyasr", lambda _language: tiny if local else None)

    async def names() -> list[str]:
        engine = await asyncio.to_thread(engines.engine_for, "fr")
        parts = engine._stt_instances if isinstance(engine, stt.FallbackAdapter) else [engine]
        return ["tinyasr" if p is tiny else "deepgram" for p in parts]

    assert asyncio.run(names()) == expected


def test_no_engine_is_an_error(monkeypatch) -> None:  # noqa: ANN001
    monkeypatch.delenv("DEEPGRAM_API_KEY", raising=False)
    monkeypatch.delenv("TINYASR_DIR", raising=False)
    with pytest.raises(RuntimeError, match="aucun moteur"):
        engines.engine_for("fr")


@pytest.mark.skipif(
    not (os.getenv("TINYASR_DIR") and os.getenv("TINYASR_TEST_WAV")),
    reason="TINYASR_DIR et TINYASR_TEST_WAV absents",
)
def test_real_engine() -> None:
    directory = Path(os.environ["TINYASR_DIR"])
    with pytest.raises(TinyAsrError):
        Models(directory / "libtinyasr.so", directory / "silero_vad.onnx", directory / "silero_vad.onnx")
    engine = tinyasr_stt.load(directory, "fr")
    assert engine is not None
    with pytest.raises(TinyAsrError):
        engine._models.session("ja")
    with wave.open(os.environ["TINYASR_TEST_WAV"]) as wav:
        pcm, rate = wav.readframes(wav.getnframes()), wav.getframerate()
    # Cinq fois plus vite que la parole : tout envoyer d'un coup passerait pour un retard.
    heard = asyncio.run(run(engine, pcm + bytes(rate * 2 * 2), rate, pace=0.004))
    sentences = [text for kind, text in heard if kind == "final_transcript"]
    print(sentences)
    assert sentences
