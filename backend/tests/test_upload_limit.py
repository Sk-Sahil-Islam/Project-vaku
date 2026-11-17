from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.core.upload_limit import UploadSizeLimitMiddleware


def make_client():
    app = FastAPI()
    app.add_middleware(UploadSizeLimitMiddleware, max_bytes=1000)

    @app.post("/images/upload")
    def upload():
        return {"ok": True}

    @app.post("/other")
    def other():
        return {"ok": True}

    return TestClient(app)


def test_a_huge_upload_is_refused_before_it_is_read():
    resp = make_client().post("/images/upload", content=b"x" * 5000)
    assert resp.status_code == 413


def test_a_normal_upload_passes():
    assert make_client().post("/images/upload", content=b"x" * 500).status_code == 200


def test_other_routes_are_not_limited():
    assert make_client().post("/other", content=b"x" * 5000).status_code == 200