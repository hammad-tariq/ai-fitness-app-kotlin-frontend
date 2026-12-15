"""Pydantic schemas."""

from app.schemas.assessment import AssessmentCreateRequest, AssessmentResponse, PlanAnalysis
from app.schemas.food import FoodDetail, FoodSearchResult, NutrientValue
from app.schemas.nutrition import (
    NutritionCalculateRequest,
    NutritionCalculateResponse,
    NutritionBreakdown,
    HistoryItem,
)
from app.schemas.prediction import PredictionItem, PredictResponse, HealthResponse
from app.schemas.food_scan import (
    FoodScanAnalyzeResponse,
    FoodScanLogDetailOut,
    FoodScanLogListResponse,
)
from app.schemas.meal_plan import (
    MealPlanDayResponse,
    MealPlanSlotOut,
    RecipeDetailOut,
    RecipeListResponse,
)
from app.schemas.sleep import (
    SleepLogCreateRequest,
    SleepLogOut,
    SleepOverviewResponse,
    SleepSessionOut,
    SleepSettingsOut,
)
from app.schemas.weight import (
    WeightLogCreateRequest,
    WeightLogListResponse,
    WeightLogOut,
    WeightProgressResponse,
    WeightTargetOut,
)
from app.schemas.workout import (
    MediaUploadResponse,
    WorkoutCreateRequest,
    WorkoutListResponse,
    WorkoutResponse,
    WorkoutSummaryOut,
    WorkoutUpdateRequest,
)

__all__ = [
    "AssessmentCreateRequest",
    "AssessmentResponse",
    "PlanAnalysis",
    "FoodDetail",
    "FoodSearchResult",
    "NutrientValue",
    "NutritionCalculateRequest",
    "NutritionCalculateResponse",
    "NutritionBreakdown",
    "HistoryItem",
    "PredictionItem",
    "PredictResponse",
    "HealthResponse",
    "WorkoutCreateRequest",
    "WorkoutUpdateRequest",
    "WorkoutResponse",
    "WorkoutSummaryOut",
    "WorkoutListResponse",
    "MediaUploadResponse",
    "WeightLogCreateRequest",
    "WeightLogOut",
    "WeightLogListResponse",
    "WeightProgressResponse",
    "WeightTargetOut",
    "SleepLogCreateRequest",
    "SleepLogOut",
    "SleepOverviewResponse",
    "SleepSettingsOut",
    "SleepSessionOut",
    "FoodScanAnalyzeResponse",
    "FoodScanLogDetailOut",
    "FoodScanLogListResponse",
    "MealPlanDayResponse",
    "MealPlanSlotOut",
    "RecipeDetailOut",
    "RecipeListResponse",
]
