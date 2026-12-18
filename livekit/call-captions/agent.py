"""Sous-titres en direct des appels 1-à-1 Ziko (fr <-> id).

Réglages de transcription (section 1) :
- Mode multilingue (`multi`) pour gérer le mélange français + indonésien dans un même appel,
  ou flux dédié par langue quand le service ne gère pas le mélange.
- Vocabulaire personnalisé (`keyterm`) envoyé au début de l'appel via les métadonnées :
  prénoms des deux partenaires, villes, centres d'intérêt, 50 derniers mots des carnets
  et mots du parcours en cours.
- Résultats intermédiaires (`lk.transcription_final = "false"`) et finaux (`"true"`).
  Seuls les finaux partent à la traduction (Edge Function `call-subtitle-translate`).
- Ponctuation automatique activée pour découper les phrases.
- Rétention zéro, traitement en UE : aucun audio ni texte n'est conservé.
"""

from __future__ import annotations

import asyncio
import json
import logging
import os
import time
import uuid

from livekit import rtc
from livekit.agents import AutoSubscribe, JobContext, WorkerOptions, cli, stt
from livekit.plugins import deepgram

AGENT_NAME = "call-captions"
TOPIC = "lk.transcription"
INTERIM_EVERY = 0.35
MAX_KEYTERMS = 100

log = logging.getLogger(AGENT_NAME)


def parse_job_config(metadata: str | None) -> tuple[str, list[str]]:
    """Extrait la langue (multi par défaut pour fr+id) et le vocabulaire personnalisé."""
    try:
        data = json.loads(metadata or "{}")
    except json.JSONDecodeError:
        data = {}

    lang = data.get("language")
    language = lang if lang in {"fr", "id", "multi"} else "multi"

    raw_terms: list[str] = []
    for key in ("partner_names", "cities", "interests", "notebook_words", "path_words"):
        val = data.get(key)
        if isinstance(val, list):
            for item in val:
                if isinstance(item, str) and item.strip():
                    raw_terms.append(item.strip())

    # Dédupliquer en conservant l'ordre, borné pour respecter la limite fournisseur.
    seen: set[str] = set()
    keyterms: list[str] = []
    for term in raw_terms:
        low = term.lower()
        if low not in seen:
            seen.add(low)
            keyterms.append(term)
        if len(keyterms) >= MAX_KEYTERMS:
            break

    return language, keyterms


async def entrypoint(ctx: JobContext) -> None:
    language, keyterms = parse_job_config(ctx.job.metadata)
    eu_base_url = os.getenv("DEEPGRAM_EU_BASE_URL", "https://api.eu.deepgram.com/v1/listen")

    engine = deepgram.STT(
        model="nova-3",
        language=language,
        interim_results=True,
        punctuate=True,
        smart_format=True,
        keyterms=keyterms or None,
        base_url=eu_base_url,
    )
    await ctx.connect(auto_subscribe=AutoSubscribe.AUDIO_ONLY)
    tasks: dict[str, asyncio.Task[None]] = {}

    def start(
        track: rtc.Track,
        publication: rtc.RemoteTrackPublication,
        participant: rtc.RemoteParticipant,
    ) -> None:
        if track.kind != rtc.TrackKind.KIND_AUDIO or publication.sid in tasks:
            return
        task = asyncio.create_task(
            transcribe(ctx.room, engine, track, publication.sid, participant.identity)
        )
        tasks[publication.sid] = task
        task.add_done_callback(lambda _: tasks.pop(publication.sid, None))

    @ctx.room.on("track_subscribed")
    def _on_subscribed(track, publication, participant) -> None:  # noqa: ANN001
        start(track, publication, participant)

    @ctx.room.on("track_unsubscribed")
    def _on_unsubscribed(track, publication, participant) -> None:  # noqa: ANN001, ARG001
        task = tasks.pop(publication.sid, None)
        if task:
            task.cancel()

    @ctx.room.on("disconnected")
    def _on_disconnected(*_args) -> None:  # noqa: ANN002
        for task in list(tasks.values()):
            task.cancel()
        tasks.clear()

    for participant in ctx.room.remote_participants.values():
        for publication in participant.track_publications.values():
            if publication.track is not None:
                start(publication.track, publication, participant)

    log.info("call-captions (%s, %d keyterms) pour %s", language, len(keyterms), ctx.room.name)


async def transcribe(
    room: rtc.Room,
    engine: stt.STT,
    track: rtc.Track,
    track_sid: str,
    speaker: str,
) -> None:
    audio = rtc.AudioStream(track)
    stream = engine.stream()

    async def pump() -> None:
        try:
            async for event in audio:
                stream.push_frame(event.frame)
        except asyncio.CancelledError:
            raise
        except Exception:
            log.exception("erreur flux audio appel pour %s", speaker)
        finally:
            stream.end_input()

    pusher = asyncio.create_task(pump())
    segment = uuid.uuid4().hex
    last_interim = 0.0
    try:
        async for event in stream:
            final = event.type == stt.SpeechEventType.FINAL_TRANSCRIPT
            if event.type not in (stt.SpeechEventType.INTERIM_TRANSCRIPT, stt.SpeechEventType.FINAL_TRANSCRIPT):
                continue
            text = event.alternatives[0].text.strip() if event.alternatives else ""
            if not text:
                continue
            now = time.monotonic()
            if not final and now - last_interim < INTERIM_EVERY:
                continue
            last_interim = now
            await room.local_participant.send_text(
                text,
                topic=TOPIC,
                attributes={
                    "lk.segment_id": segment,
                    "lk.transcription_final": "true" if final else "false",
                    "lk.transcribed_track_id": track_sid,
                    "kiko.speaker": speaker,
                },
            )
            if final:
                segment = uuid.uuid4().hex
    except asyncio.CancelledError:
        raise
    except Exception:
        log.exception("erreur transcription appel pour %s", speaker)
    finally:
        pusher.cancel()
        await stream.aclose()
        await audio.aclose()


if __name__ == "__main__":
    cli.run_app(WorkerOptions(entrypoint_fnc=entrypoint, agent_name=AGENT_NAME))
