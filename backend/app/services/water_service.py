"""Water tracker — daily intake + prefs (Figma Nutrition Water card)."""

from __future__ import annotations

import logging
from datetime import date
from uuid import UUID

from sqlalchemy import case, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import WaterLog, WaterPrefs
from app.schemas.water import (
    WaterAdjustRequest,
    WaterDayOut,
    WaterIntakeSetRequest,
    WaterPrefsOut,
    WaterPrefsUpdateRequest,
)

logger = logging.getLogger(__name__)

SERVING_PRESETS_ML = [250, 500]


def _liters(ml: int) -> float:
    return round(ml / 1000.0, 2)


def _glasses(intake_ml: int, serving_ml: int) -> int:
    if serving_ml <= 0:
        return 0
    return max(0, intake_ml // serving_ml)


def _glasses_goal(goal_ml: int, serving_ml: int) -> int:
    if serving_ml <= 0:
        return 0
    return max(1, (goal_ml + serving_ml - 1) // serving_ml)


def get_or_default_prefs(
    db: Session, client_id: UUID, *, settings: Settings | None = None
) -> WaterPrefsOut:
    settings = settings or get_settings()
    row = db.query(WaterPrefs).filter(WaterPrefs.client_id == str(client_id)).first()
    if row is None:
        return WaterPrefsOut(
            client_id=client_id,
            serving_ml=settings.water_default_serving_ml,
            goal_ml=settings.water_default_goal_ml,
            goal_liters=_liters(settings.water_default_goal_ml),
            notifications_enabled=False,
            serving_presets_ml=list(SERVING_PRESETS_ML),
            updated_at=None,
        )
    return WaterPrefsOut(
        client_id=client_id,
        serving_ml=row.serving_ml,
        goal_ml=row.goal_ml,
        goal_liters=_liters(row.goal_ml),
        notifications_enabled=row.notifications_enabled,
        serving_presets_ml=list(SERVING_PRESETS_ML),
        updated_at=row.updated_at,
    )


def upsert_prefs(
    db: Session,
    payload: WaterPrefsUpdateRequest,
    *,
    settings: Settings | None = None,
) -> WaterPrefsOut:
    settings = settings or get_settings()
    cid = str(payload.client_id)
    row = db.query(WaterPrefs).filter(WaterPrefs.client_id == cid).first()
    if row is None:
        row = WaterPrefs(
            client_id=cid,
            serving_ml=settings.water_default_serving_ml,
            goal_ml=settings.water_default_goal_ml,
            notifications_enabled=False,
        )
        db.add(row)
    if payload.serving_ml is not None:
        row.serving_ml = payload.serving_ml
    if payload.goal_ml is not None:
        row.goal_ml = payload.goal_ml
    if payload.notifications_enabled is not None:
        row.notifications_enabled = payload.notifications_enabled
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        row = db.query(WaterPrefs).filter(WaterPrefs.client_id == cid).first()
        if row is None:
            raise
        if payload.serving_ml is not None:
            row.serving_ml = payload.serving_ml
        if payload.goal_ml is not None:
            row.goal_ml = payload.goal_ml
        if payload.notifications_enabled is not None:
            row.notifications_enabled = payload.notifications_enabled
        db.commit()
    db.refresh(row)
    logger.info("Water prefs saved client=%s", cid)
    return get_or_default_prefs(db, payload.client_id, settings=settings)


def _day_out(
    *,
    client_id: UUID,
    log_date: str,
    intake_ml: int,
    prefs: WaterPrefsOut,
    updated_at=None,
) -> WaterDayOut:
    glasses = _glasses(intake_ml, prefs.serving_ml)
    glasses_goal = _glasses_goal(prefs.goal_ml, prefs.serving_ml)
    ratio = 0.0 if prefs.goal_ml <= 0 else min(1.0, intake_ml / prefs.goal_ml)
    return WaterDayOut(
        client_id=client_id,
        log_date=log_date,
        intake_ml=intake_ml,
        goal_ml=prefs.goal_ml,
        serving_ml=prefs.serving_ml,
        glasses_consumed=glasses,
        glasses_goal=glasses_goal,
        intake_liters=_liters(intake_ml),
        goal_liters=_liters(prefs.goal_ml),
        progress_ratio=round(ratio, 4),
        status_text=f"{glasses} of {glasses_goal} glasses",
        notifications_enabled=prefs.notifications_enabled,
        updated_at=updated_at,
    )


def get_day(
    db: Session,
    *,
    client_id: UUID,
    log_date: date,
    settings: Settings | None = None,
) -> WaterDayOut:
    settings = settings or get_settings()
    prefs = get_or_default_prefs(db, client_id, settings=settings)
    day = log_date.isoformat()
    row = (
        db.query(WaterLog)
        .filter(WaterLog.client_id == str(client_id), WaterLog.log_date == day)
        .first()
    )
    intake = int(row.intake_ml) if row is not None else 0
    return _day_out(
        client_id=client_id,
        log_date=day,
        intake_ml=intake,
        prefs=prefs,
        updated_at=row.updated_at if row is not None else None,
    )


def _get_or_create_log(db: Session, client_id: UUID, log_date: date) -> WaterLog:
    day = log_date.isoformat()
    cid = str(client_id)
    row = (
        db.query(WaterLog)
        .filter(WaterLog.client_id == cid, WaterLog.log_date == day)
        .first()
    )
    if row is not None:
        return row
    row = WaterLog(client_id=cid, log_date=day, intake_ml=0)
    db.add(row)
    try:
        db.flush()
    except IntegrityError:
        db.rollback()
        row = (
            db.query(WaterLog)
            .filter(WaterLog.client_id == cid, WaterLog.log_date == day)
            .first()
        )
        if row is None:
            raise
    return row


def adjust_intake(
    db: Session,
    payload: WaterAdjustRequest,
    *,
    settings: Settings | None = None,
) -> WaterDayOut:
    settings = settings or get_settings()
    if payload.delta_servings == 0:
        return get_day(
            db, client_id=payload.client_id, log_date=payload.log_date, settings=settings
        )
    prefs = get_or_default_prefs(db, payload.client_id, settings=settings)
    delta_ml = payload.delta_servings * prefs.serving_ml
    row = _get_or_create_log(db, payload.client_id, payload.log_date)
    # Atomic read-modify-write in ONE UPDATE (row lock on Postgres, write lock on
    # SQLite): concurrent +1 taps can no longer lose updates. Clamp to 0..max in SQL
    # using CASE so the statement is portable across SQLite and PostgreSQL.
    max_ml = int(settings.water_max_intake_ml)
    raw_total = WaterLog.intake_ml + delta_ml
    clamped = case(
        (raw_total < 0, 0),
        (raw_total > max_ml, max_ml),
        else_=raw_total,
    )
    db.execute(
        update(WaterLog)
        .where(
            WaterLog.client_id == str(payload.client_id),
            WaterLog.log_date == payload.log_date.isoformat(),
        )
        .values(intake_ml=clamped)
        .execution_options(synchronize_session=False)
    )
    db.commit()
    db.refresh(row)
    new_intake = int(row.intake_ml)
    logger.info(
        "Water adjust client=%s date=%s intake=%s",
        payload.client_id,
        payload.log_date,
        new_intake,
    )
    return _day_out(
        client_id=payload.client_id,
        log_date=row.log_date,
        intake_ml=row.intake_ml,
        prefs=prefs,
        updated_at=row.updated_at,
    )


def set_intake(
    db: Session,
    payload: WaterIntakeSetRequest,
    *,
    settings: Settings | None = None,
) -> WaterDayOut:
    settings = settings or get_settings()
    prefs = get_or_default_prefs(db, payload.client_id, settings=settings)
    row = _get_or_create_log(db, payload.client_id, payload.log_date)
    row.intake_ml = max(0, min(settings.water_max_intake_ml, payload.intake_ml))
    db.commit()
    db.refresh(row)
    logger.info(
        "Water set client=%s date=%s intake=%s",
        payload.client_id,
        payload.log_date,
        row.intake_ml,
    )
    return _day_out(
        client_id=payload.client_id,
        log_date=row.log_date,
        intake_ml=row.intake_ml,
        prefs=prefs,
        updated_at=row.updated_at,
    )
