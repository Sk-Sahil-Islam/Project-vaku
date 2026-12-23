import hmac
from datetime import datetime, timedelta, timezone
from uuid import uuid4

import jwt

from fastapi import APIRouter, Depends, HTTPException, Request, status, BackgroundTasks
from jwt.exceptions import InvalidTokenError
from sqlalchemy import update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.api.image_meta import delete_vectors_or_fail
from app.core.config import settings
from app.core.rate_limit import (
    client_ip,
    count_attempt,
    forgot_attempts,
    login_failures,
    login_failures_by_email,
    login_failures_by_ip,
    register_attempts,
    reject_if_blocked,
    verify_attempts,
    verify_attempts_by_email,
)
from app.core.security import (
    hash_password,
    verify_password,
    create_access_token,
    create_refresh_token,
    hash_refresh_token,
    DUMMY_HASH,
    generate_reset_code,
    hash_reset_code,
    password_fingerprint,
    create_password_reset_token,
)
from app.db.database import get_db
from app.models.image_tag import ImageTag
from app.models.search_usage import SearchUsage
from app.models.user import User
from app.models.refresh_token import RefreshToken
from app.models.password_reset import PasswordResetCode
from app.models.email_verification import EmailVerificationCode
from app.schemas.auth import (
    RegisterRequest,
    LoginRequest,
    TokenResponse,
    RefreshRequest,
    TokenUserResponse,
    UserResponse,
    DetailResponse,
    ForgotPasswordRequest,
    VerifyResetCodeRequest,
    VerifyResetCodeResponse,
    ResetPasswordRequest,
    ChangePasswordRequest,
    DeleteAccountRequest,
    VerifyEmailRequest,
    ResendVerificationRequest,
)
from app.services.email_service import send_password_reset_email, send_verification_email


router = APIRouter(prefix="/auth", tags=["Authentication"])


def issue_token_pair(
    user: User,
    db: Session,
    family_id: str | None = None,
) -> TokenUserResponse:
    """Create an access/refresh pair and store the refresh token's hash.

    A new login starts a new family; rotation passes the existing family_id
    so the whole chain can be revoked together.
    """
    access_token = create_access_token(user.id)
    refresh_token = create_refresh_token(user.id)

    db.add(
        RefreshToken(
            user_id=user.id,
            family_id=family_id or str(uuid4()),
            token_hash=hash_refresh_token(refresh_token),
            expires_at=datetime.now(timezone.utc)
            + timedelta(days=settings.REFRESH_TOKEN_EXPIRE_DAYS),
        )
    )

    return TokenUserResponse(
        tokens=TokenResponse(
            access_token=access_token,
            refresh_token=refresh_token
        ),
        user=UserResponse(
            id=user.id,
            email=user.email,
        ),
    )


def revoke_family(db: Session, family_id: str) -> None:
    """Revoke every still-active refresh token in a family."""
    db.execute(
        update(RefreshToken)
        .where(
            RefreshToken.family_id == family_id,
            RefreshToken.revoked.is_(False),
        )
        .values(revoked=True)
        .execution_options(synchronize_session=False)
    )


def _was_just_rotated(db: Session, token: RefreshToken) -> bool:
    """True when `token` was rotated only moments ago and its replacement is still alive.

    That is almost certainly the phone retrying because the answer to the first refresh got lost, not a thief, so the
    caller hands out a fresh token instead of revoking the login. Outside the grace window (or after a logout, which
    revokes the replacement too) a replay is treated as theft.
    """
    grace = settings.REFRESH_REUSE_GRACE_SECONDS
    if grace <= 0:
        return False

    successor = (
        db.query(RefreshToken)
        .filter(RefreshToken.family_id == token.family_id, RefreshToken.id > token.id)
        .order_by(RefreshToken.id.asc())
        .first()
    )
    if successor is None or successor.revoked:
        return False

    age = (datetime.now(timezone.utc) - _as_utc(successor.created_at)).total_seconds()
    return age <= grace


VERIFICATION_SENT_MESSAGE = "We've emailed you a verification code."
NOT_VERIFIED_MESSAGE = "Email not verified"


