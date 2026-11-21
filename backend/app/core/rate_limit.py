"""Small in-memory throttling for the login and password-reset routes.

It lives in one server process: with several workers each has its own counters, so the real limit is a little looser.
That is still enough to stop password guessing and email bombing; put a proxy-level limit in front for more.
"""
import threading
import time
from collections import deque

from fastapi import HTTPException, Request, status

from app.core.config import settings


class SlidingWindowLimiter:
    """At most `max_events` events per `window_seconds` for each key."""

    def __init__(self, max_events: int, window_seconds: float, clock=time.monotonic):
        self.max_events = max_events
        self.window = window_seconds
        self._clock = clock
        self._events: dict[str, deque[float]] = {}
        self._lock = threading.Lock()
        self._since_sweep = 0

    def _prune(self, key: str, now: float) -> deque[float] | None:
        events = self._events.get(key)
        if events is None:
            return None
        while events and events[0] <= now - self.window:
            events.popleft()
        if not events:
            del self._events[key]
            return None
        return events

    def is_blocked(self, key: str) -> bool:
        with self._lock:
            events = self._prune(key, self._clock())
            return events is not None and len(events) >= self.max_events

    def retry_after(self, key: str) -> int:
        """Seconds until the oldest counted event leaves the window (at least 1)."""
        with self._lock:
            now = self._clock()
            events = self._prune(key, now)
            if not events:
                return 1
            return max(1, int(events[0] + self.window - now) + 1)

    def record(self, key: str) -> None:
        with self._lock:
            now = self._clock()
            self._prune(key, now)
            self._events.setdefault(key, deque()).append(now)
            self._since_sweep += 1
            if self._since_sweep >= 1000:          # forget keys nobody uses any more
                self._since_sweep = 0
                for other in list(self._events):
                    self._prune(other, now)

    def reset(self, key: str) -> None:
        with self._lock:
            self._events.pop(key, None)

    def clear(self) -> None:
        with self._lock:
            self._events.clear()


# Wrong passwords: 10 per account (keyed by email, so changing the address doesn't help a guesser) and a loose 200 per
# address every 15 minutes. Behind a proxy that doesn't pass X-Forwarded-For all users share one address, so the
# per-address limits are deliberately generous: they only stop floods, the per-account limits stop guessing.
# Keyed by email AND address: a stranger guessing from his own address can't lock the real owner out (he only blocks
# himself). A much looser ceiling per email still stops a guesser who rotates addresses.
login_failures = SlidingWindowLimiter(10, 15 * 60)
login_failures_by_email = SlidingWindowLimiter(100, 15 * 60)
login_failures_by_ip = SlidingWindowLimiter(200, 15 * 60)
# Every call counts
register_attempts = SlidingWindowLimiter(60, 60 * 60)
forgot_attempts = SlidingWindowLimiter(60, 60 * 60)
verify_attempts = SlidingWindowLimiter(10, 15 * 60)       # keyed by email + address
# Each emailed code also dies after PASSWORD_RESET_MAX_ATTEMPTS wrong guesses (counted in the database), so this
# per-email ceiling only has to stop a flood.
verify_attempts_by_email = SlidingWindowLimiter(60, 15 * 60)

ALL_LIMITERS = (
    login_failures,
    login_failures_by_email,
    login_failures_by_ip,
    register_attempts,
    forgot_attempts,
    verify_attempts,
    verify_attempts_by_email,
)


def reset_all() -> None:
    for limiter in ALL_LIMITERS:
        limiter.clear()


def client_ip(request: Request) -> str:
    if settings.TRUST_PROXY_HEADERS:
        forwarded = request.headers.get("x-forwarded-for")
        if forwarded:
            return forwarded.split(",")[0].strip() or "unknown"
    return request.client.host if request.client else "unknown"


def reject_if_blocked(limiter: SlidingWindowLimiter, key: str) -> None:
    if settings.RATE_LIMIT_ENABLED and limiter.is_blocked(key):
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail="Too many attempts. Please try again later.",
            headers={"Retry-After": str(limiter.retry_after(key))},
        )


def count_attempt(limiter: SlidingWindowLimiter, key: str) -> None:
    if settings.RATE_LIMIT_ENABLED:
        limiter.record(key)