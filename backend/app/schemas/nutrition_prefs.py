"""Daily calorie / macro goals for the Nutrition top card."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field


class NutritionPrefsOut(BaseModel):
    client_id: UUID
    calories_goal_kcal: int
    protein_goal_g: float
    carbs_goal_g: float
    fat_goal_g: float
    source: str  # prefs | assessment | default
    updated_at: datetime | None = None


class NutritionPrefsUpdateRequest(BaseModel):
    client_id: UUID
    calories_goal_kcal: int = Field(..., ge=500, le=10000)
    protein_goal_g: float = Field(..., ge=0, le=1000)
    carbs_goal_g: float = Field(..., ge=0, le=2000)
    fat_goal_g: float = Field(..., ge=0, le=1000)
