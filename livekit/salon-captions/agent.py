"""Sous-titres en direct des salons Ziko.

Un agent LiveKit (https://docs.livekit.io/agents/) envoyé dans chaque salle « salon-<id> » dont les
sous-titres sont activés : le jeton de la première personne qui entre le demande (fonction Edge
salon-token, roomConfig.agents). Il écoute le micro de chaque personne sur scène, le transcrit
(Deepgram) et envoie le texte à toute la salle sur le sujet standard « lk.transcription ».

Rien n'est enregistré : le son ne fait que passer par la transcription, le texte n'est gardé nulle part.

Attributs de chaque envoi (lus par l'app, voir LiveKitSalonMedia.kt) :
  lk.segment_id            une phrase ; les envois intermédiaires d'une même phrase la remplacent
  lk.transcription_final   "true" quand la phrase est finie
  lk.transcribed_track_id  la piste transcrite
  kiko.speaker             l'identifiant du compte qui parle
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

AGENT_NAME = "salon-captions"
TOPIC = "lk.transcription"
# Au plus un envoi intermédiaire toutes les 400 ms par personne : assez vif, sans inonder la salle.
INTERIM_EVERY = 0.4
# Les langues des salons que Deepgram (nova-2) sait transcrire ; les autres passent en « multi ».
LANGUAGES = {"fr", "id", "en", "es", "de", "it", "pt", "nl", "ja", "ko", "zh", "hi", "ru", "tr"}

log = logging.getLogger(AGENT_NAME)


def language_of(metadata: str | None) -> str:
    try:
        code = json.loads(metadata or "{}").get("language", "")
    except json.JSONDecodeError:
        code = ""
    return code if code in LANGUAGES else "multi"


async def entrypoint(ctx: JobContext) -> None:
    language = language_of(ctx.job.metadata)
    eu_base_url = os.getenv("DEEPGRAM_EU_BASE_URL", "https://api.eu.deepgram.com/v1/listen")
    engine = deepgram.STT(
        model="nova-2-general" if language != "multi" else "nova-3",
        language=language,
        interim_results=True,
        punctuate=True,
        smart_format=True,
        base_url=eu_base_url,
    )
    await ctx.connect(auto_subscribe=AutoSubscribe.AUDIO_ONLY)
    tasks: dict[str, asyncio.Task[None]] = {}

    def start(track: rtc.Track, publication: rtc.RemoteTrackPublication, participant: rtc.RemoteParticipant) -> None:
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

    # Les personnes déjà sur scène quand l'agent arrive.
    for participant in ctx.room.remote_participants.values():
        for publication in participant.track_publications.values():
            if publication.track is not None:
                start(publication.track, publication, participant)

    log.info("sous-titres en %s pour %s", language, ctx.room.name)


async def transcribe(room: rtc.Room, engine: stt.STT, track: rtc.Track, track_sid: str, speaker: str) -> None:
    audio = rtc.AudioStream(track)
    stream = engine.stream()

    async def pump() -> None:
        try:
            async for event in audio:
                stream.push_frame(event.frame)
        except asyncio.CancelledError:
            raise
        except Exception:
            log.exception("erreur flux audio pour %s", speaker)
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
        log.exception("erreur transcription salon pour %s", speaker)
    finally:
        pusher.cancel()
        await stream.aclose()
        await audio.aclose()


if __name__ == "__main__":
    cli.run_app(WorkerOptions(entrypoint_fnc=entrypoint, agent_name=AGENT_NAME))
