"""DELETE /auth/me. Qdrant is never contacted: the wrappers in app.api.image_meta are replaced by fakes."""
from tests.helpers import signup
import pytest

from app.api import image_meta
from app.core.config import settings

PASSWORD = "correct-horse-1"
SHA = "a" * 64


def register(client, email):
    return signup(client, {"email": email, "password": PASSWORD})


def bearer(resp):
    return {"Authorization": f"Bearer {resp.json()['tokens']['access_token']}"}


def delete(client, headers=None, password=PASSWORD):
    return client.request("DELETE", "/auth/me", json={"password": password}, headers=headers)


@pytest.fixture()
def app(client, monkeypatch):
    state = {"busy": False, "broken": False}

    def fake_delete(user_id):
        if state["broken"]:
            raise RuntimeError("Qdrant is down")

    monkeypatch.setattr(image_meta, "_delete_vectors", fake_delete)
    monkeypatch.setattr(image_meta, "_upload_in_progress", lambda user_id: state["busy"])
    monkeypatch.setattr(image_meta, "_existing_hashes", lambda user_id, hashes: set(hashes))
    client.app.include_router(image_meta.router)
    client.state = state
    return client


def test_requires_login(app):
    assert delete(app).status_code == 401


def test_deletes_the_account_and_ends_its_sessions(app):
    mine, other = register(app, "me@example.com"), register(app, "other@example.com")
    for user in (mine, other):
        body = {"items": [{"sha_id": SHA, "tags": ["beach"]}]}
        assert app.put("/images/tags", json=body, headers=bearer(user)).status_code == 200

    assert delete(app, bearer(mine)).status_code == 204

    refresh = {"refresh_token": mine.json()["tokens"]["refresh_token"]}
    assert app.get("/auth/me", headers=bearer(mine)).status_code == 401
    assert app.post("/auth/refresh", json=refresh).status_code == 401
    assert app.post("/auth/login", json={"email": "me@example.com", "password": PASSWORD}).status_code == 401
    assert app.post("/auth/logout", json=refresh).status_code == 204  # the app signs out right after
    assert len(app.get("/images/tags", headers=bearer(other)).json()["items"]) == 1

    again = register(app, "me@example.com")
    assert again.status_code == 200
    assert app.get("/images/tags", headers=bearer(again)).json()["items"] == []


@pytest.mark.parametrize("flag, code", [("busy", 409), ("broken", 503)])
def test_account_is_kept_when_the_data_cannot_be_deleted(app, flag, code):
    me = register(app, "me@example.com")
    app.state[flag] = True

    assert delete(app, bearer(me)).status_code == code
    assert app.get("/auth/me", headers=bearer(me)).status_code == 200


def test_password_is_required_and_checked(app):
    me = register(app, "me@example.com")

    assert app.delete("/auth/me", headers=bearer(me)).status_code == 422
    wrong = delete(app, bearer(me), password="not-my-password")

    assert (wrong.status_code, wrong.json()["detail"]) == (400, "Password is incorrect")
    assert app.get("/auth/me", headers=bearer(me)).status_code == 200


def test_guessing_is_throttled(app, monkeypatch):
    monkeypatch.setattr(settings, "RATE_LIMIT_ENABLED", True)  # off by default in the tests
    me = register(app, "me@example.com")
    codes = [delete(app, bearer(me), password="wrong-guess").status_code for _ in range(11)]

    assert codes == [400] * 10 + [429]
    assert delete(app, bearer(me)).status_code == 429  # even the right password has to wait
    assert app.get("/auth/me", headers=bearer(me)).status_code == 200