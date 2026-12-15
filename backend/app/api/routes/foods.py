"""Food search and detail endpoints."""

from fastapi import APIRouter, Depends, HTTPException, Query, Request
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.food import FoodDetail, FoodSearchResult
from app.security.rate_limit import enforce_rate_limit
from app.services.food_search import get_food_by_id, search_foods

router = APIRouter(tags=["foods"])


@router.get("/api/foods/search", response_model=list[FoodSearchResult])
def api_search_foods(
    request: Request,
    q: str = Query(..., min_length=1, max_length=128, description="Search query"),
    limit: int = Query(20, ge=1, le=50),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> list[FoodSearchResult]:
    enforce_rate_limit(request, settings, scope="foods")
    return search_foods(db, q, limit=limit)


@router.get("/api/foods/{food_id}", response_model=FoodDetail)
def api_get_food(
    request: Request,
    food_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> FoodDetail:
    enforce_rate_limit(request, settings, scope="foods")
    detail = get_food_by_id(db, food_id)
    if detail is None:
        raise HTTPException(status_code=404, detail=f"Food {food_id} not found.")
    return detail
