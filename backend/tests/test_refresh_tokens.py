from tests.helpers import signup
import threading
from datetime import datetime, timedelta, timezone

from sqlalchemy import text

from app.core.config import settings
from app.core.security import hash_refresh_token
from app.db.database import SessionLocal
from app.models.refresh_token import RefreshToken
from app.models.user import User
from app.services.token_cleanup import purge_expired_refresh_tokens


# ---------------------------------------------------------------- helpers

def register(client, email="user@example.com", password="correct-horse-1"):
    resp = signup(client, {"email": email, "password": password}
    )
    assert resp.status_code == 200, resp.text
    return resp.json()["tokens"]


def login(client, email="user@example.com", password="correct-horse-1"):
    resp = client.post(
        "/auth/login", json={"email": email, "password": password}
    )
    assert resp.status_code == 200, resp.text
    return resp.json()["tokens"]


def refresh(client, refresh_token):
    return client.post("/auth/refresh", json={"refresh_token": refresh_token})


def row_for(token):
    """Fetch the stored RefreshToken row for a raw token string."""
    db = SessionLocal()
    try:
        row = (
            db.query(RefreshToken)
            .filter(RefreshToken.token_hash == hash_refresh_token(token))
            .first()
        )
        if row is not None:
            db.expunge(row)
        return row
    finally:
        db.close()


def as_utc(dt):
    # SQLite returns naive datetimes; we always store UTC.
    return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)


# ------------------------------------------------------- normal rotation

def test_refresh_rotates_token_and_keeps_family(client):
    t1 = register(client)["refresh_token"]

    resp = refresh(client, t1)
    assert resp.status_code == 200, resp.text
    t2 = resp.json()["tokens"]["refresh_token"]
    assert t2 != t1

    old_row, new_row = row_for(t1), row_for(t2)
    assert old_row.revoked is True
    assert new_row.revoked is False
    assert old_row.family_id == new_row.family_id


def test_rotated_token_can_be_refreshed_again(client):
    t = register(client)["refresh_token"]
    for _ in range(3):
        resp = refresh(client, t)
        assert resp.status_code == 200, resp.text
        t = resp.json()["tokens"]["refresh_token"]


def test_each_login_gets_its_own_family(client):
    t1 = register(client)["refresh_token"]
    t2 = login(client)["refresh_token"]
    assert row_for(t1).family_id != row_for(t2).family_id


def test_garbage_and_access_tokens_are_rejected(client):
    tokens = register(client)
    assert refresh(client, "not-a-jwt").status_code == 401
    # An access token must not work as a refresh token.
    assert refresh(client, tokens["access_token"]).status_code == 401


# --------------------------------------------------------- reuse detection

def test_replaying_a_rotated_token_revokes_the_whole_family(client):
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]

    # Attacker (or buggy client) replays the already-rotated t1.
    assert refresh(client, t1).status_code == 401

    # The legitimate, still-unused t2 is now dead too.
    assert row_for(t2).revoked is True
    assert refresh(client, t2).status_code == 401


def test_reuse_in_one_family_does_not_affect_another_login(client):
    a1 = register(client)["refresh_token"]
    b1 = login(client)["refresh_token"]  # separate device/session

    a2 = refresh(client, a1).json()["tokens"]["refresh_token"]
    assert refresh(client, a1).status_code == 401  # replay in family A

    assert row_for(a2).revoked is True  # family A is dead
    assert row_for(b1).revoked is False  # family B untouched
    assert refresh(client, b1).status_code == 200


def test_tampered_token_is_rejected(client):
    t = register(client)["refresh_token"]
    forged = t[:-2] + ("AA" if not t.endswith("AA") else "BB")
    assert refresh(client, forged).status_code == 401
    # The genuine token is unaffected by the failed attempt.
    assert refresh(client, t).status_code == 200


# ------------------------------------------------------------------ logout

