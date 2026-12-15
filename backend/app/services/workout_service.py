"""Top-card workout CRUD service (ownership, orphan S3 cleanup, idempotency)."""

from __future__ import annotations

import logging
from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import func
from sqlalchemy.orm import Session, selectinload

from app.config import Settings, get_settings
from app.database.entities import Workout, WorkoutExercise
from app.schemas.workout import (
    WorkoutCreateRequest,
    WorkoutExerciseIn,
    WorkoutExerciseOut,
    WorkoutListResponse,
    WorkoutResponse,
    WorkoutSettings,
    WorkoutSummaryOut,
    WorkoutUpdateRequest,
)
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.s3_storage import delete_keys, key_from_public_url

logger = logging.getLogger(__name__)


class WorkoutNotFoundError(Exception):
    def __init__(self, workout_id: int) -> None:
        self.workout_id = workout_id
        super().__init__(f"Workout {workout_id} not found")


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _format_duration(seconds: int) -> str:
    minutes, secs = divmod(max(0, seconds), 60)
    return f"{minutes:02d}:{secs:02d}"


def _collect_media_urls(row: Workout) -> list[str]:
    urls: list[str] = []
    if row.thumbnail_url:
        urls.append(row.thumbnail_url)
    if row.video_url:
        urls.append(row.video_url)
    for ex in row.exercises or []:
        if ex.thumbnail_url:
            urls.append(ex.thumbnail_url)
        if ex.video_url:
            urls.append(ex.video_url)
    return urls


def _keys_from_urls(urls: list[str], settings: Settings) -> list[str]:
    keys: list[str] = []
    for url in urls:
        key = key_from_public_url(url, settings)
        if key:
            keys.append(key)
    return keys


def _build_exercise_rows(
    workout_id: int | None,
    exercises: list[WorkoutExerciseIn],
    *,
    thumbnail_urls: dict[int, str] | None = None,
    video_urls: dict[int, str] | None = None,
) -> list[WorkoutExercise]:
    thumbs = thumbnail_urls or {}
    videos = video_urls or {}
    rows: list[WorkoutExercise] = []
    for index, item in enumerate(exercises):
        order = item.sort_order if item.sort_order is not None else index
        rows.append(
            WorkoutExercise(
                workout_id=workout_id,  # type: ignore[arg-type]
                sort_order=order,
                name=item.name,
                duration_seconds=item.duration_seconds,
                thumbnail_url=thumbs.get(index),
                video_url=videos.get(index),
                instructions=list(item.instructions),
                focus_areas=list(item.focus_areas),
                common_mistakes=list(item.common_mistakes),
                breathing_tips=list(item.breathing_tips),
            )
        )
    seen: set[int] = set()
    for i, row in enumerate(sorted(rows, key=lambda r: r.sort_order)):
        if row.sort_order in seen:
            row.sort_order = i
        seen.add(row.sort_order)
    return sorted(rows, key=lambda r: r.sort_order)


def _to_response(row: Workout) -> WorkoutResponse:
    settings = WorkoutSettings.model_validate(row.settings_json or {})
    exercises = [
        WorkoutExerciseOut(
            id=ex.id,
            sort_order=ex.sort_order,
            name=ex.name,
            duration_seconds=ex.duration_seconds,
            duration_display=_format_duration(ex.duration_seconds),
            thumbnail_url=ex.thumbnail_url,
            video_url=ex.video_url,
            instructions=list(ex.instructions or []),
            focus_areas=list(ex.focus_areas or []),
            common_mistakes=list(ex.common_mistakes or []),
            breathing_tips=list(ex.breathing_tips or []),
        )
        for ex in sorted(row.exercises, key=lambda e: e.sort_order)
    ]
    return WorkoutResponse(
        id=row.id,
        client_id=UUID(row.client_id) if row.client_id else None,
        title=row.title,
        duration_minutes=row.duration_minutes,
        calories_kcal=row.calories_kcal,
        exercise_count=len(exercises),
        thumbnail_url=row.thumbnail_url,
        video_url=row.video_url,
        category=row.category,
        settings=settings,
        exercises=exercises,
        created_at=row.created_at,
        updated_at=row.updated_at,
    )