def send_new_verification_code(
    user: User,
    db: Session,
    background_tasks: BackgroundTasks,
) -> None:
    """Email a fresh sign-up code, unless one was sent moments ago. Commits."""
    now = datetime.now(timezone.utc)
    latest = (
        db.query(EmailVerificationCode)
        .filter(EmailVerificationCode.user_id == user.id)
        .order_by(EmailVerificationCode.created_at.desc())
        .first()
    )
    cooldown = settings.PASSWORD_RESET_RESEND_COOLDOWN_SECONDS
    if latest is not None and (now - _as_utc(latest.created_at)).total_seconds() < cooldown:
        db.commit()
        return

    # Only the newest code is valid.
    db.query(EmailVerificationCode).filter(
        EmailVerificationCode.user_id == user.id,
        EmailVerificationCode.used.is_(False),
    ).update({"used": True})

    code = generate_reset_code()
    db.add(
        EmailVerificationCode(
            user_id=user.id,
            code_hash=hash_reset_code(user.id, code),
            expires_at=now + timedelta(minutes=settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES),
        )
    )
    db.commit()
    background_tasks.add_task(send_verification_email, user.email, code)


@router.post(
    "/register",
    response_model=DetailResponse,
    status_code=status.HTTP_202_ACCEPTED,
)
def register(
    data: RegisterRequest,
    background_tasks: BackgroundTasks,
    request: Request,
    db: Session = Depends(get_db),
):
    ip = client_ip(request)
    reject_if_blocked(register_attempts, ip)
    count_attempt(register_attempts, ip)

    email = str(data.email).strip().lower()
    exists = HTTPException(status_code=409, detail="Email already exists")

    user = db.query(User).filter(User.email == email).first()

    if user is not None and user.email_verified:
        raise exists

    try:
        if user is None:
            user = User(email=email, password_hash=hash_password(data.password))
            db.add(user)
            db.flush()
        else:
            # Nobody has proved they own this address yet, so the newest sign-up wins
            user.password_hash = hash_password(data.password)

        send_new_verification_code(user, db, background_tasks)
    except IntegrityError:
        db.rollback()
        raise exists

    return DetailResponse(detail=VERIFICATION_SENT_MESSAGE)


@router.post("/verify-email", response_model=TokenUserResponse)
def verify_email(
    data: VerifyEmailRequest,
    request: Request,
    db: Session = Depends(get_db),
):
    email = str(data.email).strip().lower()
    email_key = f"signup|{email}"
    person_key = f"{email_key}|{client_ip(request)}"
    reject_if_blocked(verify_attempts, person_key)
    reject_if_blocked(verify_attempts_by_email, email_key)
    count_attempt(verify_attempts, person_key)
    count_attempt(verify_attempts_by_email, email_key)

    user = db.query(User).filter(User.email == email).first()

    # The password is required too: the code alone must not activate an account someone else set up
    password_ok = verify_password(data.password, user.password_hash if user else DUMMY_HASH)
    if user is None or not password_ok or user.email_verified:
        raise _invalid_code()

    record = (
        db.query(EmailVerificationCode)
        .filter(
            EmailVerificationCode.user_id == user.id,
            EmailVerificationCode.used.is_(False),
        )
        .order_by(EmailVerificationCode.created_at.desc())
        .with_for_update()
        .first()
    )

    if record is None or _as_utc(record.expires_at) <= datetime.now(timezone.utc):
        raise _invalid_code()

    # Counted in the database, so parallel guesses can't get past the limit
    db.execute(
        update(EmailVerificationCode)
        .where(EmailVerificationCode.id == record.id)
        .values(attempts=EmailVerificationCode.attempts + 1)
        .execution_options(synchronize_session=False)
    )
    db.refresh(record)

    if record.attempts > settings.PASSWORD_RESET_MAX_ATTEMPTS:
        record.used = True
        db.commit()
        raise _invalid_code()

    if not hmac.compare_digest(record.code_hash, hash_reset_code(user.id, data.code)):
        db.commit()
        raise _invalid_code()

    record.used = True
    user.email_verified = True
    tokens = issue_token_pair(user, db)
    db.commit()

    return tokens


@router.post("/resend-verification", response_model=DetailResponse)
def resend_verification(
    data: ResendVerificationRequest,
    background_tasks: BackgroundTasks,
    request: Request,
    db: Session = Depends(get_db),
):
    ip = client_ip(request)
    reject_if_blocked(register_attempts, ip)
    count_attempt(register_attempts, ip)

    email = str(data.email).strip().lower()
    user = db.query(User).filter(User.email == email).first()

    if user is not None and not user.email_verified:
        send_new_verification_code(user, db, background_tasks)

    return DetailResponse(detail=VERIFICATION_SENT_MESSAGE)


