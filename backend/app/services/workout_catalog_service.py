"""Workout discovery, exercise library, custom builder, prefs, sessions."""

from __future__ import annotations

import logging
from datetime import datetime, timezone
from uuid import UUID

from sqlalchemy import func, or_
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, selectinload

from app.config import Settings, get_settings
from app.database.entities import Exercise, Workout, WorkoutExercise, WorkoutPrefs, WorkoutSession
from app.schemas.workout import WorkoutResponse, WorkoutSettings
from app.schemas.workout_catalog import (
    FOCUS_AREA_LABELS,
    FocusAreaId,
    FocusAreaOut,
    CustomWorkoutCreateRequest,
    ExerciseDetailOut,
    ExerciseListResponse,
    ExerciseSummaryOut,
    WorkoutCardOut,
    WorkoutHomeResponse,
    WorkoutMusicOut,
    WorkoutPrefsOut,
    WorkoutPrefsUpdateRequest,
    WorkoutSessionCompleteRequest,
    WorkoutSessionOut,
    WorkoutSessionStartRequest,
)
from app.services.workout_service import _to_response

logger = logging.getLogger(__name__)

WORKOUT_MUSIC: tuple[WorkoutMusicOut, ...] = (
    WorkoutMusicOut(
        id="bright_sunrise",
        title="Bright Sunrise",
        duration_seconds=70,
        duration_display="01:10",
        url=None,
    ),
    WorkoutMusicOut(
        id="night_sunrise",
        title="Night Sunrise",
        duration_seconds=95,
        duration_display="01:35",
        url=None,
    ),
    WorkoutMusicOut(
        id="power_pulse",
        title="Power Pulse",
        duration_seconds=120,
        duration_display="02:00",
        url=None,
    ),
)
_MUSIC_BY_ID = {m.id: m for m in WORKOUT_MUSIC}

_FOCUS_ICONS: dict[str, str | None] = {f.value: None for f in FocusAreaId}

_SEED_EXERCISES: tuple[dict, ...] = (
    {
        "name": "Barbell Bench Press",
        "focus": "chest",
        "default_sets": 3,
        "default_reps": 12,
        "duration_seconds": 45,
        "equipment": ["Barbell", "Bench"],
        "instructions": [
            "Lie flat on the bench with feet planted.",
            "Lower the bar slowly to mid-chest.",
            "Press upward until arms are extended.",
        ],
        "focus_areas": ["Pectorals", "Triceps", "Anterior deltoids"],
        "common_mistakes": [
            "Flaring the elbows too wide",
            "Lifting the hips off the bench",
        ],
        "breathing_tips": [
            "Inhale as you lower the barbell",
            "Exhale as you press up",
        ],
    },
    {
        "name": "Push Ups",
        "focus": "chest",
        "default_sets": 3,
        "default_reps": 15,
        "duration_seconds": 40,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Place hands shoulder-width apart.",
            "Lower chest toward the floor.",
            "Press back to start.",
        ],
        "focus_areas": ["Pectorals", "Triceps", "Core"],
        "common_mistakes": ["Sagging hips", "Partial range of motion"],
        "breathing_tips": ["Inhale down", "Exhale up"],
    },
    {
        "name": "Crunches",
        "focus": "abs",
        "default_sets": 3,
        "default_reps": 20,
        "duration_seconds": 35,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Lie on your back with knees bent.",
            "Curl shoulders toward hips.",
            "Lower with control.",
        ],
        "focus_areas": ["Rectus abdominis"],
        "common_mistakes": ["Pulling on the neck"],
        "breathing_tips": ["Exhale on the crunch"],
    },
    {
        "name": "Plank Hold",
        "focus": "abs",
        "default_sets": 3,
        "default_reps": 1,
        "duration_seconds": 40,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Support on forearms and toes.",
            "Keep body in a straight line.",
            "Hold for the timed interval.",
        ],
        "focus_areas": ["Core", "Shoulders"],
        "common_mistakes": ["Hips too high or low"],
        "breathing_tips": ["Steady breathing throughout"],
    },
    {
        "name": "Bodyweight Squats",
        "focus": "legs",
        "default_sets": 3,
        "default_reps": 15,
        "duration_seconds": 40,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Feet shoulder-width apart.",
            "Sit hips back and down.",
            "Drive through heels to stand.",
        ],
        "focus_areas": ["Quads", "Glutes"],
        "common_mistakes": ["Knees caving inward"],
        "breathing_tips": ["Inhale down", "Exhale up"],
    },
    {
        "name": "Jumping Jacks",
        "focus": "full_body",
        "default_sets": 2,
        "default_reps": 30,
        "duration_seconds": 30,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Jump feet out while raising arms.",
            "Return to start and repeat.",
        ],
        "focus_areas": ["Full body", "Cardio"],
        "common_mistakes": ["Landing hard on heels"],
        "breathing_tips": ["Rhythmic breathing"],
    },
    {
        "name": "Arm Circles",
        "focus": "arms",
        "default_sets": 2,
        "default_reps": 20,
        "duration_seconds": 30,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Extend arms to the sides.",
            "Make controlled circles forward then reverse.",
        ],
        "focus_areas": ["Shoulders", "Arms"],
        "common_mistakes": ["Shrugging shoulders"],
        "breathing_tips": ["Relaxed breathing"],
    },
    {
        "name": "Superman Hold",
        "focus": "back",
        "default_sets": 3,
        "default_reps": 10,
        "duration_seconds": 35,
        "equipment": ["Bodyweight"],
        "instructions": [
            "Lie face down.",
            "Lift arms and legs off the floor.",
            "Hold briefly then lower.",
        ],
        "focus_areas": ["Lower back", "Glutes"],
        "common_mistakes": ["Overextending the neck"],
        "breathing_tips": ["Exhale as you lift"],
    },
)


