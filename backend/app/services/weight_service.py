"""Weight progress: daily logs, target, chart (SQLite + Postgres)."""

from __future__ import annotations

import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID

from sqlalchemy import func
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import Assessment, WeightGoal, WeightLog
from app.schemas.assessment import WeightUnit
from app.schemas.weight import (
    WeightChartPoint,
    WeightLogBulkDeleteResponse,
    WeightLogCreateRequest,
    WeightLogListResponse,
    WeightLogOut,
    WeightProgressResponse,
    WeightTargetOut,
    WeightTargetUpdateRequest,
)
from app.services.plan_analyzer import weight_to_kg
from app.utils.timeutil import calendar_date_for

logger = logging.getLogger(__name__)


class WeightLogNotFoundError(Exception):
    pass


class WeightQuotaExceededError(Exception):
    pass


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _as_aware(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def _log_date(dt: datetime, tz_name: str | None = None) -> str:
    """Calendar day of the log: UTC by default, or the client's X-Timezone."""
    return calendar_date_for(_as_aware(dt), tz_name).isoformat()


def _to_log_out(row: WeightLog, *, created: bool = True) -> WeightLogOut:
    return WeightLogOut(
        id=row.id,
        client_id=UUID(row.client_id),
        log_date=row.log_date,
        weight=row.weight,
        unit=WeightUnit(row.weight_unit),
        weight_kg=row.weight_kg,
        logged_at=row.logged_at,
        created_at=row.created_at,
        updated_at=row.updated_at,
        created=created,
    )


def _to_target_out(row: WeightGoal) -> WeightTargetOut:
    return WeightTargetOut(
        client_id=UUID(row.client_id),
        target_weight=row.target_weight,
        unit=WeightUnit(row.target_unit),
        target_weight_kg=row.target_weight_kg,
        updated_at=row.updated_at,
    )


def _downsample(points: list[WeightChartPoint], max_points: int) -> list[WeightChartPoint]:
    if len(points) <= max_points:
        return points
    if max_points <= 2:
        return [points[0], points[-1]]
    last_i = len(points) - 1
    step = last_i / (max_points - 1)
    chosen: list[int] = []
    seen: set[int] = set()
    for i in range(max_points):
        idx = int(round(i * step))
        if idx not in seen:
            chosen.append(idx)
            seen.add(idx)
    if last_i not in seen:
        chosen.append(last_i)
    return [points[i] for i in sorted(chosen)]


def create_or_update_log(
    db: Session,
    payload: WeightLogCreateRequest,
    *,
    settings: Settings | None = None,
    tz_name: str | None = None,
) -> WeightLogOut:
    settings = settings or get_settings()
    client_id = str(payload.client_id)
    logged_at = _as_aware(payload.logged_at) if payload.logged_at else _utcnow()
    if logged_at > _utcnow() + timedelta(minutes=5):
        raise ValueError("logged_at cannot be in the future")
    log_date = _log_date(logged_at, tz_name)
    kg = weight_to_kg(payload.weight, payload.unit)

    existing = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == client_id, WeightLog.log_date == log_date)
        .first()
    )
    if existing is None:
        count = (
            db.query(func.count(WeightLog.id))
            .filter(WeightLog.client_id == client_id)
            .scalar()
            or 0
        )
        if int(count) >= settings.weight_max_logs_per_client:
            raise WeightQuotaExceededError(
                f"At most {settings.weight_max_logs_per_client} logs per client"
            )
        row = WeightLog(
            client_id=client_id,
            log_date=log_date,
            weight=float(payload.weight),
            weight_unit=payload.unit.value,
            weight_kg=kg,
            logged_at=logged_at,
        )
        db.add(row)
        try:
            db.commit()
        except IntegrityError:
            db.rollback()
            # Concurrent insert for the same day — retry as update
            existing = (
                db.query(WeightLog)
                .filter(WeightLog.client_id == client_id, WeightLog.log_date == log_date)
                .first()
            )
            if existing is None:
                raise
            existing.weight = float(payload.weight)
            existing.weight_unit = payload.unit.value
            existing.weight_kg = kg
            existing.logged_at = logged_at
            db.commit()
            db.refresh(existing)
            logger.info("Weight log upserted client=%s date=%s", client_id, log_date)
            return _to_log_out(existing, created=False)
        db.refresh(row)
        logger.info("Weight log created id=%s client=%s date=%s", row.id, client_id, log_date)
        return _to_log_out(row, created=True)

    existing.weight = float(payload.weight)
    existing.weight_unit = payload.unit.value
    existing.weight_kg = kg
    existing.logged_at = logged_at
    db.commit()
    db.refresh(existing)
    logger.info("Weight log updated id=%s client=%s date=%s", existing.id, client_id, log_date)
    return _to_log_out(existing, created=False)


