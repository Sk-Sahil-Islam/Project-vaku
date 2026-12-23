"""Tags (GET/PUT /images/tags) and /images/rehash.

Qdrant is never contacted: the two small wrappers in app.api.image_meta are replaced by fakes.
"""
from tests.helpers import signup
import pytest

from app.api import image_meta

SHA_A = "a" * 64
SHA_B = "b" * 64
SHA_C = "c" * 64


# ---------------------------------------------------------------- helpers

def auth(client, email="user@example.com"):
    resp = signup(client, {"email": email, "password": "correct-horse-1"})
    assert resp.status_code == 200, resp.text
    return {"Authorization": f"Bearer {resp.json()['tokens']['access_token']}"}


@pytest.fixture()
def meta(client, monkeypatch):
    """The test client with the image_meta routes and a fake Qdrant that 'owns' SHA_A and SHA_B."""
    state = {"owned": {SHA_A, SHA_B}, "rekey": []}

    monkeypatch.setattr(
        image_meta, "_existing_hashes",
        lambda user_id, hashes: {h for h in hashes if h in state["owned"]},
    )

    def fake_rekey(user_id, items):
        state["rekey"].append(items)
        out = []
        for old, new, _ in items:
            if old in state["owned"]:
                state["owned"].discard(old)
                state["owned"].add(new)
                out.append("renamed" if old == new else "rekeyed")
            elif new in state["owned"]:
                out.append("already_done")
            else:
                out.append("not_found")
        return out

    monkeypatch.setattr(image_meta, "_rekey", fake_rekey)
    client.app.include_router(image_meta.router)
    client.state = state
    return client


def put(client, headers, *items):
    return client.put("/images/tags", json={"items": list(items)}, headers=headers)


def rec(sha, tags, only_if_missing=False):
    return {"sha_id": sha, "tags": tags, "only_if_missing": only_if_missing}


def plain(items):
    return {i["sha_id"]: i["tags"] for i in items}


# ---------------------------------------------------------------- tags

def test_requires_login(meta):
    assert meta.get("/images/tags").status_code == 401
    assert put(meta, {}, rec(SHA_A, ["x"])).status_code == 401


def test_put_then_get_roundtrip(meta):
    h = auth(meta)
    resp = put(meta, h, rec(SHA_A, ["Goa", "beach"]))
    assert resp.status_code == 200, resp.text
    assert plain(resp.json()["items"]) == {SHA_A: ["beach", "Goa"]}
    assert resp.json()["items"][0]["version"] > 0
    assert plain(meta.get("/images/tags", headers=h).json()["items"]) == {SHA_A: ["beach", "Goa"]}


def test_tags_are_cleaned(meta):
    h = auth(meta)
    items = put(meta, h, rec(SHA_A, ["  Beach ", "beach", "", "Big   Sky", "x" * 80])).json()["items"]
    assert items[0]["tags"] == ["Beach", "Big Sky", "x" * 40]


def test_photo_that_is_not_the_users_is_rejected_not_fatal(meta):
    h = auth(meta)
    resp = put(meta, h, rec(SHA_A, ["ok"]), rec(SHA_C, ["nope"]), rec("zzz", ["bad"]))
    assert resp.status_code == 200
    body = resp.json()
    assert [i["sha_id"] for i in body["items"]] == [SHA_A]
    assert {(r["sha_id"], r["reason"]) for r in body["rejected"]} == {(SHA_C, "unknown_image"), ("zzz", "invalid_sha")}


def test_last_save_wins_and_version_rises_even_if_the_clock_goes_back(meta, monkeypatch):
    h = auth(meta)
    clock = {"now": 2_000_000}
    monkeypatch.setattr(image_meta, "_now_ms", lambda: clock["now"])
    first = put(meta, h, rec(SHA_A, ["first"])).json()["items"][0]
    clock["now"] = 1_000_000
    second = put(meta, h, rec(SHA_A, ["second"])).json()["items"][0]
    assert second["tags"] == ["second"] and second["version"] > first["version"]


