"""Finds recipes by meaning. Holds vectors in memory only.

The index is a copy that can be rebuilt at any time. Spring Boot decides which
recipes exist and may be shown, so a stale entry here can never be displayed.
"""
import hashlib
import math

import httpx

from .config import Settings
from .models import IndexRequest, RecipeScore
from .ollama import InvalidModelAnswer, post

# nomic-embed-text is trained with these prefixes.
DOCUMENT, QUERY = "search_document: ", "search_query: "
BATCH_SIZE = 16


class RecipeIndex:
    def __init__(self, settings: Settings):
        self.settings = settings
        self.version: str | None = None
        self._entries: dict[int, tuple[str, list[float]]] = {}

    def __len__(self) -> int:
        return len(self._entries)

    async def update(self, request: IndexRequest, embed) -> int:
        """Replaces the index and embeds new or changed texts only.

        Returns how many texts were embedded. If anything fails, the old index
        stays as it was.
        """
        known = {text_hash: vector for text_hash, vector
                 in self._entries.values()}
        hashes = {document.recipeId: _hash(document.text)
                  for document in request.documents}
        # A dict removes duplicates: equal texts are embedded once.
        missing = list({hashes[document.recipeId]: document.text
                        for document in request.documents
                        if hashes[document.recipeId] not in known}.items())

        for start in range(0, len(missing), BATCH_SIZE):
            batch = missing[start:start + BATCH_SIZE]
            vectors = await embed([DOCUMENT + text for _, text in batch])
            known.update(zip((text_hash for text_hash, _ in batch), vectors))

        if len({len(known[text_hash]) for text_hash in hashes.values()}) > 1:
            raise InvalidModelAnswer
        self._entries = {recipe_id: (text_hash, known[text_hash])
                         for recipe_id, text_hash in hashes.items()}
        self.version = request.version
        return len(missing)

    def search(self, vector: list[float]) -> list[RecipeScore]:
        """Exact search. Vectors have length 1, so this is the cosine."""
        if any(len(vector) != len(entry) for _, entry in self._entries.values()):
            raise InvalidModelAnswer
        scores = [RecipeScore(recipeId=recipe_id,
                              score=round(math.sumprod(vector, entry), 4))
                  for recipe_id, (_, entry) in self._entries.items()]
        return sorted(scores, key=lambda item: (-item.score, item.recipeId))


def _hash(text: str) -> str:
    return hashlib.sha256(text.encode()).hexdigest()


async def embed(texts: list[str], settings: Settings,
                client: httpx.AsyncClient) -> list[list[float]]:
    answer = await post(client, settings, "/api/embed", {
        "model": settings.embedding_model,
        "input": texts,
        "keep_alive": settings.embedding_keep_alive,
        # Refuse long texts instead of silently cutting off their end.
        "truncate": False,
    }, settings.embedding_timeout_seconds)
    vectors = answer.get("embeddings")
    if not isinstance(vectors, list) or len(vectors) != len(texts):
        raise InvalidModelAnswer
    return [_normalized(vector) for vector in vectors]


def _normalized(vector) -> list[float]:
    if not isinstance(vector, list) or not vector or not all(
            type(value) in (int, float) and math.isfinite(value)
            for value in vector):
        raise InvalidModelAnswer
    length = math.hypot(*vector)
    if not length or not math.isfinite(length):
        raise InvalidModelAnswer
    return [value / length for value in vector]
