from app.api import auth as auth_api


def signup(client, body):
    """Register and enter the emailed code. Returns the verify response, or the register one if refused."""
    codes = []
    real = auth_api.send_verification_email
    auth_api.send_verification_email = lambda email, code: codes.append(code)
    try:
        resp = client.post("/auth/register", json=body)
        if resp.status_code != 202:
            return resp
        return client.post("/auth/verify-email", json={**body, "code": codes[-1]})
    finally:
        auth_api.send_verification_email = real