@router.post("/login", response_model=TokenUserResponse)
def login(
    data: LoginRequest,
    background_tasks: BackgroundTasks,
    request: Request,
    db: Session = Depends(get_db),
):
    email = str(data.email).strip().lower()
    ip = client_ip(request)
    person_key = f"{email}|{ip}"
    # Checked before the (slow) password hashing, so guessing can't tie the server up either
    reject_if_blocked(login_failures, person_key)
    reject_if_blocked(login_failures_by_email, email)
    reject_if_blocked(login_failures_by_ip, ip)

    user = db.query(User).filter(User.email == email).first()

    # Always run exactly one Argon2 verification, even when the user
    # doesn't exist, so response time doesn't reveal which emails are
    # registered.
    hash_to_check = user.password_hash if user else DUMMY_HASH
    password_ok = verify_password(data.password, hash_to_check)

    if user is None or not password_ok:
        count_attempt(login_failures, person_key)
        count_attempt(login_failures_by_email, email)
        count_attempt(login_failures_by_ip, ip)
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Incorrect email or password",
        )

    login_failures.reset(person_key)

    if not user.email_verified:
        send_new_verification_code(user, db, background_tasks)
        raise HTTPException(status_code=403, detail=NOT_VERIFIED_MESSAGE)

    tokens = issue_token_pair(user, db)
    db.commit()

    return tokens


@router.post("/refresh", response_model=TokenUserResponse)
def refresh_tokens(
    data: RefreshRequest,
    db: Session = Depends(get_db),
):
    invalid_token = HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Invalid, expired, or revoked refresh token",
    )

    try:
        payload = jwt.decode(
            data.refresh_token,
            settings.SECRET_KEY,
            algorithms=[settings.ALGORITHM],
            options={"require": ["sub", "exp", "jti", "type"]},
        )
    except InvalidTokenError:
        raise invalid_token

    if payload.get("type") != "refresh":
        raise invalid_token

    user_id = payload.get("sub")

    if not isinstance(user_id, str) or not user_id:
        raise invalid_token

    token_hash = hash_refresh_token(data.refresh_token)

    # Look the token up regardless of its revoked flag, so that a replayed
    # (already rotated) token can be told apart from an unknown one.
    stored_token = db.query(RefreshToken).filter(
        RefreshToken.token_hash == token_hash,
        RefreshToken.user_id == user_id,
    ).first()

    if stored_token is None:
        raise invalid_token

    family_id = stored_token.family_id

    if stored_token.revoked:
        # Rotated a moment ago and its replacement is alive: the phone is retrying a refresh whose answer got lost.
        if _was_just_rotated(db, stored_token):
            user = db.query(User).filter(User.id == user_id).first()
            if user is None:
                raise invalid_token
            tokens = issue_token_pair(user, db, family_id=family_id)
            db.commit()
            return tokens

        # Reuse detected: this token was already rotated (or logged out).
        # Someone may have stolen it, so kill the whole family.
        revoke_family(db, family_id)
        db.commit()
        raise invalid_token

    user = db.query(User).filter(User.id == user_id).first()

    if user is None:
        raise invalid_token

    # Atomic compare-and-swap: only one concurrent request can flip
    # revoked False -> True. This works on SQLite and PostgreSQL alike,
    # unlike SELECT ... FOR UPDATE, which SQLite ignores.
    result = db.execute(
        update(RefreshToken)
        .where(
            RefreshToken.id == stored_token.id,
            RefreshToken.revoked.is_(False),
        )
        .values(revoked=True)
        .execution_options(synchronize_session=False)
    )

    if result.rowcount != 1:
        # Lost the race: another request already rotated this token. Within the grace window that is the phone
        # sending the same refresh twice; otherwise it is indistinguishable from a replay, so treat it as one.
        if _was_just_rotated(db, stored_token):
            tokens = issue_token_pair(user, db, family_id=family_id)
            db.commit()
            return tokens
        revoke_family(db, family_id)
        db.commit()
        raise invalid_token

    # Issue the replacement in the same family and commit both changes
    # (revoke old + insert new) together.
    tokens = issue_token_pair(user, db, family_id=family_id)
    db.commit()

    return tokens


@router.post("/logout", status_code=status.HTTP_204_NO_CONTENT)
def logout(
    data: RefreshRequest,
    db: Session = Depends(get_db),
):
    # No access token needed: the refresh token is the credential (it is a 256-bit-random signed value that is only
    # looked up by its hash). That lets the phone revoke a session later even if its access token has long expired.
    # Revoking the whole family ends this login session, including any token already rotated out of it.
    # Unknown tokens are a silent no-op, so nothing can be probed.
    stored_token = db.query(RefreshToken).filter(
        RefreshToken.token_hash == hash_refresh_token(data.refresh_token),
    ).first()

    if stored_token is not None:
        revoke_family(db, stored_token.family_id)
        db.commit()

    return None


