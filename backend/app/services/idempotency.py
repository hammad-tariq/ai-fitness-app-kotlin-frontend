"""Generic Idempotency-Key cache (SQLite + Postgres).

Tenant isolation: every lookup and store is keyed by (scope, client_id, idem_key).
A cached body is NEVER returned to a different ``client_id`` even if the raw
Idempotency-Key string collides.
"""

from __future__ import annotations

import logging
from datetime import datetime, timedelta, timezone
from typing import Any
from uuid import UUID

from pydantic import BaseModel
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import IdempotencyRecord

logger = logging.getLogger(__name__)


class IdempotencyConflictError(ValueError):
    """Idempotency-Key is already bound to a different tenant (legacy unique index).

    Mapped to HTTP 409 by an app-level exception handler.
    """


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def normalize_client_id(client_id: UUID | str | None) -> str:
    """None / blank → "" (anonymous tenant); otherwise the canonical string."""
    if client_id is None:
        return ""
    return str(client_id).strip()[:36]


def get_cached_response(
    db: Session,
    *,
    scope: str,
    idem_key: str,
    model: type[BaseModel],
    client_id: UUID | str | None = None,
) -> BaseModel | None:
    cid = normalize_client_id(client_id)
    row = (
        db.query(IdempotencyRecord)
        .filter(
            IdempotencyRecord.scope == scope,
            IdempotencyRecord.client_id == cid,
            IdempotencyRecord.idem_key == idem_key[:128],
            IdempotencyRecord.expires_at > _utcnow(),
        )
        .first()
    )
    if row is None:
        return None
    return model.model_validate(row.response_json)


def _find_row(
    db: Session, *, scope: str, client_id: str, idem_key: str
) -> IdempotencyRecord | None:
    return (
        db.query(IdempotencyRecord)
        .filter(
            IdempotencyRecord.scope == scope,
            IdempotencyRecord.client_id == client_id,
            IdempotencyRecord.idem_key == idem_key,
        )
        .first()
    )


def store_cached_response(
    db: Session,
    *,
    scope: str,
    idem_key: str,
    client_id: UUID | str | None,
    response: BaseModel,
    ttl_hours: int,
    status_code: int = 201,
    settings: Settings | None = None,
) -> None:
    _ = settings or get_settings()
    cid = normalize_client_id(client_id)
    key = idem_key[:128]
    expires = _utcnow() + timedelta(hours=max(1, ttl_hours))
    db.query(IdempotencyRecord).filter(IdempotencyRecord.expires_at <= _utcnow()).delete(
        synchronize_session=False
    )
    payload: dict[str, Any] = response.model_dump(mode="json")

    def _apply(row: IdempotencyRecord) -> None:
        row.response_json = payload
        row.status_code = status_code
        row.expires_at = expires

    existing = _find_row(db, scope=scope, client_id=cid, idem_key=key)
    if existing is not None:
        _apply(existing)
    else:
        db.add(
            IdempotencyRecord(
                scope=scope,
                idem_key=key,
                client_id=cid,
                status_code=status_code,
                response_json=payload,
                expires_at=expires,
            )
        )
    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        # Race with a concurrent retry of the same tenant → update their row.
        same = _find_row(db, scope=scope, client_id=cid, idem_key=key)
        if same is not None:
            _apply(same)
            db.commit()
            return
        # Otherwise another tenant owns scope+key (legacy (scope, idem_key) unique
        # index): never overwrite or leak their body.
        foreign = (
            db.query(IdempotencyRecord.id)
            .filter(IdempotencyRecord.scope == scope, IdempotencyRecord.idem_key == key)
            .first()
        )
        if foreign is not None:
            logger.warning("Idempotency key collision across tenants scope=%s", scope)
            raise IdempotencyConflictError(
                "Idempotency-Key is already in use by another client."
            ) from exc
        raise
