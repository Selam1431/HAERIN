"""The only code that talks to Ollama. Both features share these errors."""
import asyncio

import httpx

from .config import Settings


class ModelUnavailable(Exception):
    """Ollama cannot be reached, is too slow or reports an error."""


class InvalidModelAnswer(Exception):
    """The model did not answer in the agreed form."""


async def post(client: httpx.AsyncClient, settings: Settings, path: str,
               body: dict, timeout_seconds: float) -> dict:
    try:
        # Limits the whole call. Closing the connection stops the work.
        async with asyncio.timeout(timeout_seconds):
            response = await client.post(
                f"{settings.ollama_url}{path}", json=body, timeout=None)
            response.raise_for_status()
    except (httpx.HTTPError, TimeoutError) as error:
        raise ModelUnavailable from error

    try:
        answer = response.json()
    except ValueError as error:
        raise InvalidModelAnswer from error
    if not isinstance(answer, dict):
        raise InvalidModelAnswer
    return answer
