"""Nutrition calculation, history, and daily goal prefs."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.nutrition import (
    HistoryItem,
    NutritionCalculateRequest,
    NutritionCalculateResponse,
)
from app.schemas.nutrition_prefs import NutritionPrefsOut, NutritionPrefsUpdateRequest
from app.security.api_key import require_write_auth, verify_admin_api_key
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.nutrition_prefs_service import resolve_goals, upsert_prefs
from app.services.nutrition_service import calculate_nutrition, list_history

logger = logging.getLogger(__name__)
router = APIRouter(tags=["nutrition"])


def _rate(request: Request, settings: Settings) -> None:
    enforce_rate_limit(
        request, settings, limit_spec=settings.nutrition_rate_limit, scope="nutrition"
    )


@router.post("/api/nutrition/calculate", response_model=NutritionCalculateResponse)
def api_calculate_nutrition(
    request: Request,
    body: NutritionCalculateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> NutritionCalculateResponse:
    _rate(request, settings)
    try:
        return calculate_nutrition(
            db, body, enable_history=settings.enable_history
        )
    except ValueError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc


@router.get("/api/nutrition/history", response_model=list[HistoryItem])
def api_nutrition_history(
    request: Request,
    limit: int = Query(50, ge=1, le=200),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
) -> list[HistoryItem]:
    """Global prediction history — admin-only (not a per-user mobile feed)."""
    _rate(request, settings)
    if not verify_admin_api_key(
        api_key_header=x_api_key, authorization=authorization, settings=settings
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Admin API key required to list global nutrition history.",
            headers={"WWW-Authenticate": "Bearer"},
        )
    if not settings.enable_history:
        raise HTTPException(status_code=404, detail="History is disabled.")
    return list_history(db, limit=limit)


@router.get(
    "/api/nutrition/prefs",
    response_model=NutritionPrefsOut,
    summary="Daily calorie / macro goals (prefs → assessment → defaults)",
)
def get_nutrition_prefs(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> NutritionPrefsOut:
    _rate(request, settings)
    assert_client_owner(
        str(client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="nutrition prefs",
    )
    return resolve_goals(db, client_id, settings=settings)


@router.put(
    "/api/nutrition/prefs",
    response_model=NutritionPrefsOut,
    summary="Save daily calorie / macro goals for the Nutrition top card",
)
def put_nutrition_prefs(
    request: Request,
    payload: NutritionPrefsUpdateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> NutritionPrefsOut:
    _rate(request, settings)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    assert_client_owner(
        str(payload.client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="nutrition prefs",
    )
    try:
        return upsert_prefs(db, payload)
    except Exception:
        logger.exception("Failed to save nutrition prefs")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save nutrition goals. Please try again.",
        ) from None
