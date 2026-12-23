"""DELETE /images/data. Qdrant is never contacted: the wrappers in app.api.image_meta are replaced by fakes."""
from tests.helpers import signup
import pytest

from app.api import image_meta

SHA = "a" * 64


def auth(client, email):
    resp = signup(client, {"email": email, "password": "correct-horse-1"})
    assert resp.status_code == 200, resp.text
    return {"Authorization": f"Bearer {resp.json()['tokens']['access_token']}"}


@pytest.fixture()
def meta(client, monkeypatch):
    state = {"deleted": [], "busy": False, "broken": False}

    def fake_delete(user_id):
        if state["broken"]:
            raise RuntimeError("Qdrant is down")
        state["deleted"].append(user_id)

    monkeypatch.setattr(image_meta, "_delete_vectors", fake_delete)
    monkeypatch.setattr(image_meta, "_upload_in_progress", lambda user_id: state["busy"])
    monkeypatch.setattr(image_meta, "_existing_hashes", lambda user_id, hashes: set(hashes))
    client.app.include_router(image_meta.router)
    client.state = state
    return client


def save_tag(client, headers):
    body = {"items": [{"sha_id": SHA, "tags": ["beach"]}]}
    assert client.put("/images/tags", json=body, headers=headers).status_code == 200


def tags(client, headers):
    return client.get("/images/tags", headers=headers).json()["items"]


def test_requires_login(meta):
    assert meta.delete("/images/data").status_code == 401
    assert meta.state["deleted"] == []


def test_deletes_only_the_callers_data_and_can_be_repeated(meta):
    me, other = auth(meta, "me@example.com"), auth(meta, "other@example.com")
    save_tag(meta, me)
    save_tag(meta, other)

    assert meta.delete("/images/data", headers=me).status_code == 204

    assert len(meta.state["deleted"]) == 1
    assert tags(meta, me) == []
    assert len(tags(meta, other)) == 1
    assert meta.delete("/images/data", headers=me).status_code == 204


@pytest.mark.parametrize("flag, code", [("busy", 409), ("broken", 503)])
def test_nothing_is_lost_when_it_cannot_run(meta, flag, code):
    me = auth(meta, "me@example.com")
    save_tag(meta, me)
    meta.state[flag] = True

    assert meta.delete("/images/data", headers=me).status_code == code
    assert len(tags(meta, me)) == 1
