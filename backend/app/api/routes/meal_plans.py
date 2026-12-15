"""Meal planner + recipes API — private plans, shared builtin catalog."""

from __future__ import annotations

import logging
from datetime import date
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.food_scan import MealType
from app.schemas.meal_plan import (
    MealPlanDayResponse,
    MealPlanEntryCreateRequest,
    MealPlanEntryFromScanRequest,
    MealPlanSlotOut,
    RecipeCreateRequest,
    RecipeDetailOut,
    RecipeListResponse,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.meal_plan_service import (
    MealPlanEntryNotFoundError,
    RecipeForbiddenError,
    RecipeNotFoundError,
    RecipeQuotaExceededError,
    add_plan_entry,
    add_plan_entry_from_scan,
    create_recipe,
    delete_plan_entry,
    delete_recipe,
    get_day_plan,
    get_recipe,
    list_recipes,
)

logger = logging.getLogger(__name__)
router = APIRouter(tags=["meal-plans"])


def _rate(
    request: Request, settings: Settings, *, client_id: UUID | str | None = None
) -> None:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.meal_plan_rate_limit,
        scope="meal_plan",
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
        resource="meal plan data",
    )


@router.get(
    "/api/meal-plans/day",
    response_model=MealPlanDayResponse,
    summary="Day planner (nutrition card + breakfast/lunch/snack/dinner slots)",
)
def meal_plan_day(
    request: Request,
    client_id: UUID = Query(...),
    plan_date: date = Query(..., alias="date"),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> MealPlanDayResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_day_plan(db, client_id=client_id, plan_date=plan_date)


@router.post(
    "/api/meal-plans/entries",
    response_model=MealPlanSlotOut,
    status_code=status.HTTP_201_CREATED,
    summary="Add recipe or custom meal into a day slot (upserts that slot)",
)
def create_meal_plan_entry(
    request: Request,
    payload: MealPlanEntryCreateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[str | None, Header(alias="Idempotency-Key")] = None,
) -> MealPlanSlotOut:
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
            scope="meal_plan_entry",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=MealPlanSlotOut,
        )
        if cached is not None:
            return cached  # type: ignore[return-value]
    try:
        result = add_plan_entry(db, payload)
    except RecipeNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Recipe not found"
        ) from exc
    except RecipeForbiddenError as exc:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN, detail="Not allowed to use this recipe"
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to add meal plan entry")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save meal plan entry. Please try again.",
        ) from None
    if idempotency_key:
        store_cached_response(
            db,
            scope="meal_plan_entry",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            response=result,
            ttl_hours=settings.meal_plan_idempotency_ttl_hours,
        )
    return result


@router.post(
    "/api/meal-plans/entries/from-scan",
    response_model=MealPlanSlotOut,
    status_code=status.HTTP_201_CREATED,
    summary="Add food-scan draft into a plan slot (Add to meal)",
)
def create_meal_plan_entry_from_scan(
    request: Request,
    payload: MealPlanEntryFromScanRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> MealPlanSlotOut:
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
        return add_plan_entry_from_scan(db, payload)
    except Exception:
        logger.exception("Failed to add scan to meal plan")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not add scan to meal plan. Please try again.",
        ) from None


@router.delete(
    "/api/meal-plans/entries/{entry_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Remove a meal from a day slot",
)
def remove_meal_plan_entry(
    request: Request,
    entry_id: int,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> None:
    _rate(request, settings, client_id=client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        delete_plan_entry(db, client_id=client_id, entry_id=entry_id)
    except MealPlanEntryNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Meal plan entry not found"
        ) from exc


@router.get(
    "/api/recipes",
    response_model=RecipeListResponse,
    summary="Choose a Recipe catalog (builtins + your recipes)",
)
def list_recipe_catalog(
    request: Request,
    client_id: UUID | None = Query(default=None),
    meal_type: MealType | None = Query(default=None),
    q: str | None = Query(default=None, max_length=120),
    plan_date: date | None = Query(default=None),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> RecipeListResponse:
    _rate(request, settings)
    if client_id is not None:
        _access(
            owner_client_id=client_id,
            x_client_id=x_client_id,
            x_api_key=x_api_key,
            authorization=authorization,
            settings=settings,
        )
    return list_recipes(
        db,
        client_id=client_id,
        meal_type=meal_type,
        q=q,
        plan_date=plan_date,
        limit=limit,
        offset=offset,
        settings=settings,
    )


@router.get(
    "/api/recipes/mine",
    response_model=RecipeListResponse,
    summary="Your Meals — user-created recipes only",
)
def list_my_recipes(
    request: Request,
    client_id: UUID = Query(...),
    meal_type: MealType | None = Query(default=None),
    q: str | None = Query(default=None, max_length=120),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> RecipeListResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return list_recipes(
        db,
        client_id=client_id,
        meal_type=meal_type,
        q=q,
        mine_only=True,
        limit=limit,
        offset=offset,
        settings=settings,
    )


@router.get(
    "/api/recipes/{recipe_id}",
    response_model=RecipeDetailOut,
    summary="Recipe detail",
)
def get_recipe_detail(
    request: Request,
    recipe_id: int,
    client_id: UUID | None = Query(default=None),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> RecipeDetailOut:
    _rate(request, settings)
    if client_id is not None:
        _access(
            owner_client_id=client_id,
            x_client_id=x_client_id,
            x_api_key=x_api_key,
            authorization=authorization,
            settings=settings,
        )
    try:
        return get_recipe(db, recipe_id, client_id=client_id)
    except RecipeNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Recipe not found"
        ) from exc
    except RecipeForbiddenError as exc:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN, detail="Not allowed to view this recipe"
        ) from exc


@router.post(
    "/api/recipes",
    response_model=RecipeDetailOut,
    status_code=status.HTTP_201_CREATED,
    summary="Create Your Own Meal",
)
def post_recipe(
    request: Request,
    payload: RecipeCreateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[str | None, Header(alias="Idempotency-Key")] = None,
) -> RecipeDetailOut:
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
            scope="recipe_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=RecipeDetailOut,
        )
        if cached is not None:
            return cached  # type: ignore[return-value]
    try:
        result = create_recipe(db, payload, settings=settings)
    except RecipeQuotaExceededError as exc:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to create recipe")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save recipe. Please try again.",
        ) from None
    if idempotency_key:
        store_cached_response(
            db,
            scope="recipe_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            response=result,
            ttl_hours=settings.meal_plan_idempotency_ttl_hours,
        )
    return result


@router.delete(
    "/api/recipes/{recipe_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete Your Meal (custom recipes only)",
)
def remove_recipe(
    request: Request,
    recipe_id: int,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> None:
    _rate(request, settings, client_id=client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        delete_recipe(db, client_id=client_id, recipe_id=recipe_id)
    except RecipeNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Recipe not found"
        ) from exc
    except RecipeForbiddenError as exc:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Not allowed to delete this recipe",
        ) from exc
