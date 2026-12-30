"""Uses a fake Ollama, so no model is needed."""
import asyncio
import json

from fastapi.testclient import TestClient
import httpx
import pytest

from app.chooser import answer_schema
from app.config import Settings, load_settings
from app.main import create_app
from app.models import ChoiceRequest

BODY = {
    "openings": [{"id": "TASTE", "text": "Bring a taste of Mexico."},
                 {"id": "QUICK", "text": "Beef Tacos takes about 25 minutes."}],
    "highlights": [{"id": "15", "text": "Your cart includes: Lime."}],
    "closings": [{"id": "NEEDED", "text": "You still need 1 of 7."}],
}
GOOD = {"openingId": "QUICK", "highlightId": "15", "closingId": "NEEDED"}
URL = "/v1/explanations/choice"


def client(handler, **settings):
    return TestClient(create_app(
        Settings(**settings), httpx.MockTransport(handler)))


def answering(content):
    text = content if isinstance(content, str) else json.dumps(content)
    return lambda request: httpx.Response(
        200, json={"message": {"content": text}})


def test_returns_the_choice_and_sends_the_limits():
    seen = []

    def handler(request):
        seen.append(json.loads(request.content))
        return answering(GOOD)(request)

    with client(handler) as http:
        response = http.post(URL, json=BODY)

    assert (response.status_code, response.json()) == (200, GOOD)
    sent = seen[0]
    assert sent["options"]["num_ctx"] == 2048
    assert sent["options"]["num_predict"] == 80
    assert sent["keep_alive"] == "30s"
    assert sent["stream"] is False
    assert sent["format"]["properties"]["openingId"]["enum"] == ["TASTE", "QUICK"]


@pytest.mark.parametrize("answer", [
    "Sure! I pick QUICK",
    '{"openingId": "QUICK", "highl',
    "[]", "null",
    {**GOOD, "openingId": "This dish is allergen-free"},
    {**GOOD, "highlightId": "3"},
    {**GOOD, "highlightId": None},
    {**GOOD, "closingId": 7},
    {**GOOD, "price": 0},
    {"openingId": "QUICK"},
])
def test_rejects_anything_that_was_not_offered(answer):
    with client(answering(answer)) as http:
        response = http.post(URL, json=BODY)
    assert response.status_code == 502
    assert "allergen" not in response.text


def test_works_without_highlights():
    body = {**BODY, "highlights": []}
    assert "highlightId" not in answer_schema(ChoiceRequest(**body))["properties"]
    answer = {"openingId": "TASTE", "closingId": "NEEDED"}
    with client(answering(answer)) as http:
        assert http.post(URL, json=body).json()["highlightId"] is None
    with client(answering(GOOD)) as http:
        assert http.post(URL, json=body).status_code == 502


@pytest.mark.parametrize("status", [404, 500])
def test_model_errors_become_503(status):
    with client(lambda request: httpx.Response(status, text="secret")) as http:
        response = http.post(URL, json=BODY)
    assert response.status_code == 503
    assert "secret" not in response.text


def test_unreachable_model_becomes_503_and_health_stays_up():
    def handler(request):
        raise httpx.ConnectError("refused")

    with client(handler) as http:
        assert http.post(URL, json=BODY).status_code == 503
        assert http.get("/health").json() == {"status": "UP"}


def test_slow_model_times_out():
    async def handler(request):
        await asyncio.sleep(5)

    with client(handler, timeout_seconds=0.05) as http:
        assert http.post(URL, json=BODY).status_code == 503


def test_second_request_is_refused_while_one_is_running():
    async def scenario():
        started, release = asyncio.Event(), asyncio.Event()
        calls = 0

        async def handler(request):
            nonlocal calls
            calls += 1
            started.set()
            await release.wait()
            return answering(GOOD)(request)

        app = create_app(Settings(), httpx.MockTransport(handler))
        async with app.router.lifespan_context(app), httpx.AsyncClient(
                transport=httpx.ASGITransport(app), base_url="http://test") as http:
            first = asyncio.create_task(http.post(URL, json=BODY))
            await started.wait()
            refused = await asyncio.gather(
                *(http.post(URL, json=BODY) for _ in range(5)))
            assert {r.status_code for r in refused} == {429}
            release.set()
            assert (await first).status_code == 200
            assert (await http.post(URL, json=BODY)).status_code == 200
            assert calls == 2

    asyncio.run(scenario())


@pytest.mark.parametrize("change", [
    {"openings": []},
    {"openings": BODY["openings"][:1] * 2},
    {"openings": [{"id": "bad id", "text": "x"}]},
    {"openings": [{"id": "A", "text": "x" * 301}]},
    {"closings": None},
    {"jwt": "token"},
])
def test_rejects_invalid_requests_without_calling_the_model(change):
    def handler(request):
        raise AssertionError("must not be called")

    with client(handler) as http:
        assert http.post(URL, json={**BODY, **change}).status_code == 422


def test_limits_the_request_size():
    with client(answering(GOOD)) as http:
        assert http.post(URL, content=b"x" * 20_000).status_code == 413
        assert http.post(URL, content=iter([b"x"])).status_code == 411


def test_has_no_public_documentation():
    with client(answering(GOOD)) as http:
        for path in ("/docs", "/redoc", "/openapi.json"):
            assert http.get(path).status_code == 404


def test_settings_are_read_and_checked():
    settings = load_settings({"OLLAMA_URL": "http://x:1/", "AI_KEEP_ALIVE": "0"})
    assert (settings.ollama_url, settings.keep_alive) == ("http://x:1", "0")
    for bad in ({"OLLAMA_URL": "x"}, {"AI_MAX_TOKENS": "9999"},
                {"AI_CONTEXT_SIZE": "1"}, {"AI_TIMEOUT_SECONDS": "0"}):
        with pytest.raises(ValueError):
            load_settings(bad)
