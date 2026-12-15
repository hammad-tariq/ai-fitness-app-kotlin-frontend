"""Nutrition calculation and common serving helpers."""

from __future__ import annotations

import json
import logging
from typing import Iterable

from sqlalchemy.orm import Session, joinedload

from app.database.entities import Food, Nutrient, PredictionHistory
from app.schemas.nutrition import (
    HistoryItem,
    NutrientResult,
    NutritionBreakdown,
    NutritionCalculateRequest,
    NutritionCalculateResponse,
)

logger = logging.getLogger(__name__)

# Canonical nutrient keys used in API responses
NUTRIENT_KEYS = {
    "calories": ("calories", "energy", "energy_kcal"),
    "protein": ("protein",),
    "carbohydrates": ("carbohydrates", "carbs", "carbohydrate"),
    "fat": ("fat", "total_fat"),
    "fiber": ("fiber", "dietary_fiber", "fibre"),
    "sugar": ("sugar", "sugars", "total_sugars"),
}

COMMON_SERVINGS: dict[str, list[dict]] = {
    "default": [
        {"label": "100 g", "grams": 100},
        {"label": "Small serving (150 g)", "grams": 150},
        {"label": "Medium serving (200 g)", "grams": 200},
        {"label": "Large serving (300 g)", "grams": 300},
        {"label": "1 cup (~240 g liquid / mixed)", "grams": 240},
    ],
    "pizza": [
        {"label": "1 slice (~100 g)", "grams": 100},
        {"label": "2 slices (~200 g)", "grams": 200},
        {"label": "Whole personal (~300 g)", "grams": 300},
    ],
    "burger": [
        {"label": "1 burger (~200 g)", "grams": 200},
        {"label": "Large burger (~300 g)", "grams": 300},
    ],
    "rice": [
        {"label": "1/2 cup cooked (~80 g)", "grams": 80},
        {"label": "1 cup cooked (~160 g)", "grams": 160},
        {"label": "Plate (~250 g)", "grams": 250},
    ],
    "soup": [
        {"label": "1 cup (~240 g)", "grams": 240},
        {"label": "Bowl (~350 g)", "grams": 350},
    ],
}


def _normalize(name: str) -> str:
    return name.strip().lower().replace(" ", "_").replace("-", "_")


def get_common_servings(food: Food) -> list[dict]:
    label = (food.classifier_label or food.category or "default").lower()
    for key, servings in COMMON_SERVINGS.items():
        if key != "default" and key in label:
            return servings
    # Heuristics from name
    name = food.name.lower()
    if "pizza" in name:
        return COMMON_SERVINGS["pizza"]
    if "burger" in name or "hamburger" in name:
        return COMMON_SERVINGS["burger"]
    if "rice" in name or "biryani" in name or "pulao" in name:
        return COMMON_SERVINGS["rice"]
    if "soup" in name or "stew" in name:
        return COMMON_SERVINGS["soup"]
    return COMMON_SERVINGS["default"]


def _nutrient_map(nutrients: Iterable[Nutrient]) -> dict[str, Nutrient]:
    return {_normalize(n.nutrient_name): n for n in nutrients}


def _lookup_amount(nmap: dict[str, Nutrient], aliases: tuple[str, ...]) -> tuple[float | None, str]:
    for alias in aliases:
        n = nmap.get(alias)
        if n is not None:
            return n.amount_per_100g, n.unit
    return None, "g"


def scale_nutrient(per_100g: float | None, grams: float) -> float | None:
    """Scale nutrient from per-100g basis. None stays None (missing ≠ zero)."""
    if per_100g is None:
        return None
    return round(per_100g * grams / 100.0, 2)


