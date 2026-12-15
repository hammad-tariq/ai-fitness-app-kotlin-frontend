"""Ownership checks — matching X-Client-Id, or server-only ADMIN_API_KEY."""

from __future__ import annotations

from uuid import UUID

from fastapi import HTTPException, status

from app.config import Settings
from app.database.entities import Workout
from app.security.api_key import verify_admin_api_key


def assert_client_owner(
    owner_client_id: str | None,
    *,
    client_id: UUID | str | None,
    api_key_header: str | None,
    authorization: str | None,
    settings: Settings,
    resource: str = "resource",
) -> None:
    """Allow access if ADMIN_API_KEY is valid, or X-Client-Id matches owner.

    The shared mobile API_KEY alone does NOT bypass ownership (prevents IDOR
    when the app key is extracted from a client binary).
    """
    if verify_admin_api_key(
        api_key_header=api_key_header,
        authorization=authorization,
        settings=settings,
    ):
        return

    if not settings.allow_client_ownership:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=(
                f"Admin API key or matching X-Client-Id required "
                f"to access this {resource}."
            ),
            headers={"WWW-Authenticate": "Bearer"},
        )

    owner = (owner_client_id or "").strip()
    if not owner:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=f"This {resource} has no owner; admin API key required.",
        )

    provided = str(client_id).strip() if client_id is not None else ""
    if not provided or provided != owner:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail=(
                f"Not allowed to access this {resource}. "
                "Send matching X-Client-Id (or ADMIN_API_KEY)."
            ),
        )


def assert_workout_owner(
    workout: Workout,
    *,
    client_id: UUID | str | None,
    api_key_header: str | None,
    authorization: str | None,
    settings: Settings,
) -> None:
    """Allow update/delete if admin key or X-Client-Id matches owner."""
    assert_client_owner(
        workout.client_id,
        client_id=client_id,
        api_key_header=api_key_header,
        authorization=authorization,
        settings=settings,
        resource="workout",
    )
