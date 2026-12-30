"""HAERIN AI service. Internal only: Spring Boot is its single client.

It has no database, users, carts or prices. It picks between sentences that are
already true, and it says which published recipes are close to a search text.
"""
import asyncio
from contextlib import asynccontextmanager
import logging
import time

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse
import httpx

from .chooser import choose
from .config import Settings, load_settings
from .models import (ChoiceRequest, ChoiceResponse, IndexRequest,
                     IndexResponse, SearchRequest, SearchResponse)
from .ollama import InvalidModelAnswer, ModelUnavailable
from .recipe_index import QUERY, RecipeIndex, embed

INDEX_PATH = "/v1/recipes/index"
MAX_BODY_BYTES = 16_384
# 1,000 recipe texts of a typical 600 characters, with room to spare
MAX_INDEX_BYTES = 2_000_000
# An embedding takes about 50 ms, so a short wait is better than refusing.
MAX_WAIT_SECONDS = 0.5

log = logging.getLogger("haerin.ai")


def create_app(settings: Settings,
               transport: httpx.AsyncBaseTransport | None = None) -> FastAPI:
    @asynccontextmanager
    async def lifespan(app: FastAPI):
        # trust_env=False: a proxy setting must not redirect the prompts.
        async with httpx.AsyncClient(
                transport=transport, trust_env=False) as client:
            app.state.client = client
            yield

    app = FastAPI(title="HAERIN AI service", lifespan=lifespan,
                  docs_url=None, redoc_url=None, openapi_url=None)
    # One Ollama call at a time, so that the two models never work together.
    ollama = asyncio.Lock()
    indexing = asyncio.Lock()
    index = RecipeIndex(settings)

    @app.middleware("http")
    async def limit_body(request: Request, call_next):
        if request.method in ("POST", "PUT"):
            length = request.headers.get("content-length", "")
            limit = (MAX_INDEX_BYTES if request.url.path == INDEX_PATH
                     else MAX_BODY_BYTES)
            if not length.isdigit():
                return JSONResponse({"detail": "Length required"}, 411)
            if int(length) > limit:
                return JSONResponse({"detail": "Request too large"}, 413)
        return await call_next(request)

    @asynccontextmanager
    async def ollama_turn(wait_seconds: float):
        try:
            await asyncio.wait_for(ollama.acquire(), wait_seconds)
        except TimeoutError:
            raise HTTPException(429, "Busy") from None
        try:
            yield
        finally:
            ollama.release()

    @asynccontextmanager
    async def reported(operation: str):
        """Turns model errors into statuses. Logs no texts, only the outcome."""
        start = time.perf_counter()
        outcome = "error"
        try:
            yield
            outcome = "ok"
        except ModelUnavailable:
            outcome = "unavailable"
            raise HTTPException(503, "Model unavailable") from None
        except InvalidModelAnswer:
            outcome = "invalid"
            raise HTTPException(502, "Invalid model answer") from None
        except HTTPException as error:
            outcome = str(error.status_code)
            raise
        finally:
            log.info("%s outcome=%s ms=%d", operation, outcome,
                     (time.perf_counter() - start) * 1000)

    async def embed_in_turn(texts: list[str], wait_seconds: float):
        async with ollama_turn(wait_seconds):
            return await embed(texts, settings, app.state.client)

    @app.get("/health")
    async def health():
        return {"status": "UP"}

    @app.post("/v1/explanations/choice")
    async def explanation_choice(body: ChoiceRequest) -> ChoiceResponse:
        # Slow, so there is no queue: the caller has a fallback.
        if ollama.locked():
            raise HTTPException(429, "Busy")
        async with reported("choice"), ollama_turn(MAX_WAIT_SECONDS):
            return await choose(body, settings, app.state.client)

    @app.put(INDEX_PATH)
    async def update_index(body: IndexRequest) -> IndexResponse:
        if indexing.locked():
            raise HTTPException(429, "Busy")
        async with reported("index"), indexing:
            # Takes a turn per batch, so searches can run in between.
            embedded = await index.update(body, lambda texts: embed_in_turn(
                texts, settings.timeout_seconds))
            return IndexResponse(recipes=len(index), embedded=embedded)

    @app.post("/v1/recipes/search")
    async def search(body: SearchRequest) -> SearchResponse:
        async with reported("search"):
            if body.version != index.version:
                raise HTTPException(409, "Index out of date")
            [vector] = await embed_in_turn(
                [QUERY + body.query], MAX_WAIT_SECONDS)
            # The index may have changed while waiting.
            if body.version != index.version:
                raise HTTPException(409, "Index out of date")
            return SearchResponse(matches=index.search(vector))

    return app


logging.basicConfig(level=logging.INFO,
                    format="%(asctime)s %(levelname)s %(name)s %(message)s")
# httpx logs every URL at INFO.
logging.getLogger("httpx").setLevel(logging.WARNING)
app = create_app(load_settings())
