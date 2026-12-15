"""Food scan / meal log schemas (Figma Scan Your Food)."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings


class MealType(str, Enum):
    BREAKFAST = "breakfast"
    LUNCH = "lunch"
    DINNER = "dinner"
    SNACK = "snack"


MEAL_TYPE_LABELS: dict[MealType, str] = {
    MealType.BREAKFAST: "Breakfast",
    MealType.LUNCH: "Lunch",
    MealType.DINNER: "Dinner",
    MealType.SNACK: "Snack",
}


class FoodScanMacros(BaseModel):
    protein_g: float | None = None
    carbs_g: float | None = None
    fat_g: float | None = None
    fiber_g: float | None = None
    sugar_g: float | None = None


class FoodScanItemIn(BaseModel):
    name: str = Field(..., min_length=1, max_length=160)
    food_id: int | None = None
    label: str | None = Field(default=None, max_length=128)
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    grams: float = Field(..., gt=0, le=10000)
    kcal: float = Field(..., ge=0, le=20000)
    protein_g: float | None = Field(default=None, ge=0, le=5000)
    carbs_g: float | None = Field(default=None, ge=0, le=5000)
    fat_g: float | None = Field(default=None, ge=0, le=5000)
    fiber_g: float | None = Field(default=None, ge=0, le=5000)

    @field_validator("name")
    @classmethod
    def _name(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("name cannot be empty")
        return text


class FoodScanItemOut(FoodScanItemIn):
    pass


class FoodScanAnalyzeResponse(BaseModel):
    """Draft meal after image analyze — client may edit then POST /logs."""

    title: str
    tag: str | None = None
    servings: float = 1.0
    total_grams: float
    total_kcal: float
    macros: FoodScanMacros
    items: list[FoodScanItemOut]
    predicted_label: str | None = None
    confidence: float | None = None
    suggested_meal_type: MealType = MealType.SNACK
    disclaimer: str = (
        "Estimates from a local image classifier + per-100g reference data. "
        "Not laboratory measurements. Confirm foods and servings before logging."
    )


class FoodScanLogCreateRequest(BaseModel):
    client_id: UUID
    title: str = Field(..., min_length=1, max_length=200)
    tag: str | None = Field(default=None, max_length=200)
    meal_type: MealType = MealType.SNACK
    servings: float = Field(default=1.0, gt=0, le=50)
    total_grams: float = Field(..., gt=0, le=50000)
    total_kcal: float = Field(..., ge=0, le=50000)
    macros: FoodScanMacros = Field(default_factory=FoodScanMacros)
    items: list[FoodScanItemIn] = Field(..., min_length=1)
    predicted_label: str | None = Field(default=None, max_length=128)
    confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    thumbnail_url: str | None = Field(default=None, max_length=1024)
    logged_at: datetime | None = None

    @field_validator("title")
    @classmethod
    def _title(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        settings = get_settings()
        if len(text) > settings.food_scan_max_title_length:
            raise ValueError(
                f"title must be at most {settings.food_scan_max_title_length} characters"
            )
        return text

    @model_validator(mode="after")
    def _items_cap(self) -> FoodScanLogCreateRequest:
        settings = get_settings()
        if len(self.items) > settings.food_scan_max_items:
            raise ValueError(f"At most {settings.food_scan_max_items} items allowed")
        return self


class FoodScanLogSummaryOut(BaseModel):
    """Slim list card for history / select-to-delete UI."""

    id: int
    client_id: UUID
    title: str
    meal_type: MealType
    meal_type_label: str
    logged_at: datetime
    time_display: str
    total_kcal: float
    thumbnail_url: str | None = None


class FoodScanLogDetailOut(FoodScanLogSummaryOut):
    tag: str | None = None
    servings: float
    total_grams: float
    macros: FoodScanMacros
    items: list[FoodScanItemOut]
    predicted_label: str | None = None
    confidence: float | None = None
    created_at: datetime
    updated_at: datetime


class FoodScanLogListResponse(BaseModel):
    total: int
    items: list[FoodScanLogSummaryOut]


class FoodScanBulkDeleteRequest(BaseModel):
    client_id: UUID
    ids: list[int] = Field(..., min_length=1)

    @field_validator("ids")
    @classmethod
    def _ids(cls, value: list[int]) -> list[int]:
        settings = get_settings()
        unique = list(dict.fromkeys(int(i) for i in value if int(i) > 0))
        if not unique:
            raise ValueError("ids must contain at least one positive integer")
        if len(unique) > settings.food_scan_max_bulk_delete:
            raise ValueError(
                f"At most {settings.food_scan_max_bulk_delete} ids can be deleted at once"
            )
        return unique


class FoodScanBulkDeleteResponse(BaseModel):
    deleted: int
