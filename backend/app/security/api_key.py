"""API key verification — app write key vs server-only admin key."""

from __future__ import annotations

import hmac
import secrets

from fastapi import Header, HTTPException, status

from app.config import Settings, get_settings


def _extract_bearer(authorization: str | None) -> str | None:
    if not authorization:
        return None
    scheme, _, token = authorization.strip().partition(" ")
    if scheme.lower() != "bearer" or not token.strip():
        return None
    return token.strip()


def _provided_key(
    *,
    api_key_header: str | None,
    authorization: str | None,
) -> str | None:
    provided = (api_key_header or "").strip() or _extract_bearer(authorization)
    return provided or None


def verify_api_key(
    *,
    api_key_header: str | None,
    authorization: str | None,
    settings: Settings | None = None,
) -> bool:
    """Return True if the shared app write key (API_KEY) was presented."""
    settings = settings or get_settings()
    expected = (settings.api_key or "").strip()
    if not expected or settings.is_placeholder_secret(expected):
        return False

    provided = _provided_key(
        api_key_header=api_key_header, authorization=authorization
    )
    if not provided:
        return False
    return hmac.compare_digest(provided, expected)


def verify_admin_api_key(
    *,
    api_key_header: str | None,
    authorization: str | None,
    settings: Settings | None = None,
) -> bool:
    """Return True if the server-only ADMIN_API_KEY was presented.

    ADMIN_API_KEY must differ from API_KEY. Never ship ADMIN_API_KEY in the mobile app.
    """
    settings = settings or get_settings()
    expected = (settings.admin_api_key or "").strip()
    if not expected or settings.is_placeholder_secret(expected):
        return False
    # Refuse if admin key accidentally equals the public app key
    app_key = (settings.api_key or "").strip()
    if app_key and hmac.compare_digest(expected, app_key):
        return False

    provided = _provided_key(
        api_key_header=api_key_header, authorization=authorization
    )
    if not provided:
        return False
    return hmac.compare_digest(provided, expected)


def require_write_auth(
    *,
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
    authorization: str | None = Header(default=None),
    settings: Settings | None = None,
) -> None:
    """Require app API key (or admin key) when write auth is enabled."""
    settings = settings or get_settings()
    if not settings.require_write_auth:
        return

    expected = (settings.api_key or "").strip()
    if not expected or settings.is_placeholder_secret(expected):
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail=(
                "Write auth is enabled but API_KEY is not configured. "
                "Set a strong API_KEY in .env."
            ),
        )

    if verify_api_key(
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
    ) or verify_admin_api_key(
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
    ):
        return

    raise HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Invalid or missing API key. Send X-API-Key or Authorization: Bearer.",
        headers={"WWW-Authenticate": "Bearer"},
    )


def generate_api_key() -> str:
    return secrets.token_urlsafe(32)
