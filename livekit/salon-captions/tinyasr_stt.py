"""TinyASR vu par LiveKit Agents : un `stt.STT` en flux, utilisable seul ou avec `stt.FallbackAdapter`."""

from __future__ import annotations

import asyncio
import logging
from pathlib import Path
from typing import Any

from livekit import rtc
from livekit.agents import DEFAULT_API_CONNECT_OPTIONS, NOT_GIVEN, APIConnectionError, APIConnectOptions, stt

from tinyasr_engine import SAMPLE_RATE, Models, TinyAsrError, text_of

log = logging.getLogger("salon-captions.tinyasr")

LIBRARY = "libtinyasr.so"
VAD = "silero_vad.onnx"
# Le modèle avance par pas de quelques dixièmes de seconde : inutile de l'appeler à chaque trame.
CHUNK_BYTES = SAMPLE_RATE // 10 * 2
# Au-delà, la machine ne suit plus : mieux vaut passer à l'autre moteur que d'avoir du retard.
MAX_BACKLOG_SECONDS = 10.0
# Le modèle invente parfois un mot de politesse sur le silence de la fin, prononcé en 40 ms.
MIN_WORD_SECONDS = 0.06


def model_for(directory: Path, language: str) -> Path | None:
    """Le fichier du dépôt qui parle cette langue : son nom liste ses langues (« fr-de.tzf », « id-ms.tzf »)."""
    if not (directory / LIBRARY).is_file() or not (directory / VAD).is_file():
        return None
    return next((p for p in sorted(directory.glob("*.tzf")) if language in p.stem.split("-")), None)


def load(directory: Path, language: str) -> TinyAsrSTT | None:
    """TinyASR pour cette langue, ou None s'il n'est pas installé ou refuse de démarrer."""
    model = model_for(directory, language)
    if model is None:
        return None
    try:
        models = Models(directory / LIBRARY, model, directory / VAD)
    except TinyAsrError:
        log.exception("TinyASR ne démarre pas")
        return None
    return TinyAsrSTT(models, language) if language in models.languages else None


def spoken(words: list[dict[str, Any]]) -> bool:
    """Faux pour des mots trop brefs pour avoir été dits."""
    return bool(words) and (words[-1]["end"] - words[0]["start"]) / len(words) >= MIN_WORD_SECONDS


class TinyAsrSTT(stt.STT):
    def __init__(self, models: Models, language: str) -> None:
        super().__init__(capabilities=stt.STTCapabilities(streaming=True, interim_results=True))
        self._models = models
        self._language = language

    @property
    def model(self) -> str:
        return "tinyasr"

    @property
    def provider(self) -> str:
        return "local"

    async def _recognize_impl(self, buffer, *, language=NOT_GIVEN, conn_options) -> stt.SpeechEvent:  # noqa: ANN001
        raise NotImplementedError("TinyASR ne sert ici qu'en flux")

    def stream(
        self,
        *,
        language=NOT_GIVEN,  # noqa: ANN001, ARG002
        conn_options: APIConnectOptions = DEFAULT_API_CONNECT_OPTIONS,
    ) -> TinyAsrStream:
        # LiveKit ramène le son à 16 kHz mono avant de nous le donner.
        return TinyAsrStream(stt=self, conn_options=conn_options, sample_rate=SAMPLE_RATE)


class TinyAsrStream(stt.RecognizeStream):
    _stt: TinyAsrSTT

    async def _run(self) -> None:
        loop = asyncio.get_running_loop()
        try:
            session = self._stt._models.session(self._stt._language)
        except TinyAsrError as e:
            raise APIConnectionError(str(e), retryable=False) from e
        pending = bytearray()
        try:
            async for item in self._input_ch:
                if not isinstance(item, rtc.AudioFrame):
                    continue
                if self._input_ch.qsize() * item.duration > MAX_BACKLOG_SECONDS:
                    raise APIConnectionError("TinyASR ne suit pas le temps réel", retryable=False)
                pending += item.data.tobytes()
                if len(pending) >= CHUNK_BYTES:
                    chunk, pending = bytes(pending), bytearray()
                    # Le calcul rend la main à Python (ctypes relâche le GIL) : la salle continue.
                    self._emit(await asyncio.to_thread(session.push, chunk))
            if pending:
                self._emit(await asyncio.to_thread(session.push, bytes(pending)))
            self._emit(await asyncio.to_thread(session.finish), last=True)
        finally:
            # Sans attendre : `close` patiente si un calcul est encore en cours.
            loop.run_in_executor(None, session.close)

    def _emit(self, events: list[dict[str, Any]], *, last: bool = False) -> None:
        for event in events:
            kind = event.get("type")
            if kind == "commit" and (not last or spoken(event["words"])):
                # Un « commit » est une phrase finie, relue avec tout son contexte.
                self._send(stt.SpeechEventType.FINAL_TRANSCRIPT, text_of(event["words"]))
            elif kind == "partial":
                self._send(stt.SpeechEventType.INTERIM_TRANSCRIPT, text_of(event["open"] + event["tail"]))

    def _send(self, kind: stt.SpeechEventType, text: str) -> None:
        if text:
            data = stt.SpeechData(language=self._stt._language, text=text)
            self._event_ch.send_nowait(stt.SpeechEvent(type=kind, alternatives=[data]))
