"""Food and nutrient response schemas."""

from pydantic import BaseModel, Field


class NutrientValue(BaseModel):
    name: str
    amount_per_100g: float | None = Field(
        default=None,
        description="Amount per 100g. null means unknown/missing, not zero.",
    )
    unit: str = "g"
    is_missing: bool = False


class FoodSearchResult(BaseModel):
    id: int
    name: str
    category: str | None = None
    classifier_label: str | None = None
    is_approximate: bool = False
    calories_per_100g: float | None = None


class FoodDetail(BaseModel):
    id: int
    name: str
    description: str | None = None
    category: str | None = None
    classifier_label: str | None = None
    is_approximate: bool = False
    notes: str | None = None
    source_name: str | None = None
    nutrients: list[NutrientValue] = Field(default_factory=list)
    common_servings: list[dict] = Field(default_factory=list)
