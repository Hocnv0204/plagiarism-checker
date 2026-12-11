"""Embedding service (phase 2 of the design).

The Java backend sends sentences and gets back normalised sentence vectors. Nearest-neighbour search
happens in PostgreSQL with pgvector, so this service only runs the model.

The model loads on the first request, so the container starts fast. Default: BAAI/bge-base-en-v1.5
(about 110M parameters, 768 dimensions), which runs on CPU. On a slow or 8 GB machine set
EMBEDDING_MODEL=sentence-transformers/all-MiniLM-L6-v2 (about 22M parameters, 384 dimensions).
"""

import os
import threading
from typing import Protocol

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

MODEL_NAME = os.getenv("EMBEDDING_MODEL", "BAAI/bge-base-en-v1.5")
MAX_SENTENCES = int(os.getenv("EMBEDDING_MAX_SENTENCES", "512"))
BATCH_SIZE = int(os.getenv("EMBEDDING_BATCH_SIZE", "32"))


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


_encoder: Encoder | None = None
_lock = threading.Lock()


def get_encoder() -> Encoder:
    global _encoder
    with _lock:
        if _encoder is None:
            _encoder = SentenceTransformerEncoder(MODEL_NAME)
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


app = FastAPI(title="Plagiarism checker embedding service", version="0.1.0")


@app.get("/health")
def health() -> dict:
    return {"status": "ok", "model": MODEL_NAME, "loaded": _encoder is not None}


@app.post("/embed", response_model=EmbedResponse)
def embed(request: EmbedRequest) -> EmbedResponse:
    if len(request.sentences) > MAX_SENTENCES:
        raise HTTPException(status_code=413, detail=f"At most {MAX_SENTENCES} sentences per request")
    encoder = get_encoder()
    vectors = encoder.encode([s.strip() for s in request.sentences])
    return EmbedResponse(model=MODEL_NAME, dimension=encoder.dimension, vectors=vectors)
