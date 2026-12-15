"""Food scan API — analyze image + private meal logs (auth, caps, rate limits)."""

from __future__ import annotations

import asyncio
import logging
from typing import Annotated
from uuid import UUID

from fastapi import (
    APIRouter,
    Depends,
    File,
    Header,
    HTTPException,
    Query,
    Request,
    UploadFile,
    status,
)
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.food_scan import (
    FoodScanAnalyzeResponse,
    FoodScanBulkDeleteRequest,
    FoodScanBulkDeleteResponse,
    FoodScanLogCreateRequest,
    FoodScanLogDetailOut,
    FoodScanLogListResponse,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.food_scan_service import (
    FoodScanAnalyzeError,
    FoodScanModelUnavailableError,
    FoodScanNotFoundError,
    FoodScanQuotaExceededError,
    analyze_image,
    bulk_delete_logs,
    create_log,
    get_log,
    list_logs,
)
from app.services.food_classifier import get_classifier
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.image_utils import validate_and_load_image

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/food-scans", tags=["food-scans"])


def _rate(
    request: Request,
    settings: Settings,
    *,
    analyze: bool = False,
    client_id: UUID | str | None = None,
) -> None:
    spec = (
        settings.food_scan_analyze_rate_limit
        if analyze
        else settings.food_scan_rate_limit
    )
    scope = "food_scan_analyze" if analyze else "food_scan"
    enforce_rate_limit(
        request,
        settings,
        limit_spec=spec,
        scope=scope,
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
        resource="food scan data",
    )


@router.post(
    "/analyze",
    response_model=FoodScanAnalyzeResponse,
    summary="Analyze food image → meal draft (does not save to history)",
)
async def analyze_food_scan(
    request: Request,
    file: UploadFile = File(..., description="Food photo (JPG/PNG/WEBP)"),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> FoodScanAnalyzeResponse:
    # Per-IP AND per-client rate limit (X-Client-Id is the quota owner identity)
    _rate(request, settings, analyze=True, client_id=x_client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    if x_client_id is None:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="X-Client-Id header is required to analyze food images.",
        )
    if not get_classifier().is_loaded:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Food classifier is not available.",
        )
    try:
        image = await validate_and_load_image(file, settings)
        # CPU inference off the event loop
        return await asyncio.to_thread(analyze_image, db, image, settings=settings)
    except HTTPException:
        raise
    except FoodScanModelUnavailableError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Food classifier is not available.",
        ) from exc
    except FoodScanAnalyzeError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Food scan analyze failed")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not analyze image. Please try again.",
        ) from None


@router.post(
    "/logs",
    response_model=FoodScanLogDetailOut,
    status_code=status.HTTP_201_CREATED,
    summary="Add analyzed meal to food scan log",
)
def create_food_scan_log(
    request: Request,
    payload: FoodScanLogCreateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[str | None, Header(alias="Idempotency-Key")] = None,
) -> FoodScanLogDetailOut:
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
            scope="food_scan_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=FoodScanLogDetailOut,
        )
        if cached is not None:
            return cached  # type: ignore[return-value]
    try:
        result = create_log(db, payload, settings=settings)
    except FoodScanQuotaExceededError as exc:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to create food scan log")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save food scan log. Please try again.",
        ) from None
    if idempotency_key:
        store_cached_response(
            db,
            scope="food_scan_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            response=result,
            ttl_hours=settings.food_scan_idempotency_ttl_hours,
            status_code=201,
        )
    return result


@router.get(
    "/logs",
    response_model=FoodScanLogListResponse,
    summary="List food scan history (slim cards; empty = No Records Found)",
)
def list_food_scan_logs(
    request: Request,
    client_id: UUID = Query(...),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> FoodScanLogListResponse:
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


@router.get(
    "/logs/{log_id}",
    response_model=FoodScanLogDetailOut,
    summary="Get one food scan log (full macros + items)",
)
def get_food_scan_log(
    request: Request,
    log_id: int,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> FoodScanLogDetailOut:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return get_log(db, client_id=client_id, log_id=log_id)
    except FoodScanNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Food scan log not found"
        ) from exc


@router.delete(
    "/logs",
    response_model=FoodScanBulkDeleteResponse,
    summary="Bulk-delete food scan logs (select / select-all UI)",
)
def delete_food_scan_logs(
    request: Request,
    payload: FoodScanBulkDeleteRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> FoodScanBulkDeleteResponse:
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
        logger.exception("Failed to delete food scan logs")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not delete food scan logs. Please try again.",
        ) from None
