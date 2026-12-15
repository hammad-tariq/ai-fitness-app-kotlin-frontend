"""Shared access helpers for private client-owned resources."""

from __future__ import annotations

from uuid import UUID

from fastapi import Request

from app.config import Settings
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit


def require_private_write(
    *,
    owner_client_id: UUID | str,
    x_client_id: UUID | None,
    x_api_key: str | None,
    authorization: str | None,
    settings: Settings,
    resource: str,
) -> None:
    """App/admin write key + ownership bind (X-Client-Id must match body client_id)."""
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    assert_client_owner(
        str(owner_client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource=resource,
    )


def rate_for_client(
    request: Request,
    settings: Settings,
    *,
    limit_spec: str,
    scope: str,
    client_id: UUID | str | None = None,
) -> None:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=limit_spec,
        scope=scope,
        client_id=str(client_id) if client_id is not None else None,
    )
