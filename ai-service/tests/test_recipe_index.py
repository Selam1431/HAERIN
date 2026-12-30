"""Recipe search with a fake embedding model."""
import asyncio
import json

import httpx
import pytest

from app.config import Settings
from app.main import create_app
from tests.test_service import BODY, GOOD, URL, client

INDEX, SEARCH = "/v1/recipes/index", "/v1/recipes/search"
V1, V2 = "a" * 64, "b" * 64
WORDS = ("noodle", "taco", "stew")


def vector(text):
    """One dimension per known word, plus a little of everything."""
    return [0.1 + (word in text) for word in WORDS]


class FakeOllama:
    def __init__(self):
        self.inputs = []

    def __call__(self, request):
        body = json.loads(request.content)
        self.inputs.append(body["input"])
        return httpx.Response(
            200, json={"embeddings": [vector(text) for text in body["input"]]})


def index_body(version=V1, **texts):
    texts = texts or {"r7": "noodle soup", "r11": "beef taco"}
    return {"version": version, "documents": [
        {"recipeId": int(key[1:]), "text": text} for key, text in texts.items()]}


def ids(response):
    return [match["recipeId"] for match in response.json()["matches"]]


def test_ranks_by_similarity_and_uses_the_model_prefixes():
    fake = FakeOllama()
    with client(fake) as http:
        assert http.put(INDEX, json=index_body()).json() == {
            "recipes": 2, "embedded": 2}
        response = http.post(SEARCH, json={"version": V1, "query": "taco night"})
        assert ids(response) == [11, 7]
        assert response.json()["matches"][0]["score"] <= 1
    assert fake.inputs == [["search_document: noodle soup",
                            "search_document: beef taco"],
                           ["search_query: taco night"]]


def test_embeds_only_changed_texts_and_forgets_removed_recipes():
    fake = FakeOllama()
    with client(fake) as http:
        http.put(INDEX, json=index_body())
        response = http.put(INDEX, json=index_body(
            V2, r7="noodle soup", r5="chicken stew", r6="chicken stew"))
        assert response.json() == {"recipes": 3, "embedded": 1}
        assert sorted(ids(http.post(SEARCH, json={
            "version": V2, "query": "stew"}))) == [5, 6, 7]
        # An old version is refused instead of answered from the wrong data.
        assert http.post(SEARCH, json={
            "version": V1, "query": "stew"}).status_code == 409


def test_search_before_indexing_does_not_call_the_model():
    fake = FakeOllama()
    with client(fake) as http:
        assert http.post(SEARCH, json={
            "version": V1, "query": "stew"}).status_code == 409
    assert fake.inputs == []


def test_failed_update_keeps_the_old_index():
    fake = FakeOllama()

    def handler(request):
        if b"broken" in request.content:
            return httpx.Response(500)
        return fake(request)

    with client(handler) as http:
        http.put(INDEX, json=index_body())
        assert http.put(INDEX, json=index_body(
            V2, r1="broken")).status_code == 503
        assert ids(http.post(SEARCH, json={
            "version": V1, "query": "noodle"})) == [7, 11]


@pytest.mark.parametrize("answer", [
    {}, {"embeddings": []}, {"embeddings": "x"}, {"embeddings": [[1, 2]]},
    {"embeddings": [[1, 2], []]}, {"embeddings": [[1, 2], [0, 0]]},
    {"embeddings": [[1, 2], ["a", 1]]}, {"embeddings": [[1, 2], [True, 1]]},
    {"embeddings": [[1, 2], [1, 2, 3]]}, [],
])
def test_rejects_unusable_vectors(answer):
    with client(lambda request: httpx.Response(200, json=answer)) as http:
        assert http.put(INDEX, json=index_body()).status_code == 502
        assert http.post(SEARCH, json={
            "version": V1, "query": "x"}).status_code == 409


def test_rejects_not_a_number():
    text = '{"embeddings": [[1, NaN], [1, 1]]}'
    with client(lambda request: httpx.Response(200, text=text)) as http:
        assert http.put(INDEX, json=index_body()).status_code == 502


def test_large_updates_are_sent_in_batches():
    fake = FakeOllama()
    texts = {f"r{number}": f"stew {number}" for number in range(1, 41)}
    with client(fake) as http:
        assert http.put(INDEX, json=index_body(
            **texts)).json()["embedded"] == 40
    assert [len(batch) for batch in fake.inputs] == [16, 16, 8]


@pytest.mark.parametrize("path, body", [
    (INDEX, {"version": "x", "documents": []}),
    (INDEX, {"version": V1, "documents": [{"recipeId": 0, "text": "a"}]}),
    (INDEX, {"version": V1, "documents": [{"recipeId": 1, "text": "a"}] * 2}),
    (INDEX, {"version": V1, "documents": [{"recipeId": 1, "text": "a" * 3001}]}),
    (SEARCH, {"version": V1, "query": ""}),
    (SEARCH, {"version": V1, "query": "a" * 301}),
    (SEARCH, {"version": V1, "query": "a", "userId": 1}),
])
def test_rejects_invalid_requests(path, body):
    method = "PUT" if path == INDEX else "POST"
    with client(FakeOllama()) as http:
        assert http.request(method, path, json=body).status_code == 422


def test_limits_the_size_of_both_operations():
    with client(FakeOllama()) as http:
        assert http.put(INDEX, content=b"x" * 2_000_001).status_code == 413
        assert http.post(SEARCH, content=b"x" * 20_000).status_code == 413


def test_search_gives_up_while_the_large_model_is_working():
    async def scenario():
        started, release = asyncio.Event(), asyncio.Event()
        fake = FakeOllama()

        async def handler(request):
            if request.url.path == "/api/embed":
                return fake(request)
            started.set()
            await release.wait()
            return httpx.Response(
                200, json={"message": {"content": json.dumps(GOOD)}})

        app = create_app(Settings(), httpx.MockTransport(handler))
        async with app.router.lifespan_context(app), httpx.AsyncClient(
                transport=httpx.ASGITransport(app), base_url="http://test") as http:
            await http.put(INDEX, json=index_body())
            query = {"version": V1, "query": "noodle"}
            explanation = asyncio.create_task(http.post(URL, json=BODY))
            await started.wait()
            assert (await http.post(SEARCH, json=query)).status_code == 429
            release.set()
            assert (await explanation).status_code == 200
            assert (await http.post(SEARCH, json=query)).status_code == 200

    asyncio.run(scenario())
