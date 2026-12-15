"""Sleep tracker schemas (Figma Sleep Tracker / analytics / alarm / rating)."""

from __future__ import annotations

import re
from datetime import date, datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, ValidationInfo, field_validator, model_validator

_TIME_RE = re.compile(r"^([01]\d|2[0-3]):([0-5]\d)$")


class SleepQuality(str, Enum):
    GREAT = "great"
    GOOD = "good"
    OKAY = "okay"
    NOT_GOOD = "not_good"
    BAD = "bad"


class SleepSource(str, Enum):
    MANUAL = "manual"
    TRACKED = "tracked"


class SleepRepeatMode(str, Enum):
    ONLY_ONCE = "only_once"
    EVERY_DAY = "every_day"
    EVERY_WEEK = "every_week"


class SleepSessionStatus(str, Enum):
    ACTIVE = "active"
    COMPLETED = "completed"
    CANCELLED = "cancelled"


SLEEP_QUALITY_LABELS: dict[SleepQuality, str] = {
    SleepQuality.GREAT: "Great",
    SleepQuality.GOOD: "Good",
    SleepQuality.OKAY: "Okay",
    SleepQuality.NOT_GOOD: "Not Good",
    SleepQuality.BAD: "Bad",
}


def _validate_hhmm(value: str, field: str) -> str:
    text = value.strip()
    if not _TIME_RE.match(text):
        raise ValueError(f"{field} must be HH:MM in 24-hour form (e.g. 22:30)")
    return text


class SleepLogCreateRequest(BaseModel):
    """Manual sleep entry (Figma Enter Manually)."""

    client_id: UUID
    bed_at: datetime = Field(..., description="Fell asleep (UTC recommended)")
    wake_at: datetime = Field(..., description="Woke up (UTC recommended)")
    sleep_date: date | None = Field(
        default=None,
        description="Night started (defaults to bed_at UTC date)",
    )
    quality: SleepQuality | None = None

    @model_validator(mode="after")
    def _order(self) -> SleepLogCreateRequest:
        if self.wake_at <= self.bed_at and (self.wake_at - self.bed_at).total_seconds() == 0:
            raise ValueError("wake_at must differ from bed_at")
        return self


class SleepLogOut(BaseModel):
    id: int
    client_id: UUID
    sleep_date: str
    bed_at: datetime
    wake_at: datetime
    duration_minutes: int
    duration_display: str
    source: SleepSource
    quality: SleepQuality | None = None
    quality_label: str | None = None
    session_id: int | None = None
    created_at: datetime
    updated_at: datetime
    created: bool = True


class SleepLogListResponse(BaseModel):
    total: int
    items: list[SleepLogOut]


class SleepSettingsUpdateRequest(BaseModel):
    client_id: UUID
    bed_time: str = Field(..., examples=["22:00"])
    alarm_time: str = Field(..., examples=["06:30"])
    repeat: SleepRepeatMode = SleepRepeatMode.EVERY_DAY
    weekdays: list[int] = Field(
        default_factory=lambda: [0, 1, 2, 3, 4, 5, 6],
        description="ISO weekdays Mon=0 … Sun=6 (used when repeat=every_week)",
    )
    sound_id: str = Field(default="bright_sunrise", max_length=64)

    @field_validator("bed_time", "alarm_time")
    @classmethod
    def _times(cls, value: str, info: ValidationInfo) -> str:
        return _validate_hhmm(value, info.field_name or "time")

    @field_validator("weekdays")
    @classmethod
    def _days(cls, value: list[int]) -> list[int]:
        cleaned = sorted({int(d) for d in value if 0 <= int(d) <= 6})
        if not cleaned:
            raise ValueError("weekdays must include at least one day 0–6")
        return cleaned

    @field_validator("sound_id")
    @classmethod
    def _sound(cls, value: str) -> str:
        text = value.strip().lower().replace(" ", "_")
        if not text or any(ord(c) < 32 for c in text):
            raise ValueError("invalid sound_id")
        return text[:64]

    @model_validator(mode="after")
    def _repeat_days(self) -> SleepSettingsUpdateRequest:
        if self.repeat == SleepRepeatMode.EVERY_DAY:
            self.weekdays = [0, 1, 2, 3, 4, 5, 6]
        elif self.repeat == SleepRepeatMode.ONLY_ONCE:
            self.weekdays = []
        return self


class SleepSettingsOut(BaseModel):
    client_id: UUID
    bed_time: str
    alarm_time: str
    repeat: SleepRepeatMode
    weekdays: list[int]
    sound_id: str
    sound_title: str
    updated_at: datetime | None = None


class SleepSoundOut(BaseModel):
    id: str
    title: str
    duration_seconds: int
    duration_display: str


class SleepChartPoint(BaseModel):
    date: str
    weekday: str
    hours: float
    minutes: int


class SleepWeekSummary(BaseModel):
    hours: int
    minutes: int
    total_minutes: int
    display: str


class SleepOverviewResponse(BaseModel):
    client_id: UUID
    has_records: bool = False
    week_total: SleepWeekSummary
    sleep_score: int | None = None
    chart: list[SleepChartPoint] = Field(default_factory=list)
    settings: SleepSettingsOut
    recent_logs: list[SleepLogOut] = Field(default_factory=list)
    active_session: "SleepSessionOut | None" = None


class SleepSessionStartRequest(BaseModel):
    client_id: UUID
    started_at: datetime | None = None


class SleepSessionWakeRequest(BaseModel):
    client_id: UUID
    ended_at: datetime | None = None


class SleepSessionRateRequest(BaseModel):
    client_id: UUID
    quality: SleepQuality


class SleepSessionOut(BaseModel):
    id: int
    client_id: UUID
    status: SleepSessionStatus
    started_at: datetime
    ended_at: datetime | None = None
    duration_seconds: int | None = None
    duration_display: str | None = None
    quality: SleepQuality | None = None
    quality_label: str | None = None
    log_id: int | None = None
    created_at: datetime
    updated_at: datetime
