"""Water tracker API — private per client (Figma Nutrition Water card)."""

from __future__ import annotations

import logging
from datetime import date
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.water import (
    WaterAdjustRequest,
    WaterDayOut,
    WaterIntakeSetRequest,
    WaterPrefsOut,
    WaterPrefsUpdateRequest,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.idempotency import get_cached_response, store_cached_response
from app.utils.timeutil import calendar_date_for
from app.services.water_service import (
    adjust_intake,
    get_day,
    get_or_default_prefs,
    set_intake,
    upsert_prefs,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/water", tags=["water"])


def _rate(
    request: Request, settings: Settings, *, client_id: UUID | str | None = None
) -> None:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.water_rate_limit,
        scope="water",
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
        resource="water data",
    )


@router.get(
    "/day",
    response_model=WaterDayOut,
    summary="Water card for a date (intake, goal, glasses)",
)
def water_day(
    request: Request,
    client_id: UUID = Query(...),
    log_date: date | None = Query(
        default=None,
        alias="date",
        description="Calendar day; defaults to today in X-Timezone (UTC if absent).",
    ),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    x_timezone: Annotated[str | None, Header(alias="X-Timezone")] = None,
) -> WaterDayOut:
    _rate(request, settings)
    if log_date is None:
        log_date = calendar_date_for(None, x_timezone)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_day(db, client_id=client_id, log_date=log_date, settings=settings)


@router.get(
    "/prefs",
    response_model=WaterPrefsOut,
    summary="Get water serving size, daily goal, notifications",
)
def get_water_prefs(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WaterPrefsOut:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_or_default_prefs(db, client_id, settings=settings)


@router.put(
    "/prefs",
    response_model=WaterPrefsOut,
    summary="Edit Water — serving, goal, notifications",
)
def put_water_prefs(
    request: Request,
    payload: WaterPrefsUpdateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WaterPrefsOut:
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
        return upsert_prefs(db, payload, settings=settings)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save water prefs")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save water preferences. Please try again.",
        ) from None


@router.post(
    "/adjust",
    response_model=WaterDayOut,
    summary="Increment / decrement water by servings (+ / - buttons)",
)
def post_water_adjust(
    request: Request,
    payload: WaterAdjustRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[
        str | None, Header(alias="Idempotency-Key")
    ] = None,
) -> WaterDayOut:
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
            scope="water_adjust",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=WaterDayOut,
        )
        if cached is not None:
            return cached  # type: ignore[return-value]
    try:
        result = adjust_intake(db, payload, settings=settings)
        if idempotency_key:
            store_cached_response(
                db,
                scope="water_adjust",
                idem_key=idempotency_key.strip()[:128],
                client_id=payload.client_id,
                response=result,
                ttl_hours=settings.water_idempotency_ttl_hours,
            )
        return result
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to adjust water intake")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not update water intake. Please try again.",
        ) from None


@router.put(
    "/intake",
    response_model=WaterDayOut,
    summary="Custom Water Intake — set absolute ml for the day",
)
def put_water_intake(
    request: Request,
    payload: WaterIntakeSetRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WaterDayOut:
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
        return set_intake(db, payload, settings=settings)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to set water intake")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not set water intake. Please try again.",
        ) from None