def test_logout_revokes_the_whole_family(client):
    tokens = register(client)
    t1 = tokens["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]
    headers = {"Authorization": f"Bearer {t2['access_token']}"}

    resp = client.post(
        "/auth/logout",
        json={"refresh_token": t2["refresh_token"]},
        headers=headers,
    )
    assert resp.status_code == 204

    assert row_for(t2["refresh_token"]).revoked is True
    assert refresh(client, t2["refresh_token"]).status_code == 401


def test_logout_works_with_the_refresh_token_alone(client):
    # The phone may log out long after its access token expired (or retry a logout it could not send while offline)
    t = register(client)["refresh_token"]
    resp = client.post("/auth/logout", json={"refresh_token": t})
    assert resp.status_code == 204
    assert row_for(t).revoked is True
    assert refresh(client, t).status_code == 401


def test_logout_with_an_unknown_token_is_a_silent_no_op(client):
    resp = client.post("/auth/logout", json={"refresh_token": "not-a-real-token"})
    assert resp.status_code == 204


# --------------------------------------------------------------- expiry/GC

def test_expires_at_is_set_from_config(client):
    t = register(client)["refresh_token"]
    expected = datetime.now(timezone.utc) + timedelta(
        days=settings.REFRESH_TOKEN_EXPIRE_DAYS
    )
    delta = abs(as_utc(row_for(t).expires_at) - expected)
    assert delta < timedelta(minutes=1)


def test_purge_removes_only_expired_rows(client):
    t1 = register(client)["refresh_token"]
    t2 = refresh(client, t1).json()["tokens"]["refresh_token"]
    t3 = refresh(client, t2).json()["tokens"]["refresh_token"]
    # State now: t1 revoked, t2 revoked, t3 active, all unexpired.

    # Expire t1 only.
    db = SessionLocal()
    try:
        db.query(RefreshToken).filter(
            RefreshToken.token_hash == hash_refresh_token(t1)
        ).update(
            {"expires_at": datetime.now(timezone.utc) - timedelta(days=1)},
            synchronize_session=False,
        )
        db.commit()
    finally:
        db.close()

    assert purge_expired_refresh_tokens() == 1

    assert row_for(t1) is None  # expired -> gone
    assert row_for(t2) is not None  # revoked but unexpired -> kept
    assert row_for(t2).revoked is True
    assert row_for(t3) is not None  # active -> kept

    # Kept revoked row still enables reuse detection.
    assert refresh(client, t2).status_code == 401
    assert row_for(t3).revoked is True


def test_purge_is_a_noop_when_nothing_expired(client):
    register(client)
    assert purge_expired_refresh_tokens() == 0


# ------------------------------------------------------------ SQLite quirks

def test_sqlite_foreign_keys_are_enforced(client):
    db = SessionLocal()
    try:
        assert db.execute(text("PRAGMA foreign_keys")).scalar() == 1
    finally:
        db.close()


def test_deleting_a_user_cascades_to_refresh_tokens(client):
    t = register(client)["refresh_token"]
    assert row_for(t) is not None

    db = SessionLocal()
    try:
        db.query(User).delete(synchronize_session=False)
        db.commit()
    finally:
        db.close()

    assert row_for(t) is None


# -------------------------------------------------------- concurrent rotation

def test_concurrent_refresh_allows_at_most_one_success(client):
    """Two simultaneous refreshes with the same token: one wins, one loses,
    and the loss is treated as reuse so the winner's new token is revoked."""
    for _ in range(5):  # repeat to give a race a chance to show up
        email = f"race-{threading.get_ident()}-{_}@example.com"
        t1 = register(client, email)["refresh_token"]

        barrier = threading.Barrier(2)
        responses = []

        def worker():
            barrier.wait()
            responses.append(refresh(client, t1))

        threads = [threading.Thread(target=worker) for _ in range(2)]
        for th in threads:
            th.start()
        for th in threads:
            th.join()

        statuses = sorted(r.status_code for r in responses)
        assert statuses == [200, 401], statuses

        winner = next(r for r in responses if r.status_code == 200)
        new_token = winner.json()["tokens"]["refresh_token"]

        # The loser's request revoked the family, so the winner's token
        # is dead as well.
        assert row_for(new_token).revoked is True
        assert refresh(client, new_token).status_code == 401