def _to_summary(row: Workout) -> WorkoutSummaryOut:
    count = len(row.exercises) if row.exercises is not None else 0
    return WorkoutSummaryOut(
        id=row.id,
        client_id=UUID(row.client_id) if row.client_id else None,
        title=row.title,
        duration_minutes=row.duration_minutes,
        calories_kcal=row.calories_kcal,
        exercise_count=count,
        thumbnail_url=row.thumbnail_url,
        video_url=row.video_url,
        category=row.category,
        created_at=row.created_at,
        updated_at=row.updated_at,
    )


def get_idempotent_response(
    db: Session,
    *,
    scope: str,
    idem_key: str,
    client_id: UUID | str | None = None,
) -> WorkoutResponse | None:
    """Tenant-scoped idempotency lookup (delegates to the generic cache)."""
    cached = get_cached_response(
        db,
        scope=scope,
        idem_key=idem_key,
        model=WorkoutResponse,
        client_id=client_id,
    )
    return cached  # type: ignore[return-value]


def store_idempotent_response(
    db: Session,
    *,
    scope: str,
    idem_key: str,
    client_id: UUID | str | None,
    response: WorkoutResponse,
    settings: Settings | None = None,
) -> None:
    settings = settings or get_settings()
    store_cached_response(
        db,
        scope=scope,
        idem_key=idem_key,
        client_id=client_id,
        response=response,
        ttl_hours=settings.workout_idempotency_ttl_hours,
        status_code=201,
        settings=settings,
    )


def create_workout(
    db: Session,
    payload: WorkoutCreateRequest,
    *,
    thumbnail_url: str | None = None,
    video_url: str | None = None,
    exercise_thumbnail_urls: dict[int, str] | None = None,
    exercise_video_urls: dict[int, str] | None = None,
    settings: Settings | None = None,
) -> WorkoutResponse:
    settings = settings or get_settings()
    workout_settings = payload.settings.model_copy(
        update={
            "rest_timer_seconds": payload.settings.rest_timer_seconds
            if payload.settings.rest_timer_seconds is not None
            else settings.workout_default_rest_seconds,
            "countdown_seconds": payload.settings.countdown_seconds
            if payload.settings.countdown_seconds is not None
            else settings.workout_default_countdown_seconds,
        }
    )

    row = Workout(
        client_id=str(payload.client_id),
        title=payload.title,
        duration_minutes=payload.duration_minutes,
        calories_kcal=payload.calories_kcal,
        thumbnail_url=thumbnail_url,
        video_url=video_url,
        category=payload.category,
        settings_json=workout_settings.model_dump(mode="json"),
    )
    db.add(row)
    try:
        db.flush()
        for ex in _build_exercise_rows(
            row.id,
            payload.exercises,
            thumbnail_urls=exercise_thumbnail_urls,
            video_urls=exercise_video_urls,
        ):
            db.add(ex)
        db.commit()
    except Exception:
        db.rollback()
        # Compensating delete for media already uploaded
        orphan_urls = [u for u in [thumbnail_url, video_url] if u]
        orphan_urls.extend((exercise_thumbnail_urls or {}).values())
        orphan_urls.extend((exercise_video_urls or {}).values())
        delete_keys(_keys_from_urls(orphan_urls, settings), settings)
        raise

    db.refresh(row)
    logger.info("Workout created id=%s title=%s", row.id, row.title)
    return _to_response(row)


def get_workout_row(db: Session, workout_id: int) -> Workout:
    row = (
        db.query(Workout)
        .options(selectinload(Workout.exercises))
        .filter(Workout.id == workout_id)
        .first()
    )
    if row is None:
        raise WorkoutNotFoundError(workout_id)
    return row


