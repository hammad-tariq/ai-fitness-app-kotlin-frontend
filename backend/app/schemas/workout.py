"""Top-card workout schemas (Figma workout summary, settings, exercise info)."""

from __future__ import annotations

from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, Field, field_validator, model_validator

from app.config import get_settings


def _clean_str_list(items: list[str], *, max_items: int, max_len: int, field: str) -> list[str]:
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


class BackgroundMusic(BaseModel):
    """Figma: Background Music card (track + volume)."""

    title: str = Field(default="Bright Sunrise", max_length=120)
    duration_seconds: int = Field(default=138, ge=1, le=3600)
    volume: float = Field(default=0.75, ge=0.0, le=1.0)
    track_url: str | None = Field(default=None, max_length=1024)


class WorkoutSettings(BaseModel):
    """Figma: Workout Setting (Music, Coach & Timer)."""

    mute: bool = False
    background_music: BackgroundMusic = Field(default_factory=BackgroundMusic)
    auto_counting_enabled: bool = False
    rest_timer_seconds: int = Field(default=30, ge=0, le=600)
    countdown_seconds: int = Field(
        default=10,
        ge=0,
        le=120,
        description="Countdown before workout starts (Figma: 10s / 15s)",
    )


class WorkoutExerciseIn(BaseModel):
    """Exercise metadata — media is uploaded as files, not client URLs."""

    name: str = Field(..., min_length=1, max_length=160)
    duration_seconds: int = Field(default=30, description="e.g. 00:30 on the list")
    sort_order: int | None = Field(
        default=None,
        ge=0,
        description="Optional; if omitted, order follows array index",
    )
    instructions: list[str] = Field(default_factory=list)
    focus_areas: list[str] = Field(default_factory=list)
    common_mistakes: list[str] = Field(default_factory=list)
    breathing_tips: list[str] = Field(default_factory=list)

    @field_validator("name")
    @classmethod
    def _name(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("name cannot be empty")
        return text

    @field_validator(
        "instructions",
        "focus_areas",
        "common_mistakes",
        "breathing_tips",
        mode="before",
    )
    @classmethod
    def _coerce_lists(cls, value: object) -> list:
        if value is None:
            return []
        if not isinstance(value, list):
            raise ValueError("must be a list of strings")
        return value

    @model_validator(mode="after")
    def _validate_content(self) -> WorkoutExerciseIn:
        settings = get_settings()
        if not (
            settings.workout_min_duration_seconds
            <= self.duration_seconds
            <= settings.workout_max_duration_seconds
        ):
            raise ValueError(
                f"duration_seconds must be between "
                f"{settings.workout_min_duration_seconds} and "
                f"{settings.workout_max_duration_seconds}"
            )
        max_items = settings.workout_max_instruction_items
        max_len = settings.workout_max_text_item_length
        self.instructions = _clean_str_list(
            self.instructions, max_items=max_items, max_len=max_len, field="instructions"
        )
        self.focus_areas = _clean_str_list(
            self.focus_areas, max_items=max_items, max_len=max_len, field="focus_areas"
        )
        self.common_mistakes = _clean_str_list(
            self.common_mistakes,
            max_items=max_items,
            max_len=max_len,
            field="common_mistakes",
        )
        self.breathing_tips = _clean_str_list(
            self.breathing_tips,
            max_items=max_items,
            max_len=max_len,
            field="breathing_tips",
        )
        return self


class WorkoutCreateRequest(BaseModel):
    """JSON `payload` part for multipart create (no media URLs — upload files)."""

    client_id: UUID = Field(
        ...,
        description="Required anonymous device UUID (ownership)",
    )
    title: str = Field(..., min_length=1, max_length=120, examples=["Chest Workout"])
    duration_minutes: int = Field(..., ge=1, le=300, examples=[25])
    calories_kcal: int = Field(..., ge=0, le=5000, examples=[412])
    category: str | None = Field(default=None, max_length=64)
    settings: WorkoutSettings = Field(default_factory=WorkoutSettings)
    exercises: list[WorkoutExerciseIn] = Field(..., min_length=1)

    @field_validator("title")
    @classmethod
    def _title(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        settings = get_settings()
        if len(text) > settings.workout_max_title_length:
            raise ValueError(
                f"title must be at most {settings.workout_max_title_length} characters"
            )
        return text

    @model_validator(mode="after")
    def _validate_exercises(self) -> WorkoutCreateRequest:
        settings = get_settings()
        if len(self.exercises) > settings.workout_max_exercises:
            raise ValueError(
                f"At most {settings.workout_max_exercises} exercises allowed"
            )
        return self


class WorkoutUpdateRequest(BaseModel):
    """JSON `payload` part for multipart update."""

    title: str | None = Field(default=None, min_length=1, max_length=120)
    duration_minutes: int | None = Field(default=None, ge=1, le=300)
    calories_kcal: int | None = Field(default=None, ge=0, le=5000)
    category: str | None = None
    settings: WorkoutSettings | None = None
    exercises: list[WorkoutExerciseIn] | None = Field(default=None, min_length=1)

    @field_validator("title")
    @classmethod
    def _title(cls, value: str | None) -> str | None:
        if value is None:
            return None
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("title cannot be empty")
        return text

    @model_validator(mode="after")
    def _at_least_one_field(self) -> WorkoutUpdateRequest:
        if self.exercises is not None:
            settings = get_settings()
            if len(self.exercises) > settings.workout_max_exercises:
                raise ValueError(
                    f"At most {settings.workout_max_exercises} exercises allowed"
                )
        return self


class WorkoutExerciseOut(BaseModel):
    id: int
    sort_order: int
    name: str
    duration_seconds: int
    duration_display: str
    thumbnail_url: str | None = None
    video_url: str | None = None
    instructions: list[str]
    focus_areas: list[str]
    common_mistakes: list[str]
    breathing_tips: list[str]


class WorkoutResponse(BaseModel):
    id: int
    client_id: UUID | None = None
    title: str
    duration_minutes: int
    calories_kcal: int
    exercise_count: int
    thumbnail_url: str | None = None
    video_url: str | None = None
    category: str | None = None
    settings: WorkoutSettings
    exercises: list[WorkoutExerciseOut]
    created_at: datetime
    updated_at: datetime


class WorkoutSummaryOut(BaseModel):
    """Slim list card — no nested exercise bodies / settings dump."""

    id: int
    client_id: UUID | None = None
    title: str
    duration_minutes: int
    calories_kcal: int
    exercise_count: int
    thumbnail_url: str | None = None
    video_url: str | None = None
    category: str | None = None
    created_at: datetime
    updated_at: datetime


class WorkoutListResponse(BaseModel):
    total: int
    items: list[WorkoutSummaryOut]


class MediaItemOut(BaseModel):
    url: str
    content_type: str
    size_bytes: int


class MediaUploadResponse(BaseModel):
    """Result of uploading thumbnail and/or video files to S3."""

    thumbnail: MediaItemOut | None = None
    video: MediaItemOut | None = None
