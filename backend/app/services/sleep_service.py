"""Sleep tracker: logs, settings, sessions, overview (SQLite + Postgres)."""

from __future__ import annotations

import logging
from datetime import date, datetime, timedelta, timezone
from uuid import UUID

from sqlalchemy import func
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import SleepLog, SleepSession, SleepSettings
from app.schemas.sleep import (
    SLEEP_QUALITY_LABELS,
    SleepChartPoint,
    SleepLogCreateRequest,
    SleepLogListResponse,
    SleepLogOut,
    SleepOverviewResponse,
    SleepQuality,
    SleepRepeatMode,
    SleepSessionOut,
    SleepSessionRateRequest,
    SleepSessionStartRequest,
    SleepSessionStatus,
    SleepSessionWakeRequest,
    SleepSettingsOut,
    SleepSettingsUpdateRequest,
    SleepSoundOut,
    SleepSource,
    SleepWeekSummary,
)

logger = logging.getLogger(__name__)

_WEEKDAY_LETTERS = ("M", "T", "W", "T", "F", "S", "S")  # Mon…Sun

SLEEP_SOUNDS: tuple[SleepSoundOut, ...] = (
    SleepSoundOut(
        id="bright_sunrise",
        title="Bright Sunrise",
        duration_seconds=70,
        duration_display="01:10",
    ),
    SleepSoundOut(
        id="morning_star",
        title="Morning Star",
        duration_seconds=70,
        duration_display="01:10",
    ),
    SleepSoundOut(
        id="gentle_chime",
        title="Gentle Chime",
        duration_seconds=45,
        duration_display="00:45",
    ),
)
_SOUND_BY_ID = {s.id: s for s in SLEEP_SOUNDS}


class SleepNotFoundError(Exception):
    def __init__(self, resource: str = "sleep resource") -> None:
        self.resource = resource
        super().__init__(resource)


class SleepQuotaExceededError(Exception):
    pass


