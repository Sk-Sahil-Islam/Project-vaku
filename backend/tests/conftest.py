import os
import sys
import tempfile
from pathlib import Path

# Must run before any `app` module is imported, because app.core.config
# builds Settings() at import time. Real environment variables take
# priority over .env, so these tests never touch your real database/Qdrant.
_tmp_dir = tempfile.mkdtemp(prefix="vaku-tests-")
os.environ["SECRET_KEY"] = "test-secret-key-test-secret-key-0123456789"
os.environ["DATABASE_URL"] = f"sqlite:///{Path(_tmp_dir) / 'test.db'}"
os.environ["QDRANT_URL"] = "http://localhost:6333"  # never contacted here
os.environ["QDRANT_API_KEY"] = "unused"
# The strict behaviour is what most tests check; tests that need the grace window or the throttling switch them on.
os.environ["REFRESH_REUSE_GRACE_SECONDS"] = "0"
os.environ["RATE_LIMIT_ENABLED"] = "false"

# Make `import app...` work when pytest is run from backend/ or tests/.
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import pytest  # noqa: E402
from fastapi import FastAPI  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402


@pytest.fixture(autouse=True)
def _fresh_rate_limits():
    """The throttling counters live in memory for the whole test run: start every test from zero."""
    from app.core.rate_limit import reset_all

    reset_all()
    yield
    reset_all()


@pytest.fixture()
def client():
    from app.api.auth import router as auth_router
    from app.db.database import Base, engine

    # Importing the models registers their tables on Base.metadata.
    from app.models.user import User  # noqa: F401
    from app.models.refresh_token import RefreshToken  # noqa: F401
    from app.models.image_tag import ImageTag  # noqa: F401

    # Fresh, empty tables for every test.
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)

    # Only the auth router: avoids loading CLIP and connecting to Qdrant.
    app = FastAPI()
    app.include_router(auth_router)

    with TestClient(app) as test_client:
        yield test_client