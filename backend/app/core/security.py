import hashlib
import hmac
import secrets
from datetime import datetime, timedelta, timezone
from uuid import uuid4

import jwt
from pwdlib import PasswordHash

from app.core.config import settings

password_hash = PasswordHash.recommended()

# Precomputed once at import time. Used by /auth/login to verify against
# when the email doesn't exist, so timing is the same for known and
# unknown accounts.
DUMMY_HASH = password_hash.hash("dummy-password-for-timing")


def hash_password(password: str) -> str:
    return password_hash.hash(password)


def verify_password(
    plain_password: str,
    hashed_password: str,
) -> bool:
    return password_hash.verify(
        plain_password,
        hashed_password,
    )


def create_token(
    user_id: str,
    token_type: str,
    expires_delta: timedelta,
    extra_claims: dict | None = None,
) -> str:
    now = datetime.now(timezone.utc)

    payload = {
        **(extra_claims or {}),
        "sub": user_id,
        "type": token_type,
        "jti": str(uuid4()),
        "iat": now,
        "exp": now + expires_delta,
    }

    return jwt.encode(
        payload,
        settings.SECRET_KEY,
        algorithm=settings.ALGORITHM,
    )


def create_access_token(user_id: str) -> str:
    return create_token(
        user_id=user_id,
        token_type="access",
        expires_delta=timedelta(
            minutes=settings.ACCESS_TOKEN_EXPIRE_MINUTES
        ),
    )


def create_refresh_token(user_id: str) -> str:
    return create_token(
        user_id=user_id,
        token_type="refresh",
        expires_delta=timedelta(
            days=settings.REFRESH_TOKEN_EXPIRE_DAYS
        ),
    )


def hash_refresh_token(token: str) -> str:
    return hashlib.sha256(
        token.encode("utf-8")
    ).hexdigest()


# ---------------------------------------------------------------------------
# Password reset helpers
# ---------------------------------------------------------------------------

def generate_reset_code() -> str:
    """Cryptographically random 6-digit code, zero padded."""
    return f"{secrets.randbelow(1_000_000):06d}"


def hash_reset_code(user_id: str, code: str) -> str:
    """Keyed hash, so a leaked DB row cannot be brute-forced offline
    without SECRET_KEY (a bare SHA-256 of a 6-digit code is trivial to crack)."""
    return hmac.new(
        settings.SECRET_KEY.encode("utf-8"),
        f"{user_id}:{code}".encode("utf-8"),
        hashlib.sha256,
    ).hexdigest()


def password_fingerprint(stored_password_hash: str) -> str:
    return hashlib.sha256(
        stored_password_hash.encode("utf-8")
    ).hexdigest()[:16]


def create_password_reset_token(
    user_id: str,
    stored_password_hash: str,
) -> str:
    """Short-lived token proving the email code was verified.

    The ``pwf`` claim is tied to the current password hash, so the token stops
    working the moment the password changes (single use, no extra table).
    """
    return create_token(
        user_id=user_id,
        token_type="password_reset",
        expires_delta=timedelta(
            minutes=settings.PASSWORD_RESET_TOKEN_EXPIRE_MINUTES
        ),
        extra_claims={"pwf": password_fingerprint(stored_password_hash)},
    )