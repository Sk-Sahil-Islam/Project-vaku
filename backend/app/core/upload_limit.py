"""Refuses absurdly large uploads before they are fully read.

FastAPI reads and stores the WHOLE multipart body before the route runs, so the per-file limit inside the route only
applies after everything has been received. Two checks happen here:

1. the Content-Length header, so an honest oversized request is refused without reading a byte;
2. the bytes that actually arrive, so a request that has no Content-Length (chunked transfer) or that lies about it is
   cut off as soon as it passes the limit.
"""
from starlette.responses import JSONResponse


class _TooLarge(Exception):
    pass


class UploadSizeLimitMiddleware:
    def __init__(self, app, max_bytes: int, path: str = "/images/upload"):
        self.app = app
        self.max_bytes = max_bytes
        self.path = path

    async def __call__(self, scope, receive, send):
        if not (scope["type"] == "http" and scope["method"] == "POST" and scope["path"] == self.path):
            await self.app(scope, receive, send)
            return

        too_large = JSONResponse({"detail": "The upload is too large."}, status_code=413)

        length = dict(scope["headers"]).get(b"content-length")
        if length is not None and length.isdigit() and int(length) > self.max_bytes:
            await too_large(scope, receive, send)
            return

        received = 0
        response_started = False

        async def limited_receive():
            nonlocal received
            message = await receive()
            if message["type"] == "http.request":
                received += len(message.get("body", b""))
                if received > self.max_bytes:
                    raise _TooLarge()
            return message

        async def tracking_send(message):
            nonlocal response_started
            if message["type"] == "http.response.start":
                response_started = True
            await send(message)

        try:
            await self.app(scope, limited_receive, tracking_send)
        except _TooLarge:
            if not response_started:
                await too_large(scope, receive, send)