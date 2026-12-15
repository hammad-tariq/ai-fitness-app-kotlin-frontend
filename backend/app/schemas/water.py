"""Water tracker schemas (Figma Nutrition → Water card / Edit Water)."""

from __future__ import annotations

from datetime import date, datetime
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings


class WaterDayOut(BaseModel):
    client_id: UUID
    log_date: str
    intake_ml: int
    goal_ml: int
    serving_ml: int
    glasses_consumed: int
    glasses_goal: int
    intake_liters: float
    goal_liters: float
    progress_ratio: float
    status_text: str
    notifications_enabled: bool
    updated_at: datetime | None = None


class WaterPrefsOut(BaseModel):
    client_id: UUID
    serving_ml: int
    goal_ml: int
    goal_liters: float
    notifications_enabled: bool
    serving_presets_ml: list[int] = Field(default_factory=lambda: [250, 500])
    updated_at: datetime | None = None


class WaterPrefsUpdateRequest(BaseModel):
    client_id: UUID
    serving_ml: int | None = Field(default=None, ge=50, le=2000)
    goal_ml: int | None = Field(default=None, ge=100, le=10000)
    goal_liters: float | None = Field(default=None, ge=0.1, le=10.0)
    notifications_enabled: bool | None = None

    @model_validator(mode="after")
    def _goal(self) -> WaterPrefsUpdateRequest:
        settings = get_settings()
        if self.goal_liters is not None and self.goal_ml is None:
            self.goal_ml = int(round(self.goal_liters * 1000))
        if self.serving_ml is not None:
            if not (
                settings.water_min_serving_ml
                <= self.serving_ml
                <= settings.water_max_serving_ml
            ):
                raise ValueError(
                    f"serving_ml must be between {settings.water_min_serving_ml} "
                    f"and {settings.water_max_serving_ml}"
                )
        if self.goal_ml is not None:
            if self.goal_ml > settings.water_max_goal_ml:
                raise ValueError(
                    f"goal_ml must be at most {settings.water_max_goal_ml}"
                )
        if (
            self.serving_ml is None
            and self.goal_ml is None
            and self.notifications_enabled is None
        ):
            raise ValueError("Provide at least one field to update")
        return self


class WaterAdjustRequest(BaseModel):
    """+/- one (or N) servings from the Water card buttons."""

    client_id: UUID
    log_date: date
    delta_servings: int = Field(
        ...,
        ge=-50,
        le=50,
        description="+1 / -1 for the card buttons; may be larger from Edit Water",
    )


class WaterIntakeSetRequest(BaseModel):
    """Custom Water Intake — set absolute ml for the day."""

    client_id: UUID
    log_date: date
    intake_ml: int = Field(..., ge=0, le=20000)

    @field_validator("intake_ml")
    @classmethod
    def _cap(cls, value: int) -> int:
        settings = get_settings()
        if value > settings.water_max_intake_ml:
            raise ValueError(
                f"intake_ml must be at most {settings.water_max_intake_ml}"
            )
        return value
