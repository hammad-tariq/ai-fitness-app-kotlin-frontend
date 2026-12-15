"""Weight progress schemas (Figma Weight Progress / Recent Weight Logs)."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings
from app.schemas.assessment import WeightUnit
from app.services.plan_analyzer import weight_to_kg


def _validate_weight_kg(weight: float, unit: WeightUnit) -> float:
    settings = get_settings()
    kg = weight_to_kg(weight, unit)
    if not (settings.assessment_min_weight_kg <= kg <= settings.assessment_max_weight_kg):
        raise ValueError(
            f"weight must be between {settings.assessment_min_weight_kg} kg "
            f"and {settings.assessment_max_weight_kg} kg (got ~{kg:.1f} kg)"
        )
    return kg


class WeightLogCreateRequest(BaseModel):
    client_id: UUID
    weight: float = Field(..., gt=0, le=1000, examples=[128])
    unit: WeightUnit = WeightUnit.KG
    logged_at: datetime | None = Field(
        default=None,
        description="When the weigh-in happened (UTC). Defaults to now. "
        "Same calendar day (UTC) upserts the existing daily log.",
    )

    @model_validator(mode="after")
    def _range(self) -> WeightLogCreateRequest:
        _validate_weight_kg(self.weight, self.unit)
        return self


class WeightLogOut(BaseModel):
    id: int
    client_id: UUID
    log_date: str
    weight: float
    unit: WeightUnit
    weight_kg: float
    logged_at: datetime
    created_at: datetime
    updated_at: datetime
    created: bool = Field(
        default=True,
        description="True when a new day was inserted; False when the same UTC day was updated.",
    )


class WeightLogListResponse(BaseModel):
    total: int
    items: list[WeightLogOut]


class WeightLogBulkDeleteRequest(BaseModel):
    client_id: UUID
    ids: list[int] = Field(..., min_length=1)

    @field_validator("ids")
    @classmethod
    def _ids(cls, value: list[int]) -> list[int]:
        settings = get_settings()
        unique = list(dict.fromkeys(int(i) for i in value if int(i) > 0))
        if not unique:
            raise ValueError("ids must contain at least one positive integer")
        if len(unique) > settings.weight_max_bulk_delete:
            raise ValueError(
                f"At most {settings.weight_max_bulk_delete} ids can be deleted at once"
            )
        return unique


class WeightLogBulkDeleteResponse(BaseModel):
    deleted: int


class WeightTargetUpdateRequest(BaseModel):
    client_id: UUID
    target_weight: float = Field(..., gt=0, le=1000, examples=[65])
    unit: WeightUnit = WeightUnit.KG

    @model_validator(mode="after")
    def _range(self) -> WeightTargetUpdateRequest:
        _validate_weight_kg(self.target_weight, self.unit)
        return self


class WeightTargetOut(BaseModel):
    client_id: UUID
    target_weight: float
    unit: WeightUnit
    target_weight_kg: float
    updated_at: datetime


class WeightChartPoint(BaseModel):
    date: str
    weight_kg: float


class WeightProgressResponse(BaseModel):
    """Single payload for Figma Weight Progress (empty arrays = No Record Found)."""

    client_id: UUID
    current_weight: float | None = None
    current_unit: WeightUnit | None = None
    current_weight_kg: float | None = None
    target_weight: float | None = None
    target_unit: WeightUnit | None = None
    target_weight_kg: float | None = None
    month_latest_kg: float | None = None
    month_delta_kg: float | None = None
    has_records: bool = False
    chart: list[WeightChartPoint] = Field(default_factory=list)
    recent_logs: list[WeightLogOut] = Field(default_factory=list)
