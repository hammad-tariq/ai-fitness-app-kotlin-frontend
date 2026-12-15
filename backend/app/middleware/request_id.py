"""Per-request correlation id: request.state.request_id + X-Request-Id header + logs."""

from __future__ import annotations

import logging
import uuid
from contextvars import ContextVar

from starlette.middleware.base import BaseHTTPMiddleware
from starlette.requests import Request
from starlette.responses import Response

REQUEST_ID_HEADER = "X-Request-Id"
LOG_FORMAT = "%(asctime)s [%(levelname)s] [%(request_id)s] %(name)s: %(message)s"

_request_id_ctx: ContextVar[str] = ContextVar("request_id", default="-")


def get_request_id() -> str:
    return _request_id_ctx.get()


def install_log_record_factory() -> None:
    """Make every LogRecord carry ``request_id`` so LOG_FORMAT never KeyErrors."""
    previous = logging.getLogRecordFactory()
    if getattr(previous, "_has_request_id", False):
        return

    def factory(*args, **kwargs):
        record = previous(*args, **kwargs)
        record.request_id = _request_id_ctx.get()
        return record

    factory._has_request_id = True  # type: ignore[attr-defined]
    logging.setLogRecordFactory(factory)


class RequestIdMiddleware(BaseHTTPMiddleware):
    """Always generate a server-side uuid4 (client-supplied ids are ignored)."""

    async def dispatch(self, request: Request, call_next) -> Response:
        rid = uuid.uuid4().hex
        request.state.request_id = rid
        token = _request_id_ctx.set(rid)
        try:
            response = await call_next(request)
        finally:
            _request_id_ctx.reset(token)
        response.headers[REQUEST_ID_HEADER] = rid
        return response
