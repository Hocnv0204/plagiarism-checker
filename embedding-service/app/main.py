"""Embedding service (phase 2 of the design).

The Java backend sends sentences and gets back normalised sentence vectors. Nearest-neighbour search
happens in PostgreSQL with pgvector, so this service only runs the model.

The model loads on the first request, so the container starts fast. Default: BAAI/bge-base-en-v1.5
(about 110M parameters, 768 dimensions), which runs on CPU. On a slow or 8 GB machine set
EMBEDDING_MODEL=sentence-transformers/all-MiniLM-L6-v2 (about 22M parameters, 384 dimensions).

EMBEDDING_BACKEND=hashing swaps the model for a hashed bag of words and word pairs. It needs no download
and no torch, but it only sees shared words, not meaning: use it for tests and demos, never for real checks.
"""

import hashlib
import math
import os
import re
import threading
from typing import Protocol

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

MODEL_NAME = os.getenv("EMBEDDING_MODEL", "BAAI/bge-base-en-v1.5")
MAX_SENTENCES = int(os.getenv("EMBEDDING_MAX_SENTENCES", "512"))
BATCH_SIZE = int(os.getenv("EMBEDDING_BATCH_SIZE", "32"))
BACKEND = os.getenv("EMBEDDING_BACKEND", "sentence-transformers").strip().lower()
HASHING_DIM = int(os.getenv("EMBEDDING_DIM", "768"))
HASHING_NAME = "hashing-bag-of-words (not semantic, test only)"


class Encoder(Protocol):
    def encode(self, sentences: list[str]) -> list[list[float]]: ...

    @property
    def dimension(self) -> int: ...


class SentenceTransformerEncoder:
    """Wraps sentence-transformers; imported lazily so tests do not need torch."""

    def __init__(self, model_name: str):
        from sentence_transformers import SentenceTransformer

        self._model = SentenceTransformer(model_name, device="cpu")

    def encode(self, sentences: list[str]) -> list[list[float]]:
        vectors = self._model.encode(
            sentences, batch_size=BATCH_SIZE, normalize_embeddings=True, convert_to_numpy=True
        )
        return vectors.tolist()

    @property
    def dimension(self) -> int:
        return self._model.get_sentence_embedding_dimension()


class HashingEncoder:
    """Signed feature hashing of words (weight 1) and adjacent word pairs (weight 0.5), L2-normalised."""

    _WORD = re.compile(r"[^\W_]+", re.UNICODE)

    def __init__(self, dimension: int = HASHING_DIM):
        self._dimension = dimension

    def _bucket(self, feature: str) -> tuple[int, float]:
        h = int.from_bytes(hashlib.blake2b(feature.encode("utf-8"), digest_size=8).digest(), "big")
        return h % self._dimension, (1.0 if (h >> 63) == 0 else -1.0)

    def encode(self, sentences: list[str]) -> list[list[float]]:
        out = []
        for sentence in sentences:
            v = [0.0] * self._dimension
            words = self._WORD.findall(sentence.lower())
            for w in words:
                i, sign = self._bucket(w)
                v[i] += sign
            for a, b in zip(words, words[1:]):
                i, sign = self._bucket(a + " " + b)
                v[i] += 0.5 * sign
            norm = math.sqrt(sum(x * x for x in v))
            out.append([x / norm for x in v] if norm > 0 else v)
        return out

    @property
    def dimension(self) -> int:
        return self._dimension


def model_name() -> str:
    return HASHING_NAME if BACKEND == "hashing" else MODEL_NAME


_encoder: Encoder | None = None
_lock = threading.Lock()


def get_encoder() -> Encoder:
    global _encoder
    with _lock:
        if _encoder is None:
            if BACKEND == "hashing":
                _encoder = HashingEncoder()
            elif BACKEND == "sentence-transformers":
                _encoder = SentenceTransformerEncoder(MODEL_NAME)
            else:
                raise RuntimeError(f"Unknown EMBEDDING_BACKEND {BACKEND!r}: use sentence-transformers or hashing")
        return _encoder


def set_encoder(encoder: Encoder | None) -> None:
    """Used by tests to plug in a fake encoder."""
    global _encoder
    _encoder = encoder


class EmbedRequest(BaseModel):
    sentences: list[str] = Field(..., min_length=1)


class EmbedResponse(BaseModel):
    model: str
    dimension: int
    vectors: list[list[float]]


app = FastAPI(title="Plagiarism checker embedding service", version="0.2.0")


@app.get("/health")
def health() -> dict:
    return {"status": "ok", "model": model_name(), "loaded": _encoder is not None}


@app.post("/embed", response_model=EmbedResponse)
def embed(request: EmbedRequest) -> EmbedResponse:
    if len(request.sentences) > MAX_SENTENCES:
        raise HTTPException(status_code=413, detail=f"At most {MAX_SENTENCES} sentences per request")
    encoder = get_encoder()
    vectors = encoder.encode([s.strip() for s in request.sentences])
    return EmbedResponse(model=model_name(), dimension=encoder.dimension, vectors=vectors)
