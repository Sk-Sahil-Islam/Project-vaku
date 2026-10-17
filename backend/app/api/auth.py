
from datetime import timedelta

import jwt

from fastapi import APIRouter, Depends, HTTPException, status
from jwt.exceptions import InvalidTokenError
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.core.config import settings
from app.core.security import (
    hash_password,
    verify_password,
    create_access_token,
    create_refresh_token,
    hash_refresh_token,
)
from app.db.database import get_db
from app.models.user import User
from app.models.refresh_token import RefreshToken
from app.schemas.auth import (
    RegisterRequest,
    LoginRequest,
    TokenResponse,
    RefreshRequest,
    TokenUserResponse,
    UserResponse,
)


router = APIRouter(prefix="/auth", tags=["Authentication"])


def issue_token_pair(
    user: User,
    db: Session,
) -> TokenUserResponse:
    access_token = create_access_token(user.id)
    refresh_token = create_refresh_token(user.id)

    db.add(
        RefreshToken(
            user_id=user.id,
            token_hash=hash_refresh_token(refresh_token),
        )
    )

    return TokenUserResponse(
        tokens=TokenResponse(
            access_token=access_token,
            refresh_token=refresh_token
        ),
        user=UserResponse(
            id=user.id,
            username=user.username,
        ),
    )


@router.post(
    "/register",
    response_model=TokenUserResponse,
    status_code=status.HTTP_201_CREATED,
)
def register(
    data: RegisterRequest,
    db: Session = Depends(get_db),
):
    username = data.username.strip()

    if len(username) < 3:
        raise HTTPException(
            status_code=422,
            detail="Username must contain at least 3 non-space characters",
        )

    existing_user = db.query(User).filter(
        User.username == username
    ).first()

    if existing_user:
        raise HTTPException(
            status_code=409,
            detail="Username already exists",
        )

    user = User(
        username=username,
        password_hash=hash_password(data.password),
    )

    try:
        db.add(user)
        db.flush()

        tokens = issue_token_pair(user, db)
        db.commit()

        return tokens

    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=409,
            detail="Username already exists",
        )
    


@router.post("/login", response_model=TokenUserResponse)
def login(
    data: LoginRequest,
    db: Session = Depends(get_db),
):
    user = db.query(User).filter(
        User.username == data.username.strip()
    ).first()

    if user is None or not verify_password(
        data.password,
        user.password_hash if user else hash_password(
            "dummy-password-for-timing"
        ),
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Incorrect username or password",
        )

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

    stored_token = db.query(RefreshToken).filter(
        RefreshToken.token_hash == token_hash,
        RefreshToken.user_id == user_id,
        RefreshToken.revoked.is_(False),
    ).with_for_update().first()

    if stored_token is None:
        raise invalid_token

    user = db.query(User).filter(User.id == user_id).first()

    if user is None:
        raise invalid_token

    # Rotate: invalidate the old refresh token.
    stored_token.revoked = True

    # Issue and store a replacement token pair.
    tokens = issue_token_pair(user, db)
    db.commit()

    return tokens
    

@router.post("/logout", status_code=status.HTTP_204_NO_CONTENT)
def logout(
    data: RefreshRequest,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    # Only revoke a refresh token belonging to this user.
    token_hash = hash_refresh_token(data.refresh_token)
    print(data)

    stored_token = db.query(RefreshToken).filter(
        RefreshToken.token_hash == token_hash,
        RefreshToken.user_id == current_user.id,
        RefreshToken.revoked.is_(False),
    ).first()

    if stored_token is not None:
        stored_token.revoked = True
        db.commit()

    return None


@router.get("/me", response_model=UserResponse)
def get_me(
    current_user: User = Depends(get_current_user),
):
    return current_user
