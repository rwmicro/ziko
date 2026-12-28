"""TinyASR par ctypes : la reconnaissance vocale sur la machine de l'agent, sans service extérieur.

https://github.com/dkaraush/tinyasr (GPL v3 ou plus, code et modèles). Ce fichier ne dépend que de la
bibliothèque standard ; il suit include/tinyasr.h, version 10 de l'API.

Règles de la bibliothèque, respectées ici :
- son mono, 16 kHz, flottants entre -1 et 1 ;
- une seule langue par session ;
- une session ne supporte pas deux appels en même temps ; les modèles, eux, servent à plusieurs sessions ;
- le texte rendu n'est valable que jusqu'à l'appel suivant : on le copie aussitôt.
"""

from __future__ import annotations

import ctypes
import json
import threading
from array import array
from pathlib import Path
from typing import Any

API_VERSION = 10
SAMPLE_RATE = 16_000
_ERR_LEN = 512


class TinyAsrError(RuntimeError):
    pass


def _bind(path: str) -> ctypes.CDLL:
    try:
        lib = ctypes.CDLL(path)
    except OSError as e:
        raise TinyAsrError(f"bibliothèque TinyASR illisible : {e}") from e
    lib.tinyasr_version.restype = ctypes.c_uint32
    version = lib.tinyasr_version()
    if version != API_VERSION:
        raise TinyAsrError(f"TinyASR version {version}, {API_VERSION} attendue")
    text, handle, size = ctypes.c_char_p, ctypes.c_void_p, ctypes.c_size_t
    signatures = {
        "tinyasr_load_file": (handle, [text, text, text, size]),
        "tinyasr_free": (None, [handle]),
        "tinyasr_lang_count": (ctypes.c_uint32, [handle]),
        "tinyasr_lang": (text, [handle, ctypes.c_uint32]),
        "tinyasr_session_new": (handle, [handle, text, handle, ctypes.c_uint32, ctypes.c_int, text, size]),
        "tinyasr_session_push": (text, [handle, ctypes.POINTER(ctypes.c_float), size]),
        "tinyasr_session_finish": (text, [handle]),
        "tinyasr_session_free": (None, [handle]),
    }
    for name, (result, args) in signatures.items():
        function = getattr(lib, name)
        function.restype, function.argtypes = result, args
    return lib


class Models:
    """Un modèle (une ou plusieurs langues) et le détecteur de parole. Gardé pour toute la vie du processus."""

    def __init__(self, library: str | Path, model: str | Path, vad: str | Path) -> None:
        self._lib = _bind(str(library))
        err = ctypes.create_string_buffer(_ERR_LEN)
        self._handle = self._lib.tinyasr_load_file(str(model).encode(), str(vad).encode(), err, _ERR_LEN)
        if not self._handle:
            raise TinyAsrError(f"modèle TinyASR refusé ({Path(model).name}) : {err.value.decode(errors='replace')}")
        count = self._lib.tinyasr_lang_count(self._handle)
        self.languages = frozenset(self._lib.tinyasr_lang(self._handle, i).decode() for i in range(count))

    def session(self, language: str) -> Session:
        return Session(self, language)


class Session:
    """Une personne qui parle. `push` et `finish` calculent : à appeler hors de la boucle asyncio."""

    def __init__(self, models: Models, language: str) -> None:
        # Garder les modèles en vie tant que la session existe.
        self._models = models
        self._lib = models._lib
        self._lock = threading.Lock()
        err = ctypes.create_string_buffer(_ERR_LEN)
        self._handle = self._lib.tinyasr_session_new(
            models._handle, language.encode(), None, 0, 0, err, _ERR_LEN
        )
        if not self._handle:
            raise TinyAsrError(f"session TinyASR refusée : {err.value.decode(errors='replace')}")

    def push(self, pcm16: bytes) -> list[dict[str, Any]]:
        """Du son en PCM 16 bits petit-boutiste, 16 kHz mono ; rend ce qui vient d'être compris."""
        samples = array("h", pcm16)
        audio = (ctypes.c_float * len(samples))(*(s / 32768 for s in samples))
        with self._lock:
            return self._read(self._lib.tinyasr_session_push(self._open(), audio, len(samples)))

    def finish(self) -> list[dict[str, Any]]:
        with self._lock:
            return self._read(self._lib.tinyasr_session_finish(self._open()))

    def close(self) -> None:
        # Le verrou attend la fin d'un calcul en cours dans un autre fil.
        with self._lock:
            handle, self._handle = self._handle, None
            if handle:
                self._lib.tinyasr_session_free(handle)

    def _open(self) -> int:
        if not self._handle:
            raise TinyAsrError("session TinyASR fermée")
        return self._handle

    @staticmethod
    def _read(raw: bytes | None) -> list[dict[str, Any]]:
        return json.loads(raw.decode("utf-8", errors="replace")) if raw else []


def text_of(words: list[dict[str, Any]]) -> str:
    """Les mots recollés ; « join » : écrit sans espace avant (ponctuation, langues sans espaces)."""
    out = ""
    for word in words:
        out += word["text"] if word.get("join") or not out else " " + word["text"]
    return " ".join(out.split())
