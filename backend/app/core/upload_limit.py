"""Refuses absurdly large uploads before the body is read.

FastAPI reads and stores the WHOLE multipart body before the route runs, so the per-file limit inside the route only
applies after everything has been received. This looks at the Content-Length header first.
"""
from starlette.responses import JSONResponse


class UploadSizeLimitMiddleware:
    def __init__(self, app, max_bytes: int, path: str = "/images/upload"):
        self.app = app
        self.max_bytes = max_bytes
        self.path = path

    async def __call__(self, scope, receive, send):
        if scope["type"] == "http" and scope["method"] == "POST" and scope["path"] == self.path:
            length = dict(scope["headers"]).get(b"content-length")
            if length is not None and length.isdigit() and int(length) > self.max_bytes:
                response = JSONResponse(
                    {"detail": "The upload is too large."},
                    status_code=413,
                )
                await response(scope, receive, send)
                return
        await self.app(scope, receive, send)