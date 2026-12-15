"""Prediction and health schemas."""

from pydantic import BaseModel, Field


class PredictionItem(BaseModel):
    label: str
    display_name: str
    confidence: float = Field(ge=0.0, le=1.0)
    food_id: int | None = None
    food_name: str | None = None
    matched: bool = False


class PredictResponse(BaseModel):
    predictions: list[PredictionItem]
    disclaimer: str = (
        "Predictions are estimates from a local image classifier. "
        "They do not measure actual food weight or exact nutrition. "
        "Please confirm the food and enter serving size in grams."
    )
    model_available: bool = True
    model_name: str | None = None


class HealthResponse(BaseModel):
    """Public liveness payload — intentionally minimal (no ops leakage)."""

    status: str
