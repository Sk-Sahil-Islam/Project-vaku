from tests.helpers import signup
from datetime import datetime, timedelta, timezone

from app.db.database import SessionLocal
from app.models.password_reset import PasswordResetCode
from app.services.token_cleanup import purge_old_password_reset_codes


def test_only_long_expired_reset_codes_are_deleted(client):
    resp = signup(client, {"email": "user@example.com", "password": "correct-horse-1"})
    user_id = resp.json()["user"]["id"]
    now = datetime.now(timezone.utc)

    db = SessionLocal()
    try:
        for name, expires in [
            ("long-expired", now - timedelta(days=2)),
            ("just-expired", now - timedelta(hours=1)),
            ("active", now + timedelta(minutes=5)),
        ]:
            db.add(PasswordResetCode(user_id=user_id, code_hash=name, expires_at=expires))
        db.commit()
    finally:
        db.close()

    assert purge_old_password_reset_codes() == 1

    db = SessionLocal()
    try:
        left = {row.code_hash for row in db.query(PasswordResetCode).all()}
    finally:
        db.close()
    assert left == {"just-expired", "active"}