def update_workout(
    db: Session,
    workout_id: int,
    payload: WorkoutUpdateRequest | None,
    *,
    thumbnail_url: str | None = None,
    video_url: str | None = None,
    clear_thumbnail: bool = False,
    clear_video: bool = False,
    exercise_thumbnail_urls: dict[int, str] | None = None,
    exercise_video_urls: dict[int, str] | None = None,
    settings: Settings | None = None,
) -> WorkoutResponse:
    settings = settings or get_settings()
    row = get_workout_row(db, workout_id)

    payload = payload or WorkoutUpdateRequest()
    has_meta = any(
        v is not None
        for v in (
            payload.title,
            payload.duration_minutes,
            payload.calories_kcal,
            payload.category,
            payload.settings,
            payload.exercises,
        )
    )
    has_media = bool(
        thumbnail_url
        or video_url
        or clear_thumbnail
        or clear_video
        or exercise_thumbnail_urls
        or exercise_video_urls
    )
    if not has_meta and not has_media:
        raise ValueError("Provide at least one field or media file to update")

    stale_urls: list[str] = []

    if payload.title is not None:
        row.title = payload.title
    if payload.duration_minutes is not None:
        row.duration_minutes = payload.duration_minutes
    if payload.calories_kcal is not None:
        row.calories_kcal = payload.calories_kcal
    if payload.category is not None:
        row.category = payload.category
    if payload.settings is not None:
        row.settings_json = payload.settings.model_dump(mode="json")

    if clear_thumbnail:
        if row.thumbnail_url:
            stale_urls.append(row.thumbnail_url)
        row.thumbnail_url = None
    elif thumbnail_url is not None:
        if row.thumbnail_url and row.thumbnail_url != thumbnail_url:
            stale_urls.append(row.thumbnail_url)
        row.thumbnail_url = thumbnail_url
    if clear_video:
        if row.video_url:
            stale_urls.append(row.video_url)
        row.video_url = None
    elif video_url is not None:
        if row.video_url and row.video_url != video_url:
            stale_urls.append(row.video_url)
        row.video_url = video_url

    if payload.exercises is not None:
        stale_urls.extend(_collect_media_urls(row))
        # Avoid double-counting card-level URLs already handled above
        row.exercises.clear()
        db.flush()
        for ex in _build_exercise_rows(
            row.id,
            payload.exercises,
            thumbnail_urls=exercise_thumbnail_urls,
            video_urls=exercise_video_urls,
        ):
            db.add(ex)
    elif exercise_thumbnail_urls or exercise_video_urls:
        ordered = sorted(row.exercises, key=lambda e: e.sort_order)
        for index, ex in enumerate(ordered):
            if exercise_thumbnail_urls and index in exercise_thumbnail_urls:
                new_url = exercise_thumbnail_urls[index]
                if ex.thumbnail_url and ex.thumbnail_url != new_url:
                    stale_urls.append(ex.thumbnail_url)
                ex.thumbnail_url = new_url
            if exercise_video_urls and index in exercise_video_urls:
                new_url = exercise_video_urls[index]
                if ex.video_url and ex.video_url != new_url:
                    stale_urls.append(ex.video_url)
                ex.video_url = new_url

    try:
        db.commit()
    except Exception:
        db.rollback()
        # New uploads that never got committed should be cleaned by caller;
        # do not delete stale yet.
        raise

    db.refresh(row)
    # After successful commit, delete replaced S3 objects
    keep = set(_collect_media_urls(row))
    to_delete = [u for u in stale_urls if u not in keep]
    delete_keys(_keys_from_urls(to_delete, settings), settings)

    logger.info("Workout updated id=%s", row.id)
    return _to_response(row)


def delete_workout(
    db: Session,
    workout_id: int,
    *,
    settings: Settings | None = None,
) -> None:
    settings = settings or get_settings()
    row = get_workout_row(db, workout_id)
    media_urls = _collect_media_urls(row)
    db.delete(row)
    db.commit()
    delete_keys(_keys_from_urls(media_urls, settings), settings)
    logger.info("Workout deleted id=%s", workout_id)


def list_workouts(
    db: Session,
    *,
    client_id: UUID | None = None,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> WorkoutListResponse:
    settings = settings or get_settings()
    max_limit = settings.workout_list_max_limit
    default_limit = settings.workout_list_default_limit
    take = default_limit if limit is None else min(max(1, limit), max_limit)
    skip = max(0, offset)

    # Slim list: load exercises only for count (selectin) — avoid huge nested payloads
    base = db.query(Workout)
    if client_id is not None:
        base = base.filter(Workout.client_id == str(client_id))
    else:
        # Public catalog only — never list other users' private/custom workouts
        base = base.filter(
            Workout.is_custom.is_(False),
            Workout.client_id.is_(None),
        )

    total = base.with_entities(func.count(Workout.id)).scalar() or 0
    rows = (
        base.options(selectinload(Workout.exercises))
        .order_by(Workout.created_at.desc(), Workout.id.desc())
        .offset(skip)
        .limit(take)
        .all()
    )
    return WorkoutListResponse(
        total=int(total),
        items=[_to_summary(r) for r in rows],
    )


def get_workout(db: Session, workout_id: int) -> WorkoutResponse:
    return _to_response(get_workout_row(db, workout_id))
