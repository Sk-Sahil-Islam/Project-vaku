from fastapi import FastAPI, Request
from fastapi.testclient import TestClient

from app.core.upload_limit import UploadSizeLimitMiddleware


def make_client():
    app = FastAPI()
    app.add_middleware(UploadSizeLimitMiddleware, max_bytes=1000)

    # The routes read the body, like the real upload route (which parses the whole multipart form)
    @app.post("/images/upload")
    async def upload(request: Request):
        body = await request.body()
        return {"ok": True, "bytes": len(body)}

    @app.post("/other")
    async def other(request: Request):
        await request.body()
        return {"ok": True}

    return TestClient(app)


def test_a_huge_upload_is_refused_before_it_is_read():
    resp = make_client().post("/images/upload", content=b"x" * 5000)
    assert resp.status_code == 413


def test_a_normal_upload_passes():
    assert make_client().post("/images/upload", content=b"x" * 500).status_code == 200


def test_other_routes_are_not_limited():
    assert make_client().post("/other", content=b"x" * 5000).status_code == 200


def test_a_chunked_upload_without_content_length_is_cut_off():
    def chunks():
        for _ in range(10):
            yield b"x" * 500          # 5000 bytes in total, sent with no Content-Length header

    resp = make_client().post("/images/upload", content=chunks())
    assert resp.status_code == 413


def test_a_small_chunked_upload_passes():
    def chunks():
        yield b"x" * 200
        yield b"x" * 200

    resp = make_client().post("/images/upload", content=chunks())
    assert resp.status_code == 200
    assert resp.json()["bytes"] == 400