def list_logs(
    db: Session,
    *,
    client_id: UUID,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> WeightLogListResponse:
    settings = settings or get_settings()
    take = (
        settings.weight_list_default_limit
        if limit is None
        else min(max(1, limit), settings.weight_list_max_limit)
    )
    skip = max(0, offset)
    cid = str(client_id)
    base = db.query(WeightLog).filter(WeightLog.client_id == cid)
    total = base.with_entities(func.count(WeightLog.id)).scalar() or 0
    rows = (
        base.order_by(WeightLog.log_date.desc(), WeightLog.id.desc())
        .offset(skip)
        .limit(take)
        .all()
    )
    return WeightLogListResponse(
        total=int(total),
        items=[_to_log_out(r, created=True) for r in rows],
    )


def bulk_delete_logs(
    db: Session,
    *,
    client_id: UUID,
    ids: list[int],
) -> WeightLogBulkDeleteResponse:
    cid = str(client_id)
    deleted = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == cid, WeightLog.id.in_(ids))
        .delete(synchronize_session=False)
    )
    db.commit()
    logger.info("Weight logs deleted count=%s client=%s", deleted, cid)
    return WeightLogBulkDeleteResponse(deleted=int(deleted or 0))


def upsert_target(
    db: Session,
    payload: WeightTargetUpdateRequest,
) -> WeightTargetOut:
    cid = str(payload.client_id)
    kg = weight_to_kg(payload.target_weight, payload.unit)
    row = db.query(WeightGoal).filter(WeightGoal.client_id == cid).first()
    if row is None:
        row = WeightGoal(
            client_id=cid,
            target_weight=float(payload.target_weight),
            target_unit=payload.unit.value,
            target_weight_kg=kg,
        )
        db.add(row)
    else:
        row.target_weight = float(payload.target_weight)
        row.target_unit = payload.unit.value
        row.target_weight_kg = kg
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        row = db.query(WeightGoal).filter(WeightGoal.client_id == cid).first()
        if row is None:
            raise
        row.target_weight = float(payload.target_weight)
        row.target_unit = payload.unit.value
        row.target_weight_kg = kg
        db.commit()
    db.refresh(row)
    logger.info("Weight target upserted client=%s kg=%s", cid, kg)
    return _to_target_out(row)


def get_progress(
    db: Session,
    *,
    client_id: UUID,
    settings: Settings | None = None,
) -> WeightProgressResponse:
    settings = settings or get_settings()
    cid = str(client_id)
    now = _utcnow()
    month_start = now.replace(day=1, hour=0, minute=0, second=0, microsecond=0)
    chart_from = (now - timedelta(days=max(1, settings.weight_chart_days))).date().isoformat()

    latest = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == cid)
        .order_by(WeightLog.log_date.desc(), WeightLog.id.desc())
        .first()
    )
    goal = db.query(WeightGoal).filter(WeightGoal.client_id == cid).first()

    current_weight = latest.weight if latest else None
    current_unit = WeightUnit(latest.weight_unit) if latest else None
    current_kg = latest.weight_kg if latest else None

    if latest is None:
        assessment = (
            db.query(Assessment)
            .filter(Assessment.client_id == cid)
            .order_by(Assessment.created_at.desc(), Assessment.id.desc())
            .first()
        )
        if assessment is not None:
            current_weight = assessment.weight
            current_unit = WeightUnit(assessment.weight_unit)
            current_kg = assessment.weight_kg

    chart_rows = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == cid, WeightLog.log_date >= chart_from)
        .order_by(WeightLog.log_date.asc(), WeightLog.id.asc())
        .all()
    )
    raw_points = [
        WeightChartPoint(date=r.log_date, weight_kg=r.weight_kg) for r in chart_rows
    ]
    chart = _downsample(raw_points, settings.weight_chart_max_points)

    month_rows = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == cid, WeightLog.logged_at >= month_start)
        .order_by(WeightLog.logged_at.asc(), WeightLog.id.asc())
        .all()
    )
    month_latest_kg = month_rows[-1].weight_kg if month_rows else None
    month_delta_kg = None
    if len(month_rows) >= 2:
        month_delta_kg = round(month_rows[-1].weight_kg - month_rows[0].weight_kg, 2)
    elif len(month_rows) == 1:
        month_delta_kg = 0.0

    recent = (
        db.query(WeightLog)
        .filter(WeightLog.client_id == cid)
        .order_by(WeightLog.log_date.desc(), WeightLog.id.desc())
        .limit(settings.weight_progress_recent_limit)
        .all()
    )

    return WeightProgressResponse(
        client_id=client_id,
        current_weight=current_weight,
        current_unit=current_unit,
        current_weight_kg=current_kg,
        target_weight=goal.target_weight if goal else None,
        target_unit=WeightUnit(goal.target_unit) if goal else None,
        target_weight_kg=goal.target_weight_kg if goal else None,
        month_latest_kg=month_latest_kg,
        month_delta_kg=month_delta_kg,
        has_records=latest is not None,
        chart=chart,
        recent_logs=[_to_log_out(r, created=True) for r in recent],
    )
