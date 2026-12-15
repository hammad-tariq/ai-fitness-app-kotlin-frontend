"""In-process IP rate limiter with bounded memory (single-worker safe).

For multi-worker / multi-host deployments, put Redis or Nginx in front —
this limiter is intentionally simple and documents that limitation.
"""

from __future__ import annotations

import time
from collections import defaultdict, deque
from threading import Lock

from fastapi import HTTPException, Request, status

from app.config import Settings

_buckets: dict[str, deque[float]] = defaultdict(deque)
_lock = Lock()
_MAX_KEYS = 10_000


def parse_rate_limit(spec: str) -> tuple[int, float]:
    """Parse '20/minute' → (20, 60.0 seconds)."""
    count_str, _, period = spec.strip().lower().partition("/")
    count = int(count_str)
    seconds = {
        "second": 1.0,
        "seconds": 1.0,
        "minute": 60.0,
        "minutes": 60.0,
        "hour": 3600.0,
        "hours": 3600.0,
        "day": 86400.0,
        "days": 86400.0,
    }.get(period, 60.0)
    return count, seconds


def _client_key(request: Request, extra: str | None = None) -> str:
    host = request.client.host if request.client else "unknown"
    if extra:
        return f"{host}:{extra}"
    return host


def _evict_if_needed(now: float, window: float) -> None:
    """Drop empty/stale buckets and cap unique key count (FIFO eviction)."""
    if len(_buckets) <= _MAX_KEYS:
        return
    # Prefer removing empty / fully expired buckets first
    stale: list[str] = []
    for key, bucket in _buckets.items():
        while bucket and now - bucket[0] > window:
            bucket.popleft()
        if not bucket:
            stale.append(key)
    for key in stale:
        _buckets.pop(key, None)
    # Hard cap: drop oldest-looking keys until under limit
    while len(_buckets) > _MAX_KEYS:
        _buckets.pop(next(iter(_buckets)), None)


def enforce_rate_limit(
    request: Request,
    settings: Settings,
    *,
    limit_spec: str | None = None,
    scope: str | None = None,
    client_id: str | None = None,
) -> None:
    """IP (+ optional scope) rate limit. When client_id is set, also cap per client."""
    spec = limit_spec or settings.rate_limit
    limit_count, window = parse_rate_limit(spec)
    keys = [_client_key(request, scope)]
    cid = (client_id or "").strip()
    if cid:
        keys.append(f"cid:{cid}:{scope or 'global'}")
    now = time.monotonic()
    with _lock:
        _evict_if_needed(now, window)
        for key in keys:
            bucket = _buckets[key]
            while bucket and now - bucket[0] > window:
                bucket.popleft()
            if len(bucket) >= limit_count:
                raise HTTPException(
                    status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                    detail=f"Rate limit exceeded ({spec}).",
                )
        for key in keys:
            _buckets[key].append(now)