@router.get("/me", response_model=UserResponse)
def get_me(
    current_user: User = Depends(get_current_user),
):
    return current_user


@router.delete(
    "/me",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete my account",
    description=(
        "Permanently deletes the signed-in user's account and everything saved for it: search embeddings, hashes, "
        "file names, synced tags, search counts, reset codes and every login session. **This cannot be undone.**\n\n"
        "All devices are signed out. The same email can be used to register again.\n\n"
        "The current password is required in the request body."
    ),
    response_description="The account was deleted. No body.",
    responses={
        400: {
            "description": "Wrong password. Nothing was deleted.",
            "content": {"application/json": {"example": {"detail": "Password is incorrect"}}},
        },
        429: {"description": "Too many wrong passwords. Try again later."},
        401: {"description": "Missing, invalid or expired access token, or the account is already deleted."},
        409: {
            "description": "Photos are still uploading. Try again shortly.",
            "content": {"application/json": {"example": {
                "detail": "Photos are still uploading. Try again in a moment."
            }}},
        },
        503: {
            "description": "The data could not be deleted, so the account was kept. Try again.",
            "content": {"application/json": {"example": {
                "detail": "Couldn't delete your data. Please try again."
            }}},
        },
    },
)
def delete_account(
    data: DeleteAccountRequest,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    # Same per-account throttle as login and change-password: a stolen access token must not allow endless guessing
    reject_if_blocked(login_failures, current_user.email)

    # 400, not 401: the Android client would treat 401 as "token expired"
    if not verify_password(data.password, current_user.password_hash):
        count_attempt(login_failures, current_user.email)
        raise HTTPException(status_code=400, detail="Password is incorrect")

    login_failures.reset(current_user.email)

    delete_vectors_or_fail(current_user.id)

    # Deleted one by one: SQLite doesn't apply ON DELETE CASCADE unless it is switched on
    for model in (ImageTag, SearchUsage, PasswordResetCode, EmailVerificationCode, RefreshToken):
        db.query(model).filter(model.user_id == current_user.id).delete(synchronize_session=False)
    db.query(User).filter(User.id == current_user.id).delete(synchronize_session=False)
    db.commit()


FORGOT_PASSWORD_MESSAGE = (
    "If an account exists for that email, a reset code has been sent."
)


def _as_utc(value: datetime) -> datetime:
    # SQLite returns naive datetimes even for DateTime(timezone=True).
    if value.tzinfo is None:
        return value.replace(tzinfo=timezone.utc)
    return value


def _invalid_code() -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_400_BAD_REQUEST,
        detail="Invalid or expired code",
    )


@router.post("/forgot-password", response_model=DetailResponse)
def forgot_password(
    data: ForgotPasswordRequest,
    background_tasks: BackgroundTasks,
    request: Request,
    db: Session = Depends(get_db),
):
    ip = client_ip(request)
    reject_if_blocked(forgot_attempts, ip)
    count_attempt(forgot_attempts, ip)

    response = DetailResponse(detail=FORGOT_PASSWORD_MESSAGE)

    email = str(data.email).strip().lower()
    user = db.query(User).filter(User.email == email).first()

    if user is None:
        return response

    now = datetime.now(timezone.utc)

    latest = (
        db.query(PasswordResetCode)
        .filter(PasswordResetCode.user_id == user.id)
        .order_by(PasswordResetCode.created_at.desc())
        .first()
    )

    # Throttle resends (stops email bombing).
    if latest is not None:
        age = (now - _as_utc(latest.created_at)).total_seconds()
        if age < settings.PASSWORD_RESET_RESEND_COOLDOWN_SECONDS:
            return response

    # Only the newest code is valid.
    db.query(PasswordResetCode).filter(
        PasswordResetCode.user_id == user.id,
        PasswordResetCode.used.is_(False),
    ).update({"used": True})

    code = generate_reset_code()

    db.add(
        PasswordResetCode(
            user_id=user.id,
            code_hash=hash_reset_code(user.id, code),
            expires_at=now + timedelta(
                minutes=settings.PASSWORD_RESET_CODE_EXPIRE_MINUTES
            ),
        )
    )
    db.commit()

    background_tasks.add_task(send_password_reset_email, user.email, code)

    return response


