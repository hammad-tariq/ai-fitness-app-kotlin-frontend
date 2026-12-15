"""Workout discovery, exercise library, prefs, sessions (Figma home → player)."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings
from app.schemas.workout import WorkoutSettings


class WorkoutLevel(str, Enum):
    BEGINNER = "beginner"
    INTERMEDIATE = "intermediate"
    ADVANCED = "advanced"
    EASY = "easy"


class FocusAreaId(str, Enum):
    CHEST = "chest"
    ABS = "abs"
    BACK = "back"
    ARMS = "arms"
    LEGS = "legs"
    FULL_BODY = "full_body"
    HIIT = "hiit"


FOCUS_AREA_LABELS: dict[FocusAreaId, str] = {
    FocusAreaId.CHEST: "Chest",
    FocusAreaId.ABS: "Abs",
    FocusAreaId.BACK: "Back",
    FocusAreaId.ARMS: "Arms",
    FocusAreaId.LEGS: "Legs",
    FocusAreaId.FULL_BODY: "Full Body",
    FocusAreaId.HIIT: "HIIT",
}


class FocusAreaOut(BaseModel):
    id: FocusAreaId
    label: str
    icon_url: str | None = None


class WorkoutCardOut(BaseModel):
    id: int
    title: str
    duration_minutes: int
    calories_kcal: int
    level: str | None = None
    category: str | None = None
    focus: str | None = None
    thumbnail_url: str | None = None
    is_warmup: bool = False
    is_custom: bool = False
    is_featured: bool = False
    exercise_count: int = 0


class WorkoutHomeResponse(BaseModel):
    focus_areas: list[FocusAreaOut]
    pick_for_you: list[WorkoutCardOut]
    warmups: list[WorkoutCardOut]


class ExerciseSummaryOut(BaseModel):
    id: int
    name: str
    focus: str
    focus_label: str
    sets: int
    reps: int
    sets_reps_display: str
    duration_seconds: int
    thumbnail_url: str | None = None
    video_url: str | None = None


class ExerciseDetailOut(ExerciseSummaryOut):
    muscle_diagram_url: str | None = None
    equipment: list[str]
    instructions: list[str]
    focus_areas: list[str]
    common_mistakes: list[str]
    breathing_tips: list[str]


class ExerciseListResponse(BaseModel):
    total: int
    items: list[ExerciseSummaryOut]


class CustomWorkoutCreateRequest(BaseModel):
    client_id: UUID
    title: str = Field(..., min_length=1, max_length=120, examples=["New Training"])
    exercise_ids: list[int] = Field(..., min_length=1)
    settings: WorkoutSettings | None = None

    @field_validator("title")
    @classmethod
    def _title(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        return text

    @field_validator("exercise_ids")
    @classmethod
    def _ids(cls, value: list[int]) -> list[int]:
        settings = get_settings()
        unique = list(dict.fromkeys(int(i) for i in value if int(i) > 0))
        if not unique:
            raise ValueError("exercise_ids must contain at least one id")
        if len(unique) > settings.workout_max_exercises:
            raise ValueError(
                f"At most {settings.workout_max_exercises} exercises allowed"
            )
        return unique


class WorkoutMusicOut(BaseModel):
    id: str
    title: str
    duration_seconds: int
    duration_display: str
    url: str | None = None


class WorkoutPrefsOut(BaseModel):
    client_id: UUID
    voice_enabled: bool
    voice_volume: float
    music_id: str
    music_title: str
    music_volume: float
    mute: bool
    auto_counting_enabled: bool
    rest_timer_seconds: int
    countdown_seconds: int
    updated_at: datetime | None = None


class WorkoutPrefsUpdateRequest(BaseModel):
    client_id: UUID
    voice_enabled: bool = True
    voice_volume: float = Field(default=0.8, ge=0.0, le=1.0)
    music_id: str = Field(default="bright_sunrise", max_length=64)
    music_volume: float = Field(default=0.5, ge=0.0, le=1.0)
    mute: bool = False
    auto_counting_enabled: bool = False
    rest_timer_seconds: int = Field(default=30, ge=0, le=600)
    countdown_seconds: int = Field(default=10, ge=0, le=120)

    @field_validator("music_id")
    @classmethod
    def _music(cls, value: str) -> str:
        text = value.strip().lower().replace(" ", "_")
        if not text:
            raise ValueError("music_id required")
        return text[:64]


class WorkoutSessionStartRequest(BaseModel):
    client_id: UUID
    workout_id: int = Field(..., gt=0)


class WorkoutSessionCompleteRequest(BaseModel):
    client_id: UUID
    duration_seconds: int | None = Field(default=None, ge=0, le=86400)
    calories_kcal: int | None = Field(default=None, ge=0, le=5000)
    exercises_completed: int | None = Field(default=None, ge=0, le=500)
    ended_at: datetime | None = None


class WorkoutSessionOut(BaseModel):
    id: int
    client_id: UUID
    workout_id: int
    workout_title: str | None = None
    status: str
    started_at: datetime
    ended_at: datetime | None = None
    duration_seconds: int | None = None
    calories_kcal: int | None = None
    exercises_completed: int | None = None
