"""Reject oversized requests early (Content-Length + chunked Transfer-Encoding)."""

from __future__ import annotations

from starlette.middleware.base import BaseHTTPMiddleware
from starlette.requests import Request
from starlette.responses import JSONResponse, Response

from app.config import get_settings

_MUTATING = {"POST", "PUT", "PATCH", "DELETE"}


class BodySizeLimitMiddleware(BaseHTTPMiddleware):
    async def dispatch(self, request: Request, call_next) -> Response:
        settings = get_settings()
        max_bytes = settings.max_request_body_bytes
        mb = max_bytes / (1024 * 1024)
        raw = request.headers.get("content-length")
        te = (request.headers.get("transfer-encoding") or "").lower()

        if request.method in _MUTATING and "chunked" in te and raw is None:
            # Without Content-Length, chunked bodies can bypass CL checks.
            return JSONResponse(
                status_code=411,
                content={
                    "detail": (
                        "Content-Length is required for chunked mutating requests "
                        f"(max {mb:g} MB)."
                    )
                },
            )

        if raw is not None:
            try:
                length = int(raw)
            except ValueError:
                return JSONResponse(
                    status_code=400,
                    content={"detail": "Invalid Content-Length header."},
                )
            if length > max_bytes:
                return JSONResponse(
                    status_code=413,
                    content={
                        "detail": f"Request body too large. Max is {mb:g} MB."
                    },
                )
        return await call_next(request)
