import pytest

from app.api import auth as auth_api

BODY = {"email": "new@example.com", "password": "correct-horse-1"}


@pytest.fixture()
def codes(monkeypatch):
    sent = []
    monkeypatch.setattr(auth_api, "send_verification_email", lambda email, code: sent.append(code))
    return sent


def verify(client, code, **changes):
    return client.post("/auth/verify-email", json={**BODY, "code": code, **changes})


def wrong(code):
    return f"{(int(code) + 1) % 1_000_000:06d}"


def test_no_session_until_the_code_is_entered(client, codes):
    resp = client.post("/auth/register", json=BODY)
    assert resp.status_code == 202
    assert "tokens" not in resp.json()
    assert client.post("/auth/login", json=BODY).status_code == 403
    assert verify(client, wrong(codes[-1])).status_code == 400
    assert verify(client, codes[-1]).status_code == 200
    assert client.post("/auth/login", json=BODY).status_code == 200
    assert client.post("/auth/register", json=BODY).status_code == 409


def test_code_needs_the_matching_password(client, codes):
    client.post("/auth/register", json=BODY)
    assert verify(client, codes[-1], password="someone-elses-1").status_code == 400


def test_code_dies_after_too_many_guesses(client, codes):
    client.post("/auth/register", json=BODY)
    for _ in range(10):
        verify(client, wrong(codes[-1]))
    assert verify(client, codes[-1]).status_code == 400


def test_resend_has_a_cooldown_and_reveals_nothing(client, codes):
    client.post("/auth/register", json=BODY)
    first = client.post("/auth/resend-verification", json={"email": BODY["email"]})
    unknown = client.post("/auth/resend-verification", json={"email": "nobody@example.com"})
    assert first.json() == unknown.json()
    assert len(codes) == 1