class SleepConflictError(Exception):
    pass


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _as_aware(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def _fmt_duration_minutes(minutes: int) -> str:
    minutes = max(0, int(minutes))
    h, m = divmod(minutes, 60)
    if h and m:
        return f"{h} hour{'s' if h != 1 else ''} {m} min"
    if h:
        return f"{h} hour{'s' if h != 1 else ''}"
    return f"{m} min"


def _fmt_hms(seconds: int) -> str:
    seconds = max(0, int(seconds))
    h, rem = divmod(seconds, 3600)
    m, s = divmod(rem, 60)
    return f"{h:02d} : {m:02d} : {s:02d}"


def _fmt_week_total(total_minutes: int) -> SleepWeekSummary:
    total_minutes = max(0, int(total_minutes))
    h, m = divmod(total_minutes, 60)
    return SleepWeekSummary(
        hours=h,
        minutes=m,
        total_minutes=total_minutes,
        display=f"{h}h {m:02d}m",
    )


def compute_duration_minutes(bed_at: datetime, wake_at: datetime) -> int:
    bed = _as_aware(bed_at)
    wake = _as_aware(wake_at)
    if wake <= bed:
        wake = wake + timedelta(days=1)
    seconds = int((wake - bed).total_seconds())
    return max(0, seconds // 60)


def _validate_duration(minutes: int, settings: Settings) -> None:
    if minutes < settings.sleep_min_duration_minutes:
        raise ValueError(
            f"Sleep duration must be at least {settings.sleep_min_duration_minutes} minutes"
        )
    max_minutes = int(settings.sleep_max_duration_hours * 60)
    if minutes > max_minutes:
        raise ValueError(
            f"Sleep duration must be at most {settings.sleep_max_duration_hours:g} hours"
        )


def _sound_title(sound_id: str) -> str:
    found = _SOUND_BY_ID.get(sound_id)
    if found:
        return found.title
    return sound_id.replace("_", " ").title()


def list_sounds() -> list[SleepSoundOut]:
    return list(SLEEP_SOUNDS)


def _to_log_out(row: SleepLog, *, created: bool = True) -> SleepLogOut:
    quality = SleepQuality(row.quality) if row.quality else None
    return SleepLogOut(
        id=row.id,
        client_id=UUID(row.client_id),
        sleep_date=row.sleep_date,
        bed_at=row.bed_at,
        wake_at=row.wake_at,
        duration_minutes=row.duration_minutes,
        duration_display=_fmt_duration_minutes(row.duration_minutes),
        source=SleepSource(row.source),
        quality=quality,
        quality_label=SLEEP_QUALITY_LABELS[quality] if quality else None,
        session_id=row.session_id,
        created_at=row.created_at,
        updated_at=row.updated_at,
        created=created,
    )


def session_to_out(row: SleepSession) -> SleepSessionOut:
    quality = SleepQuality(row.quality) if row.quality else None
    return SleepSessionOut(
        id=row.id,
        client_id=UUID(row.client_id),
        status=SleepSessionStatus(row.status),
        started_at=row.started_at,
        ended_at=row.ended_at,
        duration_seconds=row.duration_seconds,
        duration_display=(
            _fmt_hms(row.duration_seconds) if row.duration_seconds is not None else None
        ),
        quality=quality,
        quality_label=SLEEP_QUALITY_LABELS[quality] if quality else None,
        log_id=row.log_id,
        created_at=row.created_at,
        updated_at=row.updated_at,
    )


def _default_settings_out(client_id: UUID, settings: Settings) -> SleepSettingsOut:
    return SleepSettingsOut(
        client_id=client_id,
        bed_time=settings.sleep_default_bed_time,
        alarm_time=settings.sleep_default_alarm_time,
        repeat=SleepRepeatMode.EVERY_DAY,
        weekdays=[0, 1, 2, 3, 4, 5, 6],
        sound_id=settings.sleep_default_sound_id,
        sound_title=_sound_title(settings.sleep_default_sound_id),
        updated_at=None,
    )


def _to_settings_out(row: SleepSettings) -> SleepSettingsOut:
    return SleepSettingsOut(
        client_id=UUID(row.client_id),
        bed_time=row.bed_time,
        alarm_time=row.alarm_time,
        repeat=SleepRepeatMode(row.repeat_mode),
        weekdays=list(row.weekdays or []),
        sound_id=row.sound_id,
        sound_title=_sound_title(row.sound_id),
        updated_at=row.updated_at,
    )


def _sleep_score(logs: list[SleepLog]) -> int | None:
    """Simple 0–100 score from recent durations (target ~7.5h) + quality."""
    if not logs:
        return None
    scores: list[float] = []
    for row in logs:
        hours = row.duration_minutes / 60.0
        # Peak at 7.5h; 0 at 0h or 15h
        duration_score = max(0.0, 100.0 - abs(hours - 7.5) * (100.0 / 7.5))
        quality_bonus = {
            "great": 10,
            "good": 5,
            "okay": 0,
            "not_good": -10,
            "bad": -20,
            None: 0,
        }.get(row.quality, 0)
        scores.append(min(100.0, max(0.0, duration_score + quality_bonus)))
    return int(round(sum(scores) / len(scores)))


def get_or_default_settings(
    db: Session,
    client_id: UUID,
    *,
    settings: Settings | None = None,
) -> SleepSettingsOut:
    settings = settings or get_settings()
    row = db.query(SleepSettings).filter(SleepSettings.client_id == str(client_id)).first()
    if row is None:
        return _default_settings_out(client_id, settings)
    return _to_settings_out(row)


def upsert_settings(
    db: Session,
    payload: SleepSettingsUpdateRequest,
    *,
    settings: Settings | None = None,
) -> SleepSettingsOut:
    settings = settings or get_settings()
    if payload.sound_id not in _SOUND_BY_ID:
        raise ValueError(
            f"Unknown sound_id '{payload.sound_id}'. "
            f"Allowed: {', '.join(_SOUND_BY_ID)}"
        )
    cid = str(payload.client_id)
    row = db.query(SleepSettings).filter(SleepSettings.client_id == cid).first()
    if row is None:
        row = SleepSettings(
            client_id=cid,
            bed_time=payload.bed_time,
            alarm_time=payload.alarm_time,
            repeat_mode=payload.repeat.value,
            weekdays=list(payload.weekdays),
            sound_id=payload.sound_id,
        )
        db.add(row)
    else:
        row.bed_time = payload.bed_time
        row.alarm_time = payload.alarm_time
        row.repeat_mode = payload.repeat.value
        row.weekdays = list(payload.weekdays)
        row.sound_id = payload.sound_id
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        row = db.query(SleepSettings).filter(SleepSettings.client_id == cid).first()
        if row is None:
            raise
        row.bed_time = payload.bed_time
        row.alarm_time = payload.alarm_time
        row.repeat_mode = payload.repeat.value
        row.weekdays = list(payload.weekdays)
        row.sound_id = payload.sound_id
        db.commit()
    db.refresh(row)
    logger.info("Sleep settings upserted client=%s", cid)
    return _to_settings_out(row)


def create_or_update_log(
    db: Session,
    payload: SleepLogCreateRequest,
    *,
    source: SleepSource = SleepSource.MANUAL,
    session_id: int | None = None,
    settings: Settings | None = None,
) -> SleepLogOut:
    settings = settings or get_settings()
    bed = _as_aware(payload.bed_at)
    wake = _as_aware(payload.wake_at)
    if wake <= bed:
        wake = wake + timedelta(days=1)
    if wake > _utcnow() + timedelta(minutes=5):
        raise ValueError("wake_at cannot be in the future")
    minutes = compute_duration_minutes(bed, wake)
    _validate_duration(minutes, settings)

    sleep_date = (
        payload.sleep_date.isoformat()
        if payload.sleep_date is not None
        else bed.date().isoformat()
    )
    cid = str(payload.client_id)
    existing = (
        db.query(SleepLog)
        .filter(SleepLog.client_id == cid, SleepLog.sleep_date == sleep_date)
        .first()
    )
    quality = payload.quality.value if payload.quality else None

    if existing is None:
        count = (
            db.query(func.count(SleepLog.id)).filter(SleepLog.client_id == cid).scalar()
            or 0
        )
        if int(count) >= settings.sleep_max_logs_per_client:
            raise SleepQuotaExceededError(
                f"At most {settings.sleep_max_logs_per_client} sleep logs per client"
            )
        row = SleepLog(
            client_id=cid,
            sleep_date=sleep_date,
            bed_at=bed,
            wake_at=wake,
            duration_minutes=minutes,
            source=source.value,
            quality=quality,
            session_id=session_id,
        )
        db.add(row)
        try:
            db.commit()
        except IntegrityError:
            db.rollback()
            existing = (
                db.query(SleepLog)
                .filter(SleepLog.client_id == cid, SleepLog.sleep_date == sleep_date)
                .first()
            )
            if existing is None:
                raise
            existing.bed_at = bed
            existing.wake_at = wake
            existing.duration_minutes = minutes
            existing.source = source.value
            if quality is not None:
                existing.quality = quality
            if session_id is not None:
                existing.session_id = session_id
            db.commit()
            db.refresh(existing)
            return _to_log_out(existing, created=False)
        db.refresh(row)
        logger.info("Sleep log created id=%s client=%s date=%s", row.id, cid, sleep_date)
        return _to_log_out(row, created=True)

    existing.bed_at = bed
    existing.wake_at = wake
    existing.duration_minutes = minutes
    existing.source = source.value
    if quality is not None:
        existing.quality = quality
    if session_id is not None:
        existing.session_id = session_id
    db.commit()
    db.refresh(existing)
    logger.info("Sleep log updated id=%s client=%s date=%s", existing.id, cid, sleep_date)
    return _to_log_out(existing, created=False)


def list_logs(
    db: Session,
    *,
    client_id: UUID,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> SleepLogListResponse:
    settings = settings or get_settings()
    take = (
        settings.sleep_list_default_limit
        if limit is None
        else min(max(1, limit), settings.sleep_list_max_limit)
    )
    skip = max(0, offset)
    cid = str(client_id)
    base = db.query(SleepLog).filter(SleepLog.client_id == cid)
    total = base.with_entities(func.count(SleepLog.id)).scalar() or 0
    rows = (
        base.order_by(SleepLog.sleep_date.desc(), SleepLog.id.desc())
        .offset(skip)
        .limit(take)
        .all()
    )
    return SleepLogListResponse(
        total=int(total),
        items=[_to_log_out(r) for r in rows],
    )


def delete_log(db: Session, *, client_id: UUID, log_id: int) -> None:
    row = (
        db.query(SleepLog)
        .filter(SleepLog.id == log_id, SleepLog.client_id == str(client_id))
        .first()
    )
    if row is None:
        raise SleepNotFoundError("sleep log")
    db.delete(row)
    db.commit()
    logger.info("Sleep log deleted id=%s client=%s", log_id, client_id)


def get_active_session(db: Session, client_id: UUID) -> SleepSession | None:
    return (
        db.query(SleepSession)
        .filter(
            SleepSession.client_id == str(client_id),
            SleepSession.status == SleepSessionStatus.ACTIVE.value,
        )
        .order_by(SleepSession.started_at.desc(), SleepSession.id.desc())
        .first()
    )


def start_session(
    db: Session,
    payload: SleepSessionStartRequest,
    *,
    settings: Settings | None = None,
) -> SleepSessionOut:
    settings = settings or get_settings()
    cid = str(payload.client_id)
    existing = get_active_session(db, payload.client_id)
    if existing is not None:
        # Resume same active session (idempotent for app reopen)
        return session_to_out(existing)

    started = _as_aware(payload.started_at) if payload.started_at else _utcnow()
    if started > _utcnow() + timedelta(minutes=5):
        raise ValueError("started_at cannot be in the future")

    row = SleepSession(
        client_id=cid,
        status=SleepSessionStatus.ACTIVE.value,
        started_at=started,
    )
    db.add(row)
    try:
        db.commit()
    except IntegrityError:
        # Concurrent start (unique partial index on active) → return the winner.
        db.rollback()
        winner = get_active_session(db, payload.client_id)
        if winner is None:
            raise
        return session_to_out(winner)
    db.refresh(row)
    logger.info("Sleep session started id=%s client=%s", row.id, cid)
    return session_to_out(row)


def wake_session(
    db: Session,
    session_id: int,
    payload: SleepSessionWakeRequest,
    *,
    settings: Settings | None = None,
) -> SleepSessionOut:
    settings = settings or get_settings()
    row = (
        db.query(SleepSession)
        .filter(
            SleepSession.id == session_id,
            SleepSession.client_id == str(payload.client_id),
        )
        .first()
    )
    if row is None:
        raise SleepNotFoundError("sleep session")
    if row.status != SleepSessionStatus.ACTIVE.value:
        raise SleepConflictError("Session is not active")

    ended = _as_aware(payload.ended_at) if payload.ended_at else _utcnow()
    started = _as_aware(row.started_at)
    if ended < started:
        raise ValueError("ended_at cannot be before started_at")
    max_seconds = int(settings.sleep_max_active_session_hours * 3600)
    duration_seconds = int((ended - started).total_seconds())
    if duration_seconds > max_seconds:
        raise ValueError(
            f"Session longer than {settings.sleep_max_active_session_hours:g} hours"
        )

    # Persist completed log when duration is meaningful; short naps still complete session
    log_id: int | None = None
    sid = row.id
    if duration_seconds >= settings.sleep_min_duration_minutes * 60:
        log = create_or_update_log(
            db,
            SleepLogCreateRequest(
                client_id=payload.client_id,
                bed_at=started,
                wake_at=ended,
                sleep_date=started.date(),
            ),
            source=SleepSource.TRACKED,
            session_id=sid,
            settings=settings,
        )
        log_id = log.id
        # create_or_update_log commits — reattach session row
        row = (
            db.query(SleepSession)
            .filter(SleepSession.id == sid)
            .first()
        )
        if row is None:
            raise SleepNotFoundError("sleep session")

    row.status = SleepSessionStatus.COMPLETED.value
    row.ended_at = ended
    row.duration_seconds = max(0, duration_seconds)
    row.log_id = log_id
    db.commit()
    db.refresh(row)
    logger.info("Sleep session woke id=%s duration=%ss", row.id, row.duration_seconds)
    return session_to_out(row)


def rate_session(
    db: Session,
    session_id: int,
    payload: SleepSessionRateRequest,
) -> SleepSessionOut:
    row = (
        db.query(SleepSession)
        .filter(
            SleepSession.id == session_id,
            SleepSession.client_id == str(payload.client_id),
        )
        .first()
    )
    if row is None:
        raise SleepNotFoundError("sleep session")
    if row.status != SleepSessionStatus.COMPLETED.value:
        raise SleepConflictError("Rate only after waking from an active session")

    row.quality = payload.quality.value
    if row.log_id is not None:
        log = (
            db.query(SleepLog)
            .filter(
                SleepLog.id == row.log_id,
                SleepLog.client_id == str(payload.client_id),
            )
            .first()
        )
        if log is not None:
            log.quality = payload.quality.value
    db.commit()
    db.refresh(row)
    logger.info("Sleep session rated id=%s quality=%s", row.id, payload.quality.value)
    return session_to_out(row)


def get_overview(
    db: Session,
    *,
    client_id: UUID,
    settings: Settings | None = None,
) -> SleepOverviewResponse:
    settings = settings or get_settings()
    cid = str(client_id)
    now = _utcnow()
    chart_days = max(1, settings.sleep_chart_days)
    chart_from = (now.date() - timedelta(days=chart_days - 1)).isoformat()
    week_from_dt = now - timedelta(days=7)

    recent_rows = (
        db.query(SleepLog)
        .filter(SleepLog.client_id == cid)
        .order_by(SleepLog.sleep_date.desc(), SleepLog.id.desc())
        .limit(settings.sleep_overview_recent_limit)
        .all()
    )
    chart_rows = (
        db.query(SleepLog)
        .filter(SleepLog.client_id == cid, SleepLog.sleep_date >= chart_from)
        .order_by(SleepLog.sleep_date.asc(), SleepLog.id.asc())
        .all()
    )
    week_rows = (
        db.query(SleepLog)
        .filter(SleepLog.client_id == cid, SleepLog.wake_at >= week_from_dt)
        .all()
    )

    # Build dense Mon–Sun style chart for last N days
    by_date = {r.sleep_date: r for r in chart_rows}
    chart: list[SleepChartPoint] = []
    for i in range(chart_days):
        d = now.date() - timedelta(days=chart_days - 1 - i)
        key = d.isoformat()
        row = by_date.get(key)
        minutes = row.duration_minutes if row else 0
        chart.append(
            SleepChartPoint(
                date=key,
                weekday=_WEEKDAY_LETTERS[d.weekday()],
                hours=round(minutes / 60.0, 2),
                minutes=minutes,
            )
        )

    week_total_minutes = sum(r.duration_minutes for r in week_rows)
    active = get_active_session(db, client_id)

    return SleepOverviewResponse(
        client_id=client_id,
        has_records=bool(recent_rows),
        week_total=_fmt_week_total(week_total_minutes),
        sleep_score=_sleep_score(recent_rows),
        chart=chart,
        settings=get_or_default_settings(db, client_id, settings=settings),
        recent_logs=[_to_log_out(r) for r in recent_rows],
        active_session=session_to_out(active) if active else None,
    )
