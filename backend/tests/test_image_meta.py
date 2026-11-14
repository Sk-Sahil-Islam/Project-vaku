"""Tags (GET/PUT /images/tags) and /images/rehash.

Qdrant is never contacted: the two small wrappers in app.api.image_meta are replaced by fakes.
"""
import pytest

from app.api import image_meta

SHA_A = "a" * 64
SHA_B = "b" * 64
SHA_C = "c" * 64


# ---------------------------------------------------------------- helpers

def auth(client, email="user@example.com"):
    resp = client.post("/auth/register", json={"email": email, "password": "correct-horse-1"})
    assert resp.status_code == 201, resp.text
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


def rec(sha, tags, at):
    return {"sha_id": sha, "tags": tags, "updated_at": at}


# ---------------------------------------------------------------- tags

def test_requires_login(meta):
    assert meta.get("/images/tags").status_code == 401
    assert put(meta, {}, rec(SHA_A, ["x"], 1)).status_code == 401


def test_put_then_get_roundtrip(meta):
    h = auth(meta)
    resp = put(meta, h, rec(SHA_A, ["Goa", "beach"], 1000))
    assert resp.status_code == 200, resp.text
    assert resp.json()["items"] == [rec(SHA_A, ["beach", "Goa"], 1000)]
    assert resp.json()["server_time"] > 0

    got = meta.get("/images/tags", headers=h).json()
    assert got["items"] == [rec(SHA_A, ["beach", "Goa"], 1000)]


def test_tags_are_cleaned(meta):
    h = auth(meta)
    long_tag = "x" * 80
    items = put(meta, h, rec(SHA_A, ["  Beach ", "beach", "", "Big   Sky", long_tag], 5)).json()["items"]
    assert items[0]["tags"] == ["Beach", "Big Sky", "x" * 40]


def test_photo_that_is_not_the_users_is_rejected_not_fatal(meta):
    h = auth(meta)
    resp = put(meta, h, rec(SHA_A, ["ok"], 1), rec(SHA_C, ["nope"], 1), rec("zzz", ["bad"], 1))
    assert resp.status_code == 200
    body = resp.json()
    assert [i["sha_id"] for i in body["items"]] == [SHA_A]
    assert {(r["sha_id"], r["reason"]) for r in body["rejected"]} == {(SHA_C, "unknown_image"), ("zzz", "invalid_sha")}


def test_newest_edit_wins_and_answer_is_the_stored_state(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["new"], 2000))

    older = put(meta, h, rec(SHA_A, ["old"], 1000)).json()["items"]
    assert older == [rec(SHA_A, ["new"], 2000)]          # the phone adopts this

    newer = put(meta, h, rec(SHA_A, ["newest"], 3000)).json()["items"]
    assert newer == [rec(SHA_A, ["newest"], 3000)]

    same_time = put(meta, h, rec(SHA_A, ["other"], 3000)).json()["items"]
    assert same_time == [rec(SHA_A, ["newest"], 3000)]   # equal time keeps what is stored


def test_removing_all_tags_keeps_the_record(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["x"], 1000))
    put(meta, h, rec(SHA_A, [], 2000))
    assert meta.get("/images/tags", headers=h).json()["items"] == [rec(SHA_A, [], 2000)]


def test_future_edit_time_is_clamped(meta):
    h = auth(meta)
    far_future = 4_000_000_000_000
    stored = put(meta, h, rec(SHA_A, ["x"], far_future)).json()
    assert stored["items"][0]["updated_at"] <= stored["server_time"] + 5 * 60 * 1000


def test_since_only_returns_what_changed(meta, monkeypatch):
    h = auth(meta)
    clock = {"now": 1_000_000}
    monkeypatch.setattr(image_meta, "_now_ms", lambda: clock["now"])

    put(meta, h, rec(SHA_A, ["a"], 1))
    clock["now"] = 2_000_000
    put(meta, h, rec(SHA_B, ["b"], 2))

    recent = meta.get("/images/tags", params={"since": 1_500_000}, headers=h).json()["items"]
    assert [i["sha_id"] for i in recent] == [SHA_B]

    everything = meta.get("/images/tags", headers=h).json()["items"]
    assert {i["sha_id"] for i in everything} == {SHA_A, SHA_B}


def test_users_never_see_each_others_tags(meta):
    a = auth(meta, "a@example.com")
    b = auth(meta, "b@example.com")
    put(meta, a, rec(SHA_A, ["private"], 1))
    assert meta.get("/images/tags", headers=b).json()["items"] == []


# ---------------------------------------------------------------- rehash

def rehash(client, headers, *items):
    return client.post("/images/rehash", json={"items": list(items)}, headers=headers)


def test_rehash_moves_photo_and_its_tags(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["beach"], 1000))

    resp = rehash(meta, h, {"old_sha_id": SHA_A, "new_sha_id": SHA_C})
    assert resp.status_code == 200, resp.text
    assert resp.json()["results"] == [{"old_sha_id": SHA_A, "new_sha_id": SHA_C, "status": "rekeyed"}]

    tags = {i["sha_id"]: i for i in meta.get("/images/tags", headers=h).json()["items"]}
    assert SHA_A not in tags
    assert tags[SHA_C]["tags"] == ["beach"] and tags[SHA_C]["updated_at"] == 1000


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


def test_rehash_tags_merge_newest_wins(meta):
    h = auth(meta)
    put(meta, h, rec(SHA_A, ["from-old"], 1000), rec(SHA_B, ["from-new"], 5000))
    rehash(meta, h, {"old_sha_id": SHA_A, "new_sha_id": SHA_B})

    tags = {i["sha_id"]: i for i in meta.get("/images/tags", headers=h).json()["items"]}
    assert SHA_A not in tags
    assert tags[SHA_B]["tags"] == ["from-new"]                          # the newer edit won