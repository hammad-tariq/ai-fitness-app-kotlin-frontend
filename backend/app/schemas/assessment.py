"""Assessment request/response schemas aligned to Figma steps 1–9 (+ plan analyze)."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings


class FitnessGoal(str, Enum):
    """Figma step 1 — fitness goal/target."""

    LOSE_WEIGHT = "lose_weight"
    TRY_AI_COACH = "try_ai_coach"
    GET_BULKS = "get_bulks"
    GAIN_ENDURANCE = "gain_endurance"
    JUST_TRYING = "just_trying"


class Gender(str, Enum):
    """Figma step 2."""

    MALE = "male"
    FEMALE = "female"


class WeightUnit(str, Enum):
    """Figma step 3 unit toggle."""

    KG = "kg"
    LBS = "lbs"


class DietPreference(str, Enum):
    """Figma step 7."""

    PLANT_BASED = "plant_based"  # Vegan
    TRADITIONAL = "traditional"  # Fruit diet
    SPECIALIZED = "specialized"  # Paleo, keto, etc
    CARBO_DIET = "carbo_diet"  # Bread, etc


class SleepQuality(str, Enum):
    """Figma step 9."""

    EXCELLENT = "excellent"  # >8 hours
    GREAT = "great"  # 7-8 hours
    NORMAL = "normal"  # 6-7 hours
    BAD = "bad"  # 3-4 hours
    INSOMNIAC = "insomniac"  # <2 hours


# Display labels matching Figma copy (for API docs / clients)
FITNESS_GOAL_LABELS: dict[FitnessGoal, str] = {
    FitnessGoal.LOSE_WEIGHT: "I wanna lose weight",
    FitnessGoal.TRY_AI_COACH: "I wanna try AI Coach",
    FitnessGoal.GET_BULKS: "I wanna get bulks",
    FitnessGoal.GAIN_ENDURANCE: "I wanna gain endurance",
    FitnessGoal.JUST_TRYING: "Just trying out the app!",
}

DIET_PREFERENCE_LABELS: dict[DietPreference, str] = {
    DietPreference.PLANT_BASED: "Plant Based (Vegan)",
    DietPreference.TRADITIONAL: "Traditional (Fruit diet)",
    DietPreference.SPECIALIZED: "Specialized (Paleo, keto, etc)",
    DietPreference.CARBO_DIET: "Carbo Diet (Bread, etc)",
}

SLEEP_QUALITY_LABELS: dict[SleepQuality, str] = {
    SleepQuality.EXCELLENT: "Excellent (>8 hours)",
    SleepQuality.GREAT: "Great (7-8 hours)",
    SleepQuality.NORMAL: "Normal (6-7 hours)",
    SleepQuality.BAD: "Bad (3-4 hours)",
    SleepQuality.INSOMNIAC: "Insomniac (<2 hours)",
}

KNOWN_LIMITATION_TAGS = frozenset(
    {"arthritis", "back_pain", "asthma", "obesity"}
)


def _normalize_limitation(tag: str) -> str:
    cleaned = " ".join(tag.strip().split())
    return cleaned


class AssessmentCreateRequest(BaseModel):
    """Single submission payload covering Figma assessment steps 1–9.

    Mobile keeps answers locally across screens and POSTs once at the end.
    `client_id` is a client-generated UUID (anonymous user id).
    """

    client_id: UUID = Field(
        ...,
        description="Client-generated anonymous UUID stored on the device.",
    )

    # Step 1
    fitness_goal: FitnessGoal

    # Step 2
    gender: Gender

    # Step 3
    weight: float = Field(..., gt=0, description="Weight in the selected unit")
    weight_unit: WeightUnit = WeightUnit.KG

    # Step 4
    age: int = Field(..., description="Age in years")

    # Step 5
    previous_fitness_experience: bool = Field(
        ...,
        description="True = Yes, False = No (Figma step 5)",
    )

    # Step 6 — preset tags + custom free text; max count from settings
    physical_limitations: list[str] = Field(
        default_factory=list,
        description=(
            "Up to N tags. Presets: arthritis, back_pain, asthma, obesity "
            "or custom text (e.g. 'Knee pain'). Empty list = none."
        ),
    )

    # Step 7
    diet_preference: DietPreference

    # Step 8
    commitment_days: int = Field(
        ...,
        ge=1,
        le=7,
        description="Training days per week (1–7)",
    )

    # Step 9
    sleep_quality: SleepQuality

    @field_validator("physical_limitations", mode="before")
    @classmethod
    def _coerce_limitations(cls, value: object) -> list:
        if value is None:
            return []
        if not isinstance(value, list):
            raise ValueError("physical_limitations must be a list of strings")
        return value

    @field_validator("physical_limitations")
    @classmethod
    def _validate_limitations(cls, value: list[str]) -> list[str]:
        settings = get_settings()
        max_n = settings.assessment_max_limitations
        max_len = settings.assessment_limitation_max_length

        if len(value) > max_n:
            raise ValueError(f"At most {max_n} physical limitations allowed (Figma 2/10).")

        cleaned: list[str] = []
        seen: set[str] = set()
        for raw in value:
            if not isinstance(raw, str):
                raise ValueError("Each physical limitation must be a string")
            item = _normalize_limitation(raw)
            if not item:
                continue
            if len(item) > max_len:
                raise ValueError(
                    f"Each limitation must be at most {max_len} characters"
                )
            # Block control chars / obvious injection noise
            if any(ord(ch) < 32 for ch in item):
                raise ValueError("Limitations contain invalid characters")
            key = item.casefold()
            if key in seen:
                continue
            seen.add(key)
            cleaned.append(item)

        return cleaned

    @model_validator(mode="after")
    def _validate_ranges(self) -> AssessmentCreateRequest:
        settings = get_settings()

        if not (settings.assessment_min_age <= self.age <= settings.assessment_max_age):
            raise ValueError(
                f"age must be between {settings.assessment_min_age} "
                f"and {settings.assessment_max_age}"
            )

        weight_kg = (
            self.weight
            if self.weight_unit == WeightUnit.KG
            else self.weight * 0.45359237
        )
        if not (
            settings.assessment_min_weight_kg
            <= weight_kg
            <= settings.assessment_max_weight_kg
        ):
            raise ValueError(
                f"weight must be between {settings.assessment_min_weight_kg} kg "
                f"and {settings.assessment_max_weight_kg} kg "
                f"(got ~{weight_kg:.1f} kg)"
            )
        return self


class MacroTargets(BaseModel):
    calories_kcal: int
    protein_g: float
    carbohydrates_g: float
    fat_g: float


class WeeklyDayPlan(BaseModel):
    day: int = Field(..., ge=1, le=7)
    focus: str
    intensity: str
    notes: str | None = None


class PlanAnalysis(BaseModel):
    """Result of step 10 — analyzed / generated starter plan."""

    plan_name: str
    summary: str
    difficulty: str
    weekly_days: int
    workout_split: str
    estimated_session_minutes: int
    calorie_target_kcal: int
    macros: MacroTargets
    weekly_schedule: list[WeeklyDayPlan]
    exercise_focus: list[str]
    nutrition_notes: list[str]
    recovery_notes: list[str]
    limitations_applied: list[str]
    method: str = "rule_based_templates"
    disclaimer: str = (
        "This plan is an estimate generated from your assessment answers. "
        "It is not medical advice. Consult a professional for injuries or conditions."
    )


class AssessmentResponse(BaseModel):
    id: int
    client_id: UUID
    fitness_goal: FitnessGoal
    fitness_goal_label: str
    gender: Gender
    weight: float
    weight_unit: WeightUnit
    weight_kg: float
    age: int
    previous_fitness_experience: bool
    physical_limitations: list[str]
    diet_preference: DietPreference
    diet_preference_label: str
    commitment_days: int
    sleep_quality: SleepQuality
    sleep_quality_label: str
    plan: PlanAnalysis
    created_at: datetime

    model_config = {"from_attributes": True}
