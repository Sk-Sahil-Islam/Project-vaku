from tests.test_refresh_tokens import register, refresh

OLD = "correct-horse-1"
NEW = "brand-new-pass-2"


def auth(tokens):
    return {"Authorization": f"Bearer {tokens['access_token']}"}


def test_change_password_signs_out_old_sessions_and_keeps_this_one(client):
    tokens = register(client)

    resp = client.post(
        "/auth/change-password",
        headers=auth(tokens),
        json={"current_password": OLD, "new_password": NEW},
    )
    assert resp.status_code == 200, resp.text
    new_tokens = resp.json()["tokens"]

    assert refresh(client, tokens["refresh_token"]).status_code == 401
    assert refresh(client, new_tokens["refresh_token"]).status_code == 200

    assert client.post(
        "/auth/login", json={"email": "user@example.com", "password": OLD}
    ).status_code == 401
    assert client.post(
        "/auth/login", json={"email": "user@example.com", "password": NEW}
    ).status_code == 200


def test_change_password_rejects_wrong_current_password(client):
    tokens = register(client)
    resp = client.post(
        "/auth/change-password",
        headers=auth(tokens),
        json={"current_password": "not-my-password", "new_password": NEW},
    )
    assert resp.status_code == 400


def test_change_password_rejects_same_password(client):
    tokens = register(client)
    resp = client.post(
        "/auth/change-password",
        headers=auth(tokens),
        json={"current_password": OLD, "new_password": OLD},
    )
    assert resp.status_code == 400


def test_change_password_requires_login(client):
    resp = client.post(
        "/auth/change-password",
        json={"current_password": OLD, "new_password": NEW},
    )
    assert resp.status_code == 401