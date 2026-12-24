"""A refresh whose answer got lost must not log the phone out (REFRESH_REUSE_GRACE_SECONDS)."""
from tests.helpers import signup
from datetime import datetime, timedelta, timezone

import pytest

from app.core.config import settings
from app.core.security import hash_refresh_token
from app.db.database import SessionLocal
from app.models.refresh_token import RefreshToken

PASSWORD = "correct-horse-1"


def register(client, email="user@example.com"):
    resp = signup(client, {"email": email, "password": PASSWORD})
    assert resp.status_code == 200, resp.text
    return resp.json()["tokens"]


def refresh(client, token):
    return client.post("/auth/refresh", json={"refresh_token": token})


def row_for(token):
    db = SessionLocal()
    try:
        row = db.query(RefreshToken).filter(RefreshToken.token_hash == hash_refresh_token(token)).first()
        if row is not None:
            db.expunge(row)
        return row
    finally:
        db.close()


def make_old(token, minutes=5):
    db = SessionLocal()
    try:
        db.query(RefreshToken).filter(RefreshToken.token_hash == hash_refresh_token(token)).update(
            {"created_at": datetime.now(timezone.utc) - timedelta(minutes=minutes)}
        )
        db.commit()
    finally:
        db.close()


@pytest.fixture()
def grace(monkeypatch):
    monkeypatch.setattr(settings, "REFRESH_REUSE_GRACE_SECONDS", 30)


def test_retry_after_a_lost_answer_gets_a_fresh_token(client, grace):
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]      # the phone never received this answer

    retry = refresh(client, t1)                                      # so it asks again with the old token
    assert retry.status_code == 200, retry.text
    t3 = retry.json()["tokens"]["refresh_token"]

    assert row_for(t3).family_id == row_for(t1).family_id
    assert row_for(t2).revoked is False                              # the retry revoked nothing
    assert refresh(client, t3).status_code == 200                    # and the new token really works


def test_replay_after_the_grace_window_is_still_theft(client, grace):
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]
    make_old(t2)                                                     # the replacement is older than 30 s

    assert refresh(client, t1).status_code == 401
    assert row_for(t2).revoked is True                               # the whole login was revoked


def test_replay_of_a_token_whose_replacement_was_already_used_is_theft(client, grace):
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]
    t3 = refresh(client, t2).json()["tokens"]["refresh_token"]       # the phone really received t2 and used it

    assert refresh(client, t1).status_code == 401
    assert row_for(t3).revoked is True


def test_replay_after_logout_is_not_forgiven(client, grace):
    t1 = register(client)["refresh_token"]
    second = refresh(client, t1).json()["tokens"]
    out = client.post(
        "/auth/logout",
        json={"refresh_token": second["refresh_token"]},
        headers={"Authorization": f"Bearer {second['access_token']}"},
    )
    assert out.status_code == 204

    assert refresh(client, t1).status_code == 401


def test_grace_off_keeps_the_strict_behaviour(client, monkeypatch):
    monkeypatch.setattr(settings, "REFRESH_REUSE_GRACE_SECONDS", 0)
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]

    assert refresh(client, t1).status_code == 401
    assert row_for(t2).revoked is True