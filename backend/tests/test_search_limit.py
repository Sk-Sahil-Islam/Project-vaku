import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.api import images
from app.api.deps import get_current_user
from app.core.config import settings
from app.db.database import Base, SessionLocal, engine
from app.models.user import User
from app.services import search_quota


@pytest.fixture()
def api(monkeypatch):
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)
    with SessionLocal() as db:
        db.add_all([User(id=i, email=f"{i}@x.com", password_hash="x") for i in ("a", "b")])
        db.commit()

    # No Jina or Qdrant in tests
    monkeypatch.setattr(images, "_encode_text", lambda q: [0.0])
    monkeypatch.setattr(images, "search_user_images", lambda **kw: [])
    monkeypatch.setattr(settings, "SEARCH_DAILY_LIMIT", 5)

    app = FastAPI()
    app.include_router(images.router)
    who = {"id": "a"}
    app.dependency_overrides[get_current_user] = lambda: User(id=who["id"])
    with TestClient(app, raise_server_exceptions=False) as client:
        yield client, who


def search(client):
    print('hey')
    return client.post("/images/search", json={"query": "dog"})


def left(client):
    return client.get("/images/search/quota").json()["quota"]["remaining"]


def test_sixth_search_is_refused_per_user(api):
    client, who = api
    assert [search(client).json()["quota"]["remaining"] for _ in range(5)] == [4, 3, 2, 1, 0]
    assert search(client).status_code == 429
    who["id"] = "b"
    assert search(client).status_code == 200


def test_resets_next_day(api, monkeypatch):
    client, _ = api
    for _ in range(5):
        search(client)
    monkeypatch.setattr(search_quota, "_today", lambda: "2099-01-01")
    assert search(client).status_code == 200


def test_failed_and_blank_searches_are_free(api, monkeypatch):
    client, _ = api

    def boom(q):
        raise RuntimeError("embedding API down")

    monkeypatch.setattr(images, "_encode_text", boom)
    assert search(client).status_code == 500
    assert client.post("/images/search", json={"query": "   "}).status_code == 400
    assert left(client) == 5


def test_parallel_requests_cannot_pass_the_limit(api):
    from concurrent.futures import ThreadPoolExecutor

    with ThreadPoolExecutor(8) as pool:
        allowed = list(pool.map(lambda _: search_quota.reserve("a")[0], range(20)))
    assert sum(allowed) == 5


def test_zero_switches_the_limit_off(api, monkeypatch):
    client, _ = api
    monkeypatch.setattr(settings, "SEARCH_DAILY_LIMIT", 0)
    assert all(search(client).status_code == 200 for _ in range(7))
    assert client.get("/images/search/quota").json() == {"quota": None}