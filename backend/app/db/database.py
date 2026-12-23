from sqlalchemy import create_engine, event
from sqlalchemy.orm import DeclarativeBase, sessionmaker

from app.core.config import settings


def _normalize_database_url(url: str) -> str:
    """Neon hands out "postgresql://..." (older tools say "postgres://..."), which SQLAlchemy would pass to
    psycopg2. This project uses psycopg 3, so rewrite the scheme."""
    if url.startswith("postgres://"):
        url = "postgresql://" + url[len("postgres://"):]
    if url.startswith("postgresql://"):
        url = "postgresql+psycopg://" + url[len("postgresql://"):]
    return url


DATABASE_URL = _normalize_database_url(settings.DATABASE_URL)

is_sqlite = DATABASE_URL.startswith("sqlite")
is_postgres = DATABASE_URL.startswith("postgresql")

connect_args: dict = {}
engine_options: dict = {}

if is_sqlite:
    connect_args = {"check_same_thread": False}

elif is_postgres:
    engine_options = {
        # Neon scales idle databases to zero and drops their connections. Test a pooled connection before
        # using it, and retire old ones, so the first request after a quiet period doesn't fail.
        "pool_pre_ping": True,
        "pool_recycle": 300,
        "pool_size": 5,
        "max_overflow": 5,
    }
    connect_args = {
        # A database waking from idle can take a moment to accept the first connection.
        "connect_timeout": 15,
        # Neon's pooled endpoint (PgBouncer) shares server connections between clients, so don't rely on
        # server-side prepared statements. Costs next to nothing at this scale.
        "prepare_threshold": None,
    }


engine = create_engine(
    DATABASE_URL,
    connect_args=connect_args,
    **engine_options,
)

if is_sqlite:

    @event.listens_for(engine, "connect")
    def _enable_sqlite_foreign_keys(dbapi_connection, connection_record):
        # SQLite ignores FOREIGN KEY constraints (and ON DELETE CASCADE)
        # unless this is enabled on every new connection.
        cursor = dbapi_connection.cursor()
        cursor.execute("PRAGMA foreign_keys=ON")
        cursor.close()


SessionLocal = sessionmaker(
    bind=engine,
    autoflush=False,
    autocommit=False,
)


class Base(DeclarativeBase):
    pass


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()