"""Quel moteur transcrit un salon : Deepgram, TinyASR, ou l'un avec l'autre en secours.

Variables d'environnement :
  DEEPGRAM_API_KEY   sans elle, Deepgram n'est pas utilisé
  TINYASR_DIR        dossier de libtinyasr.so, silero_vad.onnx et des modèles .tzf (voir Dockerfile) ;
                     absent, TinyASR n'est pas utilisé
  CAPTIONS_ENGINE    « deepgram » (par défaut) ou « tinyasr » : celui qu'on essaie en premier
"""

from __future__ import annotations

import logging
import os
from pathlib import Path

from livekit.agents import stt
from livekit.plugins import deepgram

import tinyasr_stt

# Les langues des salons que Deepgram (nova-2) sait transcrire ; les autres passent en « multi ».
LANGUAGES = {"fr", "id", "en", "es", "de", "it", "pt", "nl", "ja", "ko", "zh", "hi", "ru", "tr"}

log = logging.getLogger("salon-captions")


def _deepgram(language: str) -> stt.STT | None:
    if not os.getenv("DEEPGRAM_API_KEY"):
        return None
    return deepgram.STT(
        model="nova-2-general" if language != "multi" else "nova-3",
        language=language,
        interim_results=True,
        punctuate=True,
        smart_format=True,
        base_url=os.getenv("DEEPGRAM_EU_BASE_URL", "https://api.eu.deepgram.com/v1/listen"),
    )


def _tinyasr(language: str) -> stt.STT | None:
    directory = os.getenv("TINYASR_DIR")
    return tinyasr_stt.load(Path(directory), language) if directory else None


def engine_for(language: str) -> stt.STT:
    """Le moteur du salon. Avec les deux, une panne du premier passe au second sans couper les sous-titres."""
    engines = [_deepgram(language), _tinyasr(language)]
    if os.getenv("CAPTIONS_ENGINE", "deepgram") == "tinyasr":
        engines.reverse()
    found = [engine for engine in engines if engine is not None]
    if not found:
        raise RuntimeError(f"aucun moteur de sous-titres pour « {language} » : ni DEEPGRAM_API_KEY, ni TINYASR_DIR")
    log.info("moteurs pour %s : %s", language, ", ".join(engine.label for engine in found))
    return found[0] if len(found) == 1 else stt.FallbackAdapter(found)