@router.post("/verify-reset-code", response_model=VerifyResetCodeResponse)
def verify_reset_code(
    data: VerifyResetCodeRequest,
    request: Request,
    db: Session = Depends(get_db),
):
    email = str(data.email).strip().lower()
    verify_key = f"{email}|{client_ip(request)}"
    reject_if_blocked(verify_attempts, verify_key)
    reject_if_blocked(verify_attempts_by_email, email)
    count_attempt(verify_attempts, verify_key)
    count_attempt(verify_attempts_by_email, email)

    user = db.query(User).filter(User.email == email).first()

    if user is None:
        raise _invalid_code()

    record = (
        db.query(PasswordResetCode)
        .filter(
            PasswordResetCode.user_id == user.id,
            PasswordResetCode.used.is_(False),
        )
        .order_by(PasswordResetCode.created_at.desc())
        .with_for_update()
        .first()
    )

    if record is None:
        raise _invalid_code()

    if _as_utc(record.expires_at) <= datetime.now(timezone.utc):
        record.used = True
        db.commit()
        raise _invalid_code()

    # Count the attempt before checking, so a wrong guess is always recorded. Counted IN THE DATABASE
    # (attempts = attempts + 1): reading the number, adding one in Python and writing it back loses attempts when
    # many requests arrive together (SQLite ignores FOR UPDATE), which would let a guesser exceed the limit.
    db.execute(
        update(PasswordResetCode)
        .where(PasswordResetCode.id == record.id)
        .values(attempts=PasswordResetCode.attempts + 1)
        .execution_options(synchronize_session=False)
    )
    db.refresh(record)

    if record.attempts > settings.PASSWORD_RESET_MAX_ATTEMPTS:
        record.used = True
        db.commit()
        raise _invalid_code()

    if not hmac.compare_digest(
        record.code_hash,
        hash_reset_code(user.id, data.code),
    ):
        db.commit()
        raise _invalid_code()

    record.used = True
    db.commit()

    return VerifyResetCodeResponse(
        reset_token=create_password_reset_token(user.id, user.password_hash)
    )


@router.post("/reset-password", response_model=DetailResponse)
def reset_password(
    data: ResetPasswordRequest,
    db: Session = Depends(get_db),
):
    invalid = HTTPException(
        status_code=status.HTTP_400_BAD_REQUEST,
        detail="Reset link expired. Please request a new code.",
    )

    try:
        payload = jwt.decode(
            data.reset_token,
            settings.SECRET_KEY,
            algorithms=[settings.ALGORITHM],
            options={"require": ["sub", "exp", "jti", "type", "pwf"]},
        )
    except InvalidTokenError:
        raise invalid

    if payload.get("type") != "password_reset":
        raise invalid

    user_id = payload.get("sub")

    if not isinstance(user_id, str) or not user_id:
        raise invalid

    user = db.query(User).filter(User.id == user_id).first()

    if user is None:
        raise invalid

    # The token is only valid while the password it was issued for is unchanged,
    # which makes it single use.
    if not hmac.compare_digest(
        str(payload.get("pwf")),
        password_fingerprint(user.password_hash),
    ):
        raise invalid

    user.password_hash = hash_password(data.new_password)
    # The reset code went to this address, which proves it is theirs
    user.email_verified = True

    # Sign out every device: a reset usually means the old password leaked.
    db.query(RefreshToken).filter(
        RefreshToken.user_id == user.id,
        RefreshToken.revoked.is_(False),
    ).update({"revoked": True})

    db.query(PasswordResetCode).filter(
        PasswordResetCode.user_id == user.id,
        PasswordResetCode.used.is_(False),
    ).update({"used": True})

    db.commit()

    return DetailResponse(detail="Password updated. Please sign in.")


@router.post("/change-password", response_model=TokenUserResponse)
def change_password(
    data: ChangePasswordRequest,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    user = db.get(User, current_user.id)
    if user is None:
        raise HTTPException(status_code=401, detail="Invalid or expired access token")

    # Same per-account throttle as login: a stolen access token must not become
    # an unlimited password-guessing oracle.
    reject_if_blocked(login_failures, user.email)

    # 400, not 401: the Android client may treat 401 as "token expired" and try to refresh.
    if not verify_password(data.current_password, user.password_hash):
        count_attempt(login_failures, user.email)
        raise HTTPException(status_code=400, detail="Current password is incorrect")

    login_failures.reset(user.email)

    if verify_password(data.new_password, user.password_hash):
        raise HTTPException(
            status_code=400,
            detail="New password must be different from the current one",
        )

    user.password_hash = hash_password(data.new_password)

    # Sign out every device, then give THIS device a fresh session.
    db.query(RefreshToken).filter(
        RefreshToken.user_id == user.id,
        RefreshToken.revoked.is_(False),
    ).update({"revoked": True})

    tokens = issue_token_pair(user, db)
    db.commit()
    return tokens