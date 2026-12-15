"""Food search and lookup against the local nutrition database."""

from __future__ import annotations

from sqlalchemy import or_
from sqlalchemy.orm import Session, joinedload

from app.database.entities import Food
from app.schemas.food import FoodDetail, FoodSearchResult, NutrientValue
from app.services.nutrition_service import get_common_servings, nutrients_to_dict


def search_foods(db: Session, query: str, limit: int = 20) -> list[FoodSearchResult]:
    q = query.strip()
    if not q:
        return []

    pattern = f"%{q.lower()}%"
    rows = (
        db.query(Food)
        .options(joinedload(Food.nutrients))
        .filter(
            or_(
                Food.search_name.ilike(pattern),
                Food.name.ilike(pattern),
                Food.classifier_label.ilike(pattern),
                Food.category.ilike(pattern),
            )
        )
        .order_by(Food.name.asc())
        .limit(limit)
        .all()
    )

    results: list[FoodSearchResult] = []
    for food in rows:
        nutrients = nutrients_to_dict(food)
        results.append(
            FoodSearchResult(
                id=food.id,
                name=food.name,
                category=food.category,
                classifier_label=food.classifier_label,
                is_approximate=food.is_approximate,
                calories_per_100g=nutrients.get("calories"),
            )
        )
    return results


def get_food_by_id(db: Session, food_id: int) -> FoodDetail | None:
    food = (
        db.query(Food)
        .options(joinedload(Food.nutrients), joinedload(Food.source))
        .filter(Food.id == food_id)
        .first()
    )
    if food is None:
        return None
    return _to_detail(food)


def get_food_by_classifier_label(db: Session, label: str) -> Food | None:
    normalized = label.strip().lower().replace(" ", "_").replace("-", "_")
    return (
        db.query(Food)
        .options(joinedload(Food.nutrients))
        .filter(Food.classifier_label == normalized)
        .first()
    )


def _to_detail(food: Food) -> FoodDetail:
    nutrients = [
        NutrientValue(
            name=n.nutrient_name,
            amount_per_100g=n.amount_per_100g,
            unit=n.unit,
            is_missing=n.amount_per_100g is None,
        )
        for n in food.nutrients
    ]
    return FoodDetail(
        id=food.id,
        name=food.name,
        description=food.description,
        category=food.category,
        classifier_label=food.classifier_label,
        is_approximate=food.is_approximate,
        notes=food.notes,
        source_name=food.source.name if food.source else None,
        nutrients=nutrients,
        common_servings=get_common_servings(food),
    )
