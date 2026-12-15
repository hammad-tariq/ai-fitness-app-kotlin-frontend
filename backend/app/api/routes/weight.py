"""Weight progress API — private per client, auth + rate limits + caps."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, Response, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.weight import (
    WeightLogBulkDeleteRequest,
    WeightLogBulkDeleteResponse,
    WeightLogCreateRequest,
    WeightLogListResponse,
    WeightLogOut,
    WeightProgressResponse,
    WeightTargetOut,
    WeightTargetUpdateRequest,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.weight_service import (
    WeightQuotaExceededError,
    bulk_delete_logs,
    create_or_update_log,
    get_progress,
    list_logs,
    upsert_target,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/weight", tags=["weight"])


def _rate(
    request: Request, settings: Settings, *, client_id: UUID | str | None = None
) -> None:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.weight_rate_limit,
        scope="weight",
        client_id=str(client_id) if client_id else None,
    )


def _access(
    *,
    owner_client_id: UUID | str,
    x_client_id: UUID | None,
    x_api_key: str | None,
    authorization: str | None,
    settings: Settings,
) -> None:
    assert_client_owner(
        str(owner_client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="weight data",
    )


@router.get(
    "/progress",
    response_model=WeightProgressResponse,
    summary="Weight progress card (current, target, chart, recent logs)",
)
def get_weight_progress(
    request: Request,
    client_id: UUID = Query(..., description="Anonymous device UUID"),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WeightProgressResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_progress(db, client_id=client_id, settings=settings)


@router.get(
    "/logs",
    response_model=WeightLogListResponse,
    summary="List recent weight logs (paginated, newest first)",
)
def get_weight_logs(
    request: Request,
    client_id: UUID = Query(...),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WeightLogListResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return list_logs(
        db, client_id=client_id, limit=limit, offset=offset, settings=settings
    )


@router.post(
    "/logs",
    response_model=WeightLogOut,
    status_code=status.HTTP_201_CREATED,
    summary="Add or update today's daily weight log",
)
def post_weight_log(
    request: Request,
    payload: WeightLogCreateRequest,
    response: Response,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[str | None, Header(alias="Idempotency-Key")] = None,
    x_timezone: Annotated[str | None, Header(alias="X-Timezone")] = None,
) -> WeightLogOut:
    _rate(request, settings, client_id=payload.client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )

    if idempotency_key:
        cached = get_cached_response(
            db,
            scope="weight_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=WeightLogOut,
        )
        if cached is not None:
            cached_out = cached  # type: ignore[assignment]
            response.status_code = (
                status.HTTP_201_CREATED
                if getattr(cached_out, "created", True)
                else status.HTTP_200_OK
            )
            return cached_out  # type: ignore[return-value]

    try:
        result = create_or_update_log(
            db, payload, settings=settings, tz_name=x_timezone
        )
    except WeightQuotaExceededError as exc:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save weight log")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save weight log. Please try again.",
        ) from None

    if idempotency_key:
        store_cached_response(
            db,
            scope="weight_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            response=result,
            ttl_hours=settings.weight_idempotency_ttl_hours,
            status_code=201 if result.created else 200,
        )
    response.status_code = (
        status.HTTP_201_CREATED if result.created else status.HTTP_200_OK
    )
    return result


@router.delete(
    "/logs",
    response_model=WeightLogBulkDeleteResponse,
    summary="Bulk-delete weight logs owned by client_id",
)
def delete_weight_logs(
    request: Request,
    payload: WeightLogBulkDeleteRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WeightLogBulkDeleteResponse:
    _rate(request, settings, client_id=payload.client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return bulk_delete_logs(db, client_id=payload.client_id, ids=payload.ids)
    except Exception:
        logger.exception("Failed to delete weight logs")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not delete weight logs. Please try again.",
        ) from None


@router.put(
    "/target",
    response_model=WeightTargetOut,
    summary="Set or update target weight",
)
def put_weight_target(
    request: Request,
    payload: WeightTargetUpdateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WeightTargetOut:
    _rate(request, settings, client_id=payload.client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return upsert_target(db, payload)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save weight target")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save weight target. Please try again.",
        ) from None
