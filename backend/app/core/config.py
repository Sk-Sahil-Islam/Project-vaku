from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    SECRET_KEY: str
    ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 120
    REFRESH_TOKEN_EXPIRE_DAYS: int = 10
    DATABASE_URL: str = "sqlite:///./auth.db"

    QDRANT_URL: str
    QDRANT_API_KEY: str
    QDRANT_COLLECTION: str = "gallery_images"

    PASSWORD_RESET_CODE_EXPIRE_MINUTES: int = 10
    PASSWORD_RESET_TOKEN_EXPIRE_MINUTES: int = 10
    PASSWORD_RESET_MAX_ATTEMPTS: int = 5
    PASSWORD_RESET_RESEND_COOLDOWN_SECONDS: int = 60

    # Refresh-token rotation: the server rotates the token on every refresh. If the answer never reaches the phone
    # (flaky network), the phone retries with the OLD token. A token that was rotated at most this many seconds ago
    # is therefore accepted once more (it gets a fresh token, nothing is revoked). 0 = strict: any replay kills the
    # whole login family.
    REFRESH_REUSE_GRACE_SECONDS: int = 60

    # POST /images/search only returns photos whose CLIP similarity is at least this. Without it every query returns
    # `limit` photos, even for nonsense. Starting point for clip-vit-base-patch32; tune it with the `score` that the
    # search response already contains (0 or less = no cutoff).
    SEARCH_MIN_SCORE: float = 0.2

    # Throttling of login, register and the password-reset routes (in memory, per server process).
    RATE_LIMIT_ENABLED: bool = True
    # Set to true only behind a proxy you control: the client IP is then taken from X-Forwarded-For.
    TRUST_PROXY_HEADERS: bool = False

    SMTP_HOST: str = "smtp.gmail.com"
    SMTP_PORT: int = 587
    SMTP_USERNAME: str = "grgnld3970@gmail.com"
    SMTP_PASSWORD: str = "cjicggvscqdiiolr"
    SMTP_FROM: str = "grgnld3970@gmail.com"
    
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()