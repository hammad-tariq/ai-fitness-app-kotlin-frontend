"""Meal planner + recipe schemas (Figma Meal Planner)."""

from __future__ import annotations

from datetime import date, datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings
from app.schemas.food_scan import MEAL_TYPE_LABELS, MealType


class MealEntrySource(str, Enum):
    RECIPE = "recipe"
    CUSTOM = "custom"
    SCAN = "scan"


def _clean_str_list(
    items: list[str], *, max_items: int, max_len: int, field: str
) -> list[str]:
    if len(items) > max_items:
        raise ValueError(f"{field}: at most {max_items} items allowed")
    cleaned: list[str] = []
    for raw in items:
        if not isinstance(raw, str):
            raise ValueError(f"{field}: each item must be a string")
        text = " ".join(raw.strip().split())
        if not text:
            continue
        if len(text) > max_len:
            raise ValueError(f"{field}: each item must be at most {max_len} characters")
        if any(ord(ch) < 32 for ch in text):
            raise ValueError(f"{field}: contains invalid characters")
        cleaned.append(text)
    return cleaned


class RecipeCreateRequest(BaseModel):
    client_id: UUID
    title: str = Field(..., min_length=1, max_length=200)
    description: str | None = Field(default=None, max_length=2000)
    meal_type: MealType = MealType.DINNER
    prep_minutes: int | None = Field(default=None, ge=0, le=1440)
    servings: float = Field(default=1.0, gt=0, le=50)
    calories_kcal: float = Field(..., ge=0, le=20000)
    protein_g: float | None = Field(default=None, ge=0, le=5000)
    carbs_g: float | None = Field(default=None, ge=0, le=5000)
    fat_g: float | None = Field(default=None, ge=0, le=5000)
    fiber_g: float | None = Field(default=None, ge=0, le=5000)
    ingredients: list[str] = Field(default_factory=list)
    steps: list[str] = Field(default_factory=list)
    thumbnail_url: str | None = Field(default=None, max_length=1024)

    @field_validator("title")
    @classmethod
    def _title(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        return text

    @field_validator("description")
    @classmethod
    def _desc(cls, value: str | None) -> str | None:
        if value is None:
            return None
        text = value.strip()
        return text or None

    @model_validator(mode="after")
    def _lists(self) -> RecipeCreateRequest:
        settings = get_settings()
        self.ingredients = _clean_str_list(
            self.ingredients,
            max_items=settings.meal_plan_max_ingredients,
            max_len=settings.meal_plan_max_text_item_length,
            field="ingredients",
        )
        self.steps = _clean_str_list(
            self.steps,
            max_items=settings.meal_plan_max_steps,
            max_len=settings.meal_plan_max_text_item_length,
            field="steps",
        )
        return self


class RecipeSummaryOut(BaseModel):
    id: int
    title: str
    meal_type: MealType
    meal_type_label: str
    calories_kcal: float
    ingredient_count: int
    thumbnail_url: str | None = None
    is_builtin: bool = False
    already_added: bool = False


class RecipeDetailOut(RecipeSummaryOut):
    client_id: UUID | None = None
    description: str | None = None
    prep_minutes: int | None = None
    servings: float
    protein_g: float | None = None
    carbs_g: float | None = None
    fat_g: float | None = None
    fiber_g: float | None = None
    ingredients: list[str]
    steps: list[str]
    created_at: datetime
    updated_at: datetime


class RecipeListResponse(BaseModel):
    total: int
    items: list[RecipeSummaryOut]
    empty_hint: str | None = Field(
        default=None,
        description="Set when list is empty — drive 'Create your own meal' UI",
    )


class MealPlanEntryCreateRequest(BaseModel):
    """Add a recipe (or inline custom snapshot) into a day slot."""

    client_id: UUID
    plan_date: date
    meal_type: MealType
    recipe_id: int | None = None
    # Inline custom when recipe_id is omitted
    title: str | None = Field(default=None, min_length=1, max_length=200)
    calories_kcal: float | None = Field(default=None, ge=0, le=20000)
    protein_g: float | None = Field(default=None, ge=0, le=5000)
    carbs_g: float | None = Field(default=None, ge=0, le=5000)
    fat_g: float | None = Field(default=None, ge=0, le=5000)
    fiber_g: float | None = Field(default=None, ge=0, le=5000)
    ingredients: list[str] = Field(default_factory=list)
    thumbnail_url: str | None = Field(default=None, max_length=1024)

    @model_validator(mode="after")
    def _source(self) -> MealPlanEntryCreateRequest:
        settings = get_settings()
        self.ingredients = _clean_str_list(
            self.ingredients,
            max_items=settings.meal_plan_max_ingredients,
            max_len=settings.meal_plan_max_text_item_length,
            field="ingredients",
        )
        if self.recipe_id is None:
            if not self.title or self.calories_kcal is None:
                raise ValueError(
                    "Provide recipe_id, or title + calories_kcal for a custom meal"
                )
        return self


class MealPlanEntryFromScanRequest(BaseModel):
    """Add food-scan analyze draft into a plan slot ('Add to meal')."""

    client_id: UUID
    plan_date: date
    meal_type: MealType
    title: str = Field(..., min_length=1, max_length=200)
    calories_kcal: float = Field(..., ge=0, le=20000)
    protein_g: float | None = Field(default=None, ge=0, le=5000)
    carbs_g: float | None = Field(default=None, ge=0, le=5000)
    fat_g: float | None = Field(default=None, ge=0, le=5000)
    fiber_g: float | None = Field(default=None, ge=0, le=5000)
    ingredient_count: int = Field(default=0, ge=0, le=100)
    thumbnail_url: str | None = Field(default=None, max_length=1024)

    @field_validator("title")
    @classmethod
    def _title(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        return text


class MealPlanSlotOut(BaseModel):
    entry_id: int
    recipe_id: int | None = None
    title: str
    calories_kcal: float
    protein_g: float | None = None
    carbs_g: float | None = None
    fat_g: float | None = None
    fiber_g: float | None = None
    ingredient_count: int
    thumbnail_url: str | None = None
    source: MealEntrySource
    meal_type: MealType
    meal_type_label: str


class DayNutritionOut(BaseModel):
    calories_kcal: float
    protein_g: float
    carbs_g: float
    fat_g: float
    calories_goal_kcal: float = 2000
    protein_goal_g: float = 150
    carbs_goal_g: float = 200
    fat_goal_g: float = 65
    calories_progress_ratio: float = 0.0
    protein_progress_ratio: float = 0.0
    carbs_progress_ratio: float = 0.0
    fat_progress_ratio: float = 0.0
    goals_source: str = "default"
    meals_with_data: int
    meals_total: int = 4
    status_text: str


class MealPlanDayResponse(BaseModel):
    client_id: UUID
    plan_date: str
    nutrition: DayNutritionOut
    slots: dict[str, MealPlanSlotOut | None]
