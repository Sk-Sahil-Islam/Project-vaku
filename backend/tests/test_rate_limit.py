"""Throttling of login, register and the password-reset routes, and the limiter itself."""
import pytest

from app.core import rate_limit
from app.core.config import settings
from app.core.rate_limit import SlidingWindowLimiter

PASSWORD = "correct-horse-1"
EMAIL = "user@example.com"


class FakeClock:
    def __init__(self):
        self.now = 1000.0

    def __call__(self):
        return self.now


# ------------------------------------------------------------ the limiter itself

def test_blocks_after_max_events_and_frees_after_the_window():
    clock = FakeClock()
    limiter = SlidingWindowLimiter(3, 60, clock=clock)
    for _ in range(3):
        assert not limiter.is_blocked("a")
        limiter.record("a")
    assert limiter.is_blocked("a")

    clock.now += 59
    assert limiter.is_blocked("a")
    clock.now += 2
    assert not limiter.is_blocked("a")


def test_keys_are_independent_and_reset_works():
    limiter = SlidingWindowLimiter(1, 60, clock=FakeClock())
    limiter.record("a")
    assert limiter.is_blocked("a")
    assert not limiter.is_blocked("b")
    limiter.reset("a")
    assert not limiter.is_blocked("a")


def test_retry_after_counts_down():
    clock = FakeClock()
    limiter = SlidingWindowLimiter(1, 60, clock=clock)
    limiter.record("a")
    assert 59 <= limiter.retry_after("a") <= 61
    clock.now += 30
    assert 29 <= limiter.retry_after("a") <= 31
    assert limiter.retry_after("unknown") == 1


# ------------------------------------------------------------ the routes

@pytest.fixture()
def limits_on(monkeypatch):
    monkeypatch.setattr(settings, "RATE_LIMIT_ENABLED", True)


def register(client, email=EMAIL):
    resp = client.post("/auth/register", json={"email": email, "password": PASSWORD})
    assert resp.status_code == 201, resp.text


def login(client, password, email=EMAIL):
    return client.post("/auth/login", json={"email": email, "password": password})


def test_login_is_locked_after_too_many_wrong_passwords(client, limits_on):
    register(client)
    for _ in range(10):
        assert login(client, "wrong-password-1").status_code == 401

    blocked = login(client, "wrong-password-1")
    assert blocked.status_code == 429
    assert int(blocked.headers["Retry-After"]) >= 1
    assert login(client, PASSWORD).status_code == 429          # even the right password, while locked


def test_other_accounts_are_not_locked_out(client, limits_on):
    register(client)
    register(client, "other@example.com")
    for _ in range(10):
        login(client, "wrong-password-1")
    assert login(client, "wrong-password-1").status_code == 429
    assert login(client, PASSWORD, "other@example.com").status_code == 200


def test_a_good_login_resets_the_failure_count(client, limits_on):
    register(client)
    for _ in range(9):
        assert login(client, "wrong-password-1").status_code == 401
    assert login(client, PASSWORD).status_code == 200
    for _ in range(9):
        assert login(client, "wrong-password-1").status_code == 401     # counting started again from zero


def test_register_is_throttled_per_address(client, limits_on, monkeypatch):
    monkeypatch.setattr(rate_limit.register_attempts, "max_events", 2)
    register(client, "a@example.com")
    register(client, "b@example.com")
    resp = client.post("/auth/register", json={"email": "c@example.com", "password": PASSWORD})
    assert resp.status_code == 429


def test_forgot_password_is_throttled_but_answers_the_same(client, limits_on, monkeypatch):
    monkeypatch.setattr(rate_limit.forgot_attempts, "max_events", 2)
    first = client.post("/auth/forgot-password", json={"email": "nobody@example.com"})
    second = client.post("/auth/forgot-password", json={"email": EMAIL})
    assert first.status_code == second.status_code == 200
    assert first.json() == second.json()                      # an attacker can't tell which exists
    assert client.post("/auth/forgot-password", json={"email": EMAIL}).status_code == 429


def test_nothing_is_throttled_when_switched_off(client, monkeypatch):
    monkeypatch.setattr(settings, "RATE_LIMIT_ENABLED", False)
    register(client)
    for _ in range(12):
        assert login(client, "wrong-password-1").status_code == 401