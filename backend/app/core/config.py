from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    SECRET_KEY: str
    ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 120
    REFRESH_TOKEN_EXPIRE_DAYS: int = 10
    DATABASE_URL: str = "sqlite:///./auth.db"

    QDRANT_URL: str
    QDRANT_API_KEY: str
    QDRANT_COLLECTION: str = "gallery_images_jina"

    # Hosted CLIP embeddings (https://jina.ai/embeddings). Left empty by default so the app and the tests can
    # import without a key; the first upload / search fails with a clear error if it is missing.
    JINA_API_KEY: str = ""
    JINA_API_URL: str = "https://api.jina.ai/v1/embeddings"
    JINA_MODEL: str = "jina-clip-v2"
    # jina-clip-v2 natively returns 1024 numbers; Matryoshka truncation to 512 keeps the Qdrant vector size
    # (and storage) as before at a very small quality cost. Changing this means a NEW Qdrant collection.
    EMBEDDING_DIMENSIONS: int = 512
    EMBEDDING_TIMEOUT_SECONDS: float = 30.0
    EMBEDDING_MAX_RETRIES: int = 3
    # Images per API request (an upload chunk is at most 16 files).
    EMBEDDING_BATCH_SIZE: int = 16

    PASSWORD_RESET_CODE_EXPIRE_MINUTES: int = 10
    PASSWORD_RESET_TOKEN_EXPIRE_MINUTES: int = 10
    PASSWORD_RESET_MAX_ATTEMPTS: int = 5
    PASSWORD_RESET_RESEND_COOLDOWN_SECONDS: int = 60

    # Email is sent through Brevo's HTTP API. The sender address must be verified in Brevo.
    # With no API key, codes are only written to the server log (development).
    BREVO_API_KEY: str = ""
    BREVO_SENDER_EMAIL: str = ""
    BREVO_SENDER_NAME: str = "Vaku"
    # Refresh-token rotation: the server rotates the token on every refresh. If the answer never reaches the phone
    # (flaky network), the phone retries with the OLD token. A token that was rotated at most this many seconds ago
    # is therefore accepted once more (it gets a fresh token, nothing is revoked). 0 = strict: any replay kills the
    # whole login family.
    REFRESH_REUSE_GRACE_SECONDS: int = 60

    # POST /images/search only returns photos whose CLIP similarity is at least this. Without it every query returns
    # `limit` photos, even for nonsense. Scores depend on the model: the old clip-vit-base-patch32 value is only a
    # starting point for jina-clip-v2, so tune it with the `score` that the search response already contains
    # (0 or less = no cutoff).
    SEARCH_MIN_SCORE: float = 0.2

    # Testing phase: Vaku searches (POST /images/search) each user can make per day. 0 = no limit.
    SEARCH_DAILY_LIMIT: int = 5
    # When the day rolls over. 330 = midnight India time (UTC+05:30); 0 = midnight UTC.
    SEARCH_LIMIT_UTC_OFFSET_MINUTES: int = 330

    # Throttling of login, register and the password-reset routes (in memory, per server process).
    RATE_LIMIT_ENABLED: bool = True
    # Set to true only behind a proxy you control: the client IP is then taken from X-Forwarded-For.
    TRUST_PROXY_HEADERS: bool = False

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()