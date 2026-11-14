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

# Make `import app...` work when pytest is run from backend/ or tests/.
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import pytest  # noqa: E402
from fastapi import FastAPI  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402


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