class ExerciseNotFoundError(Exception):
    pass


class WorkoutSessionNotFoundError(Exception):
    pass


class WorkoutSessionConflictError(Exception):
    pass


class CustomWorkoutQuotaError(Exception):
    pass


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _as_aware(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def list_music() -> list[WorkoutMusicOut]:
    return list(WORKOUT_MUSIC)


def list_focus_areas() -> list[FocusAreaOut]:
    order = [
        FocusAreaId.CHEST,
        FocusAreaId.ABS,
        FocusAreaId.BACK,
        FocusAreaId.ARMS,
        FocusAreaId.LEGS,
    ]
    return [
        FocusAreaOut(
            id=f,
            label=FOCUS_AREA_LABELS[f],
            icon_url=_FOCUS_ICONS.get(f.value),
        )
        for f in order
    ]


def _focus_label(focus: str) -> str:
    try:
        return FOCUS_AREA_LABELS[FocusAreaId(focus)]
    except ValueError:
        return focus.replace("_", " ").title()


def _to_exercise_summary(row: Exercise) -> ExerciseSummaryOut:
    return ExerciseSummaryOut(
        id=row.id,
        name=row.name,
        focus=row.focus,
        focus_label=_focus_label(row.focus),
        sets=row.default_sets,
        reps=row.default_reps,
        sets_reps_display=f"{row.default_sets}x{row.default_reps}",
        duration_seconds=row.duration_seconds,
        thumbnail_url=row.thumbnail_url,
        video_url=row.video_url,
    )


def _to_exercise_detail(row: Exercise) -> ExerciseDetailOut:
    base = _to_exercise_summary(row)
    return ExerciseDetailOut(
        **base.model_dump(),
        muscle_diagram_url=row.muscle_diagram_url,
        equipment=list(row.equipment or []),
        instructions=list(row.instructions or []),
        focus_areas=list(row.focus_areas or []),
        common_mistakes=list(row.common_mistakes or []),
        breathing_tips=list(row.breathing_tips or []),
    )


def create_exercise(
    db: Session,
    *,
    name: str,
    focus: str = "full_body",
    default_sets: int = 3,
    default_reps: int = 12,
    duration_seconds: int = 30,
    equipment: list[str] | None = None,
    instructions: list[str] | None = None,
    focus_areas: list[str] | None = None,
    common_mistakes: list[str] | None = None,
    breathing_tips: list[str] | None = None,
    thumbnail_url: str | None = None,
    video_url: str | None = None,
    muscle_diagram_url: str | None = None,
    is_builtin: bool = True,
) -> ExerciseDetailOut:
    """Create a library exercise (admin catalog)."""
    text = " ".join((name or "").strip().split())
    if not text:
        raise ValueError("name is required")
    focus_norm = (focus or "full_body").strip().lower().replace(" ", "_")
    row = Exercise(
        name=text[:160],
        focus=focus_norm[:32] or "full_body",
        default_sets=max(1, min(int(default_sets), 50)),
        default_reps=max(1, min(int(default_reps), 500)),
        duration_seconds=max(1, min(int(duration_seconds), 3600)),
        equipment=list(equipment or []),
        instructions=list(instructions or []),
        focus_areas=list(focus_areas or []),
        common_mistakes=list(common_mistakes or []),
        breathing_tips=list(breathing_tips or []),
        thumbnail_url=thumbnail_url,
        video_url=video_url,
        muscle_diagram_url=muscle_diagram_url,
        is_builtin=bool(is_builtin),
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    logger.info("Exercise created id=%s name=%s", row.id, row.name)
    return _to_exercise_detail(row)


def delete_exercise(db: Session, exercise_id: int) -> None:
    row = db.query(Exercise).filter(Exercise.id == exercise_id).first()
    if row is None:
        raise ExerciseNotFoundError()
    db.delete(row)
    db.commit()
    logger.info("Exercise deleted id=%s", exercise_id)


def _to_card(row: Workout) -> WorkoutCardOut:
    return WorkoutCardOut(
        id=row.id,
        title=row.title,
        duration_minutes=row.duration_minutes,
        calories_kcal=row.calories_kcal,
        level=row.level,
        category=row.category,
        focus=row.focus,
        thumbnail_url=row.thumbnail_url,
        is_warmup=bool(row.is_warmup),
        is_custom=bool(row.is_custom),
        is_featured=bool(row.is_featured),
        exercise_count=len(row.exercises or []),
    )


def ensure_workout_catalog(db: Session) -> None:
    """Seed builtin exercises + a few featured/warmup workouts.

    Only seeds when the exercise table is empty so admin deletes stick
    across restarts (missing seed names are not re-inserted).
    """
    total_ex = db.query(func.count(Exercise.id)).scalar() or 0
    if int(total_ex) == 0:
        for spec in _SEED_EXERCISES:
            db.add(
                Exercise(
                    name=spec["name"],
                    focus=spec["focus"],
                    default_sets=spec["default_sets"],
                    default_reps=spec["default_reps"],
                    duration_seconds=spec["duration_seconds"],
                    equipment=list(spec["equipment"]),
                    instructions=list(spec["instructions"]),
                    focus_areas=list(spec["focus_areas"]),
                    common_mistakes=list(spec["common_mistakes"]),
                    breathing_tips=list(spec["breathing_tips"]),
                    is_builtin=True,
                )
            )
        db.commit()
        logger.info("Seeded builtin exercises")

    featured = (
        db.query(func.count(Workout.id)).filter(Workout.is_featured.is_(True)).scalar()
        or 0
    )
    if int(featured) > 0:
        return

    exercises = db.query(Exercise).filter(Exercise.is_builtin.is_(True)).all()
    by_focus: dict[str, list[Exercise]] = {}
    for ex in exercises:
        by_focus.setdefault(ex.focus, []).append(ex)

    def _make_workout(
        *,
        title: str,
        focus: str,
        category: str,
        level: str,
        is_warmup: bool,
        is_featured: bool,
        pick: list[Exercise],
        minutes: int,
        kcal: int,
    ) -> None:
        if not pick:
            return
        w = Workout(
            client_id=None,
            title=title,
            duration_minutes=minutes,
            calories_kcal=kcal,
            category=category,
            focus=focus,
            level=level,
            is_warmup=is_warmup,
            is_custom=False,
            is_featured=is_featured,
            settings_json=WorkoutSettings().model_dump(mode="json"),
        )
        db.add(w)
        db.flush()
        for i, ex in enumerate(pick):
            db.add(
                WorkoutExercise(
                    workout_id=w.id,
                    exercise_id=ex.id,
                    sort_order=i,
                    name=ex.name,
                    duration_seconds=ex.duration_seconds,
                    sets=ex.default_sets,
                    reps=ex.default_reps,
                    instructions=list(ex.instructions or []),
                    focus_areas=list(ex.focus_areas or []),
                    common_mistakes=list(ex.common_mistakes or []),
                    breathing_tips=list(ex.breathing_tips or []),
                )
            )

    chest = by_focus.get("chest", [])[:2]
    abs_ex = by_focus.get("abs", [])[:2]
    full = (by_focus.get("full_body", []) + by_focus.get("legs", []))[:3]
    warm = (by_focus.get("arms", []) + by_focus.get("full_body", []))[:3]

    _make_workout(
        title="Lose Belly Fat",
        focus="abs",
        category="abs",
        level="beginner",
        is_warmup=False,
        is_featured=True,
        pick=abs_ex or full,
        minutes=15,
        kcal=180,
    )
    _make_workout(
        title="Chest Workout",
        focus="chest",
        category="chest",
        level="intermediate",
        is_warmup=False,
        is_featured=True,
        pick=chest or full,
        minutes=25,
        kcal=412,
    )
    _make_workout(
        title="Full Body HIIT",
        focus="full_body",
        category="hiit",
        level="advanced",
        is_warmup=False,
        is_featured=True,
        pick=full or chest,
        minutes=20,
        kcal=320,
    )
    _make_workout(
        title="Before Workout Warmup",
        focus="full_body",
        category="warmup",
        level="easy",
        is_warmup=True,
        is_featured=True,
        pick=warm or full,
        minutes=10,
        kcal=80,
    )
    db.commit()
    logger.info("Seeded featured workouts")


def get_home(db: Session) -> WorkoutHomeResponse:
    ensure_workout_catalog(db)
    pick = (
        db.query(Workout)
        .options(selectinload(Workout.exercises))
        .filter(
            Workout.is_featured.is_(True),
            Workout.is_warmup.is_(False),
            Workout.is_custom.is_(False),
        )
        .order_by(Workout.id.asc())
        .limit(10)
        .all()
    )
    warmups = (
        db.query(Workout)
        .options(selectinload(Workout.exercises))
        .filter(Workout.is_warmup.is_(True))
        .order_by(Workout.id.asc())
        .limit(10)
        .all()
    )
    return WorkoutHomeResponse(
        focus_areas=list_focus_areas(),
        pick_for_you=[_to_card(w) for w in pick],
        warmups=[_to_card(w) for w in warmups],
    )


def list_exercises(
    db: Session,
    *,
    focus: str | None = None,
    q: str | None = None,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> ExerciseListResponse:
    settings = settings or get_settings()
    ensure_workout_catalog(db)
    take = (
        settings.workout_exercise_list_default_limit
        if limit is None
        else min(max(1, limit), settings.workout_exercise_list_max_limit)
    )
    skip = max(0, offset)
    query = db.query(Exercise)
    if focus:
        query = query.filter(Exercise.focus == focus.strip().lower())
    if q:
        pattern = f"%{q.strip().lower()}%"
        query = query.filter(func.lower(Exercise.name).like(pattern))
    total = query.with_entities(func.count(Exercise.id)).scalar() or 0
    rows = (
        query.order_by(Exercise.name.asc(), Exercise.id.asc())
        .offset(skip)
        .limit(take)
        .all()
    )
    return ExerciseListResponse(
        total=int(total), items=[_to_exercise_summary(r) for r in rows]
    )


def get_exercise(db: Session, exercise_id: int) -> ExerciseDetailOut:
    ensure_workout_catalog(db)
    row = db.query(Exercise).filter(Exercise.id == exercise_id).first()
    if row is None:
        raise ExerciseNotFoundError()
    return _to_exercise_detail(row)


def create_custom_workout(
    db: Session,
    payload: CustomWorkoutCreateRequest,
    *,
    settings: Settings | None = None,
) -> WorkoutResponse:
    settings = settings or get_settings()
    ensure_workout_catalog(db)
    cid = str(payload.client_id)
    count = (
        db.query(func.count(Workout.id))
        .filter(Workout.client_id == cid, Workout.is_custom.is_(True))
        .scalar()
        or 0
    )
    if int(count) >= settings.workout_max_custom_per_client:
        raise CustomWorkoutQuotaError(
            f"At most {settings.workout_max_custom_per_client} custom workouts per client"
        )

    rows = (
        db.query(Exercise)
        .filter(Exercise.id.in_(payload.exercise_ids))
        .all()
    )
    by_id = {r.id: r for r in rows}
    missing = [i for i in payload.exercise_ids if i not in by_id]
    if missing:
        raise ExerciseNotFoundError()

    ordered = [by_id[i] for i in payload.exercise_ids]
    total_seconds = sum(ex.duration_seconds for ex in ordered)
    minutes = max(1, (total_seconds + 59) // 60)
    # Rough kcal estimate
    kcal = max(20, int(minutes * 8))

    workout_settings = payload.settings or WorkoutSettings(
        rest_timer_seconds=settings.workout_default_rest_seconds,
        countdown_seconds=settings.workout_default_countdown_seconds,
    )
    focus = ordered[0].focus if ordered else "full_body"
    w = Workout(
        client_id=cid,
        title=payload.title,
        duration_minutes=minutes,
        calories_kcal=kcal,
        category="custom",
        focus=focus,
        level="beginner",
        is_warmup=False,
        is_custom=True,
        is_featured=False,
        settings_json=workout_settings.model_dump(mode="json"),
    )
    db.add(w)
    db.flush()
    for i, ex in enumerate(ordered):
        db.add(
            WorkoutExercise(
                workout_id=w.id,
                exercise_id=ex.id,
                sort_order=i,
                name=ex.name,
                duration_seconds=ex.duration_seconds,
                sets=ex.default_sets,
                reps=ex.default_reps,
                thumbnail_url=ex.thumbnail_url,
                video_url=ex.video_url,
                instructions=list(ex.instructions or []),
                focus_areas=list(ex.focus_areas or []),
                common_mistakes=list(ex.common_mistakes or []),
                breathing_tips=list(ex.breathing_tips or []),
            )
        )
    db.commit()
    db.refresh(w)
    logger.info("Custom workout created id=%s client=%s", w.id, cid)
    return _to_response(w)


def list_my_custom_workouts(
    db: Session,
    *,
    client_id: UUID,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> list[WorkoutCardOut]:
    settings = settings or get_settings()
    take = (
        settings.workout_list_default_limit
        if limit is None
        else min(max(1, limit), settings.workout_list_max_limit)
    )
    rows = (
        db.query(Workout)
        .options(selectinload(Workout.exercises))
        .filter(Workout.client_id == str(client_id), Workout.is_custom.is_(True))
        .order_by(Workout.created_at.desc(), Workout.id.desc())
        .offset(max(0, offset))
        .limit(take)
        .all()
    )
    return [_to_card(r) for r in rows]


def filter_catalog_workouts(
    db: Session,
    *,
    category: str | None = None,
    focus: str | None = None,
    q: str | None = None,
    warmups_only: bool = False,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> list[WorkoutCardOut]:
    settings = settings or get_settings()
    ensure_workout_catalog(db)
    take = (
        settings.workout_list_default_limit
        if limit is None
        else min(max(1, limit), settings.workout_list_max_limit)
    )
    query = db.query(Workout).options(selectinload(Workout.exercises)).filter(
        Workout.is_custom.is_(False)
    )
    if warmups_only:
        query = query.filter(Workout.is_warmup.is_(True))
    else:
        # Discovery list excludes warmups unless explicitly requested
        if category and category.strip().lower() == "warmup":
            query = query.filter(Workout.is_warmup.is_(True))
        elif category and category.strip().lower() != "all":
            query = query.filter(
                or_(
                    func.lower(Workout.category) == category.strip().lower(),
                    func.lower(Workout.focus) == category.strip().lower(),
                )
            )
            query = query.filter(Workout.is_warmup.is_(False))
        else:
            query = query.filter(Workout.is_warmup.is_(False))
    if focus:
        query = query.filter(func.lower(Workout.focus) == focus.strip().lower())
    if q:
        pattern = f"%{q.strip().lower()}%"
        query = query.filter(func.lower(Workout.title).like(pattern))
    rows = (
        query.order_by(Workout.is_featured.desc(), Workout.id.asc())
        .offset(max(0, offset))
        .limit(take)
        .all()
    )
    return [_to_card(r) for r in rows]


def get_prefs(db: Session, client_id: UUID, *, settings: Settings | None = None) -> WorkoutPrefsOut:
    settings = settings or get_settings()
    row = db.query(WorkoutPrefs).filter(WorkoutPrefs.client_id == str(client_id)).first()
    if row is None:
        music = WORKOUT_MUSIC[0]
        return WorkoutPrefsOut(
            client_id=client_id,
            voice_enabled=True,
            voice_volume=0.8,
            music_id=music.id,
            music_title=music.title,
            music_volume=0.5,
            mute=False,
            auto_counting_enabled=False,
            rest_timer_seconds=settings.workout_default_rest_seconds,
            countdown_seconds=settings.workout_default_countdown_seconds,
            updated_at=None,
        )
    music = _MUSIC_BY_ID.get(row.music_id) or WORKOUT_MUSIC[0]
    return WorkoutPrefsOut(
        client_id=client_id,
        voice_enabled=row.voice_enabled,
        voice_volume=row.voice_volume,
        music_id=row.music_id,
        music_title=music.title,
        music_volume=row.music_volume,
        mute=row.mute,
        auto_counting_enabled=row.auto_counting_enabled,
        rest_timer_seconds=row.rest_timer_seconds,
        countdown_seconds=row.countdown_seconds,
        updated_at=row.updated_at,
    )


def upsert_prefs(
    db: Session,
    payload: WorkoutPrefsUpdateRequest,
) -> WorkoutPrefsOut:
    if payload.music_id not in _MUSIC_BY_ID:
        raise ValueError(
            f"Unknown music_id '{payload.music_id}'. Allowed: {', '.join(_MUSIC_BY_ID)}"
        )
    cid = str(payload.client_id)
    row = db.query(WorkoutPrefs).filter(WorkoutPrefs.client_id == cid).first()
    if row is None:
        row = WorkoutPrefs(client_id=cid)
        db.add(row)
    row.voice_enabled = payload.voice_enabled
    row.voice_volume = payload.voice_volume
    row.music_id = payload.music_id
    row.music_volume = payload.music_volume
    row.mute = payload.mute
    row.auto_counting_enabled = payload.auto_counting_enabled
    row.rest_timer_seconds = payload.rest_timer_seconds
    row.countdown_seconds = payload.countdown_seconds
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        row = db.query(WorkoutPrefs).filter(WorkoutPrefs.client_id == cid).first()
        if row is None:
            raise
        row.voice_enabled = payload.voice_enabled
        row.voice_volume = payload.voice_volume
        row.music_id = payload.music_id
        row.music_volume = payload.music_volume
        row.mute = payload.mute
        row.auto_counting_enabled = payload.auto_counting_enabled
        row.rest_timer_seconds = payload.rest_timer_seconds
        row.countdown_seconds = payload.countdown_seconds
        db.commit()
    db.refresh(row)
    return get_prefs(db, payload.client_id)


def start_session(
    db: Session,
    payload: WorkoutSessionStartRequest,
) -> tuple[WorkoutSessionOut, bool]:
    """Start or resume a session. Returns (session, created)."""
    workout = db.query(Workout).filter(Workout.id == payload.workout_id).first()
    if workout is None:
        from app.services.workout_service import WorkoutNotFoundError

        raise WorkoutNotFoundError(payload.workout_id)

    # Resume existing active session for same workout
    existing = (
        db.query(WorkoutSession)
        .filter(
            WorkoutSession.client_id == str(payload.client_id),
            WorkoutSession.workout_id == payload.workout_id,
            WorkoutSession.status == "active",
        )
        .order_by(WorkoutSession.started_at.desc())
        .first()
    )
    if existing is not None:
        return (
            WorkoutSessionOut(
                id=existing.id,
                client_id=UUID(existing.client_id),
                workout_id=existing.workout_id,
                workout_title=workout.title,
                status=existing.status,
                started_at=existing.started_at,
                ended_at=existing.ended_at,
                duration_seconds=existing.duration_seconds,
                calories_kcal=existing.calories_kcal,
                exercises_completed=existing.exercises_completed,
            ),
            False,
        )

    row = WorkoutSession(
        client_id=str(payload.client_id),
        workout_id=payload.workout_id,
        status="active",
        started_at=_utcnow(),
    )
    db.add(row)
    try:
        db.commit()
    except IntegrityError:
        # Concurrent start (unique partial index on active) -> return the winner.
        db.rollback()
        winner = (
            db.query(WorkoutSession)
            .filter(
                WorkoutSession.client_id == str(payload.client_id),
                WorkoutSession.workout_id == payload.workout_id,
                WorkoutSession.status == "active",
            )
            .order_by(WorkoutSession.started_at.desc())
            .first()
        )
        if winner is None:
            raise
        return (
            WorkoutSessionOut(
                id=winner.id,
                client_id=UUID(winner.client_id),
                workout_id=winner.workout_id,
                workout_title=workout.title,
                status=winner.status,
                started_at=winner.started_at,
                ended_at=winner.ended_at,
                duration_seconds=winner.duration_seconds,
                calories_kcal=winner.calories_kcal,
                exercises_completed=winner.exercises_completed,
            ),
            False,
        )
    db.refresh(row)
    logger.info("Workout session started id=%s workout=%s", row.id, payload.workout_id)
    return (
        WorkoutSessionOut(
            id=row.id,
            client_id=UUID(row.client_id),
            workout_id=row.workout_id,
            workout_title=workout.title,
            status=row.status,
            started_at=row.started_at,
            ended_at=row.ended_at,
            duration_seconds=row.duration_seconds,
            calories_kcal=row.calories_kcal,
            exercises_completed=row.exercises_completed,
        ),
        True,
    )


def complete_session(
    db: Session,
    session_id: int,
    payload: WorkoutSessionCompleteRequest,
    *,
    settings: Settings | None = None,
) -> WorkoutSessionOut:
    settings = settings or get_settings()
    row = (
        db.query(WorkoutSession)
        .filter(
            WorkoutSession.id == session_id,
            WorkoutSession.client_id == str(payload.client_id),
        )
        .first()
    )
    if row is None:
        raise WorkoutSessionNotFoundError()
    if row.status != "active":
        raise WorkoutSessionConflictError("Session is not active")

    ended = _as_aware(payload.ended_at) if payload.ended_at else _utcnow()
    started = _as_aware(row.started_at)
    if ended < started:
        raise ValueError("ended_at cannot be before started_at")
    duration = payload.duration_seconds
    if duration is None:
        duration = int((ended - started).total_seconds())
    max_seconds = int(settings.workout_max_session_hours * 3600)
    if duration > max_seconds:
        raise ValueError(
            f"Session longer than {settings.workout_max_session_hours:g} hours"
        )

    workout = db.query(Workout).filter(Workout.id == row.workout_id).first()
    row.status = "completed"
    row.ended_at = ended
    row.duration_seconds = max(0, duration)
    row.calories_kcal = payload.calories_kcal
    row.exercises_completed = payload.exercises_completed
    db.commit()
    db.refresh(row)
    logger.info("Workout session completed id=%s", row.id)
    return WorkoutSessionOut(
        id=row.id,
        client_id=UUID(row.client_id),
        workout_id=row.workout_id,
        workout_title=workout.title if workout else None,
        status=row.status,
        started_at=row.started_at,
        ended_at=row.ended_at,
        duration_seconds=row.duration_seconds,
        calories_kcal=row.calories_kcal,
        exercises_completed=row.exercises_completed,
    )