def calculate_nutrition(
    db: Session,
    request: NutritionCalculateRequest,
    *,
    enable_history: bool = True,
) -> NutritionCalculateResponse:
    food = (
        db.query(Food)
        .options(joinedload(Food.nutrients), joinedload(Food.source))
        .filter(Food.id == request.food_id)
        .first()
    )
    if food is None:
        raise ValueError(f"Food id {request.food_id} not found")

    total_grams = request.serving_weight_grams * request.serving_count
    nmap = _nutrient_map(food.nutrients)

    results: list[NutrientResult] = []
    missing: list[str] = []
    values: dict[str, float | None] = {}

    display_units = {
        "calories": "kcal",
        "protein": "g",
        "carbohydrates": "g",
        "fat": "g",
        "fiber": "g",
        "sugar": "g",
    }

    for key, aliases in NUTRIENT_KEYS.items():
        per_100, unit = _lookup_amount(nmap, aliases)
        if key == "calories" and unit in ("g",):
            unit = "kcal"
        amount = scale_nutrient(per_100, total_grams)
        is_missing = per_100 is None
        if is_missing:
            missing.append(key)
            formula = None
        else:
            formula = f"{per_100} {display_units[key]}/100g × {total_grams} g / 100 = {amount}"
        results.append(
            NutrientResult(
                name=key,
                amount=amount,
                unit=display_units[key],
                per_100g=per_100,
                is_missing=is_missing,
                formula=formula,
            )
        )
        values[key] = amount

    notes: list[str] = []
    if food.is_approximate:
        notes.append(
            "This food is marked as approximate (e.g. mixed or homemade dish). "
            "Values are reference estimates, not precise ingredient breakdowns."
        )
    if missing:
        notes.append(
            "Missing nutrients are shown as unknown (null), not as zero. "
            f"Unavailable: {', '.join(missing)}."
        )
    notes.append(
        "Image classifiers do not measure food weight. Serving size was entered manually."
    )

    breakdown = NutritionBreakdown(
        serving_weight_grams=request.serving_weight_grams,
        serving_count=request.serving_count,
        total_weight_grams=total_grams,
        missing_nutrients=missing,
        notes=notes,
    )

    history_id = None
    if enable_history and request.save_history:
        record = PredictionHistory(
            predicted_label=request.predicted_label,
            confirmed_food_id=food.id,
            confidence=request.confidence,
            serving_grams=total_grams,
            calories=values.get("calories"),
            protein_g=values.get("protein"),
            carbs_g=values.get("carbohydrates"),
            fat_g=values.get("fat"),
            fiber_g=values.get("fiber"),
            sugar_g=values.get("sugar"),
            top_predictions_json=None,
        )
        db.add(record)
        db.commit()
        db.refresh(record)
        history_id = record.id

    return NutritionCalculateResponse(
        food_id=food.id,
        food_name=food.name,
        is_approximate=food.is_approximate,
        calories_kcal=values.get("calories"),
        protein_g=values.get("protein"),
        carbohydrates_g=values.get("carbohydrates"),
        fat_g=values.get("fat"),
        fiber_g=values.get("fiber"),
        sugar_g=values.get("sugar"),
        nutrients=results,
        breakdown=breakdown,
        history_id=history_id,
    )


def list_history(db: Session, limit: int = 50) -> list[HistoryItem]:
    rows = (
        db.query(PredictionHistory)
        .order_by(PredictionHistory.created_at.desc())
        .limit(limit)
        .all()
    )
    return [
        HistoryItem(
            id=r.id,
            predicted_label=r.predicted_label,
            confirmed_food_id=r.confirmed_food_id,
            confidence=r.confidence,
            serving_grams=r.serving_grams,
            calories=r.calories,
            protein_g=r.protein_g,
            carbs_g=r.carbs_g,
            fat_g=r.fat_g,
            fiber_g=r.fiber_g,
            sugar_g=r.sugar_g,
            created_at=r.created_at,
        )
        for r in rows
    ]


def nutrients_to_dict(food: Food) -> dict[str, float | None]:
    nmap = _nutrient_map(food.nutrients)
    out: dict[str, float | None] = {}
    for key, aliases in NUTRIENT_KEYS.items():
        amount, _ = _lookup_amount(nmap, aliases)
        out[key] = amount
    return out
