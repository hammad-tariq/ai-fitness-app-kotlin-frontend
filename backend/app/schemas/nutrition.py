"""Nutrition calculation schemas."""

from datetime import datetime

from pydantic import BaseModel, Field


class NutritionCalculateRequest(BaseModel):
    food_id: int
    serving_weight_grams: float = Field(gt=0, le=10000, description="Serving weight in grams")
    serving_count: float = Field(default=1.0, gt=0, le=100)
    predicted_label: str | None = None
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    save_history: bool = True


class NutrientResult(BaseModel):
    name: str
    amount: float | None = None
    unit: str
    per_100g: float | None = None
    is_missing: bool = False
    formula: str | None = None


class NutritionBreakdown(BaseModel):
    method: str = "per_100g_scaling"
    formula: str = "nutrient_amount = nutrient_per_100g * serving_weight_grams / 100"
    serving_weight_grams: float
    serving_count: float = 1.0
    total_weight_grams: float
    source_basis: str = "values stored per 100 grams"
    missing_nutrients: list[str] = Field(default_factory=list)
    notes: list[str] = Field(default_factory=list)


class NutritionCalculateResponse(BaseModel):
    food_id: int
    food_name: str
    is_approximate: bool = False
    calories_kcal: float | None = None
    protein_g: float | None = None
    carbohydrates_g: float | None = None
    fat_g: float | None = None
    fiber_g: float | None = None
    sugar_g: float | None = None
    nutrients: list[NutrientResult] = Field(default_factory=list)
    breakdown: NutritionBreakdown
    disclaimer: str = (
        "Nutrition values are estimates based on reference data per 100g, "
        "scaled to your entered serving weight. They are not laboratory measurements."
    )
    history_id: int | None = None


class HistoryItem(BaseModel):
    id: int
    predicted_label: str | None = None
    confirmed_food_id: int | None = None
    confidence: float | None = None
    serving_grams: float | None = None
    calories: float | None = None
    protein_g: float | None = None
    carbs_g: float | None = None
    fat_g: float | None = None
    fiber_g: float | None = None
    sugar_g: float | None = None
    created_at: datetime
