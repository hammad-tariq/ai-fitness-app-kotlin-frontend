"""Calendar-day helpers.

Daily boundaries (weight / sleep / water / food-scan / AI-coach quotas) are computed
in **UTC by default**. Clients may send an optional IANA zone (e.g. ``X-Timezone:
Asia/Karachi``) so "today" matches the user's local calendar day; invalid or unknown
names silently fall back to UTC (never raise to the client).
"""

from __future__ import annotations

from datetime import date, datetime, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError


def resolve_tz(tz_name: str | None):
    """Return a tzinfo for ``tz_name`` or UTC when missing/invalid."""
    name = (tz_name or "").strip()
    if not name or len(name) > 64:
        return timezone.utc
    try:
        return ZoneInfo(name)
    except (ZoneInfoNotFoundError, ValueError, OSError):
        return timezone.utc


def calendar_date_for(dt: datetime | None = None, tz_name: str | None = None) -> date:
    """Calendar date of ``dt`` (default: now) in ``tz_name`` (default: UTC).

    Naive datetimes are treated as UTC.
    """
    if dt is None:
        dt = datetime.now(timezone.utc)
    elif dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(resolve_tz(tz_name)).date()