def test_resend_never_replaces(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["kept"]))
    items = put(meta, h, rec(SHA_A, ["stale"], True), rec(SHA_B, ["added"], True)).json()["items"]
    assert plain(items) == {SHA_A: ["kept"], SHA_B: ["added"]}


def test_removing_all_tags_keeps_the_record(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["x"]))
    put(meta, h, rec(SHA_A, []))
    assert plain(meta.get("/images/tags", headers=h).json()["items"]) == {SHA_A: []}


def test_since_only_returns_what_changed(meta, monkeypatch):
    h = auth(meta)
    clock = {"now": 1_000_000}
    monkeypatch.setattr(image_meta, "_now_ms", lambda: clock["now"])

    put(meta, h, rec(SHA_A, ["a"]))
    clock["now"] = 2_000_000
    put(meta, h, rec(SHA_B, ["b"]))

    recent = meta.get("/images/tags", params={"since": 1_500_000}, headers=h).json()["items"]
    assert [i["sha_id"] for i in recent] == [SHA_B]

    everything = meta.get("/images/tags", headers=h).json()["items"]
    assert {i["sha_id"] for i in everything} == {SHA_A, SHA_B}


def test_users_never_see_each_others_tags(meta):
    a = auth(meta, "a@example.com")
    b = auth(meta, "b@example.com")
    put(meta, a, rec(SHA_A, ["private"]))
    assert meta.get("/images/tags", headers=b).json()["items"] == []


# ---------------------------------------------------------------- rehash

def rehash(client, headers, *items):
    return client.post("/images/rehash", json={"items": list(items)}, headers=headers)


def test_rehash_moves_photo_and_its_tags(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["beach"]))

    resp = rehash(meta, h, {"old_sha_id": SHA_A, "new_sha_id": SHA_C})
    assert resp.status_code == 200, resp.text
    assert resp.json()["results"] == [{"old_sha_id": SHA_A, "new_sha_id": SHA_C, "status": "rekeyed"}]

    tags = {i["sha_id"]: i for i in meta.get("/images/tags", headers=h).json()["items"]}
    assert SHA_A not in tags
    assert tags[SHA_C]["tags"] == ["beach"]


def test_rehash_twice_is_harmless(meta):
    h = auth(meta)
    item = {"old_sha_id": SHA_A, "new_sha_id": SHA_C}
    assert rehash(meta, h, item).json()["results"][0]["status"] == "rekeyed"
    assert rehash(meta, h, item).json()["results"][0]["status"] == "already_done"


def test_rehash_unknown_photo_and_bad_hash(meta):
    h = auth(meta)
    out = rehash(
        meta, h,
        {"old_sha_id": SHA_C, "new_sha_id": "d" * 64},
        {"old_sha_id": "nope", "new_sha_id": SHA_A},
    ).json()["results"]
    assert [r["status"] for r in out] == ["not_found", "invalid"]


def test_rehash_rename_only(meta):
    h = auth(meta)
    out = rehash(meta, h, {"old_sha_id": SHA_A, "new_sha_id": SHA_A, "filename": "../../Holiday.jpg"})
    assert out.json()["results"][0]["status"] == "renamed"
    assert meta.state["rekey"][-1] == [(SHA_A, SHA_A, "Holiday.jpg")]   # path part removed


def test_rehash_tags_merge_newest_wins(meta, monkeypatch):
    h = auth(meta)
    clock = {"now": 1_000_000}
    monkeypatch.setattr(image_meta, "_now_ms", lambda: clock["now"])
    put(meta, h, rec(SHA_A, ["from-old"]))
    clock["now"] = 2_000_000
    put(meta, h, rec(SHA_B, ["from-new"]))
    rehash(meta, h, {"old_sha_id": SHA_A, "new_sha_id": SHA_B})

    tags = {i["sha_id"]: i for i in meta.get("/images/tags", headers=h).json()["items"]}
    assert SHA_A not in tags
    assert tags[SHA_B]["tags"] == ["from-new"]                          # the newer edit won