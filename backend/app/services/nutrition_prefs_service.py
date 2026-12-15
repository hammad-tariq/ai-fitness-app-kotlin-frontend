"""Resolve / save daily calorie & macro goals for the Nutrition top card."""

from __future__ import annotations

import logging
from uuid import UUID

from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import Assessment, NutritionPrefs
from app.schemas.nutrition_prefs import NutritionPrefsOut, NutritionPrefsUpdateRequest

logger = logging.getLogger(__name__)


def resolve_goals(
    db: Session,
    client_id: UUID,
    *,
    settings: Settings | None = None,
) -> NutritionPrefsOut:
    """Prefs row → latest assessment plan → app defaults."""
    settings = settings or get_settings()
    cid = str(client_id)
    row = db.query(NutritionPrefs).filter(NutritionPrefs.client_id == cid).first()
    if row is not None:
        return NutritionPrefsOut(
            client_id=client_id,
            calories_goal_kcal=row.calories_goal_kcal,
            protein_goal_g=row.protein_goal_g,
            carbs_goal_g=row.carbs_goal_g,
            fat_goal_g=row.fat_goal_g,
            source="prefs",
            updated_at=row.updated_at,
        )

    assessment = (
        db.query(Assessment)
        .filter(Assessment.client_id == cid)
        .order_by(Assessment.created_at.desc(), Assessment.id.desc())
        .first()
    )
    if assessment is not None and isinstance(assessment.plan_json, dict):
        plan = assessment.plan_json
        macros = plan.get("macros") or {}
        calories = plan.get("calorie_target_kcal")
        if calories is not None:
            return NutritionPrefsOut(
                client_id=client_id,
                calories_goal_kcal=int(calories),
                protein_goal_g=float(macros.get("protein_g") or settings.nutrition_default_protein_goal_g),
                carbs_goal_g=float(
                    macros.get("carbohydrates_g")
                    or macros.get("carbs_g")
                    or settings.nutrition_default_carbs_goal_g
                ),
                fat_goal_g=float(macros.get("fat_g") or settings.nutrition_default_fat_goal_g),
                source="assessment",
                updated_at=None,
            )

    return NutritionPrefsOut(
        client_id=client_id,
        calories_goal_kcal=settings.nutrition_default_calories_goal_kcal,
        protein_goal_g=settings.nutrition_default_protein_goal_g,
        carbs_goal_g=settings.nutrition_default_carbs_goal_g,
        fat_goal_g=settings.nutrition_default_fat_goal_g,
        source="default",
        updated_at=None,
    )


def upsert_prefs(
    db: Session,
    payload: NutritionPrefsUpdateRequest,
) -> NutritionPrefsOut:
    cid = str(payload.client_id)
    row = db.query(NutritionPrefs).filter(NutritionPrefs.client_id == cid).first()
    if row is None:
        row = NutritionPrefs(client_id=cid)
        db.add(row)
    row.calories_goal_kcal = payload.calories_goal_kcal
    row.protein_goal_g = payload.protein_goal_g
    row.carbs_goal_g = payload.carbs_goal_g
    row.fat_goal_g = payload.fat_goal_g
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        row = db.query(NutritionPrefs).filter(NutritionPrefs.client_id == cid).first()
        if row is None:
            raise
        row.calories_goal_kcal = payload.calories_goal_kcal
        row.protein_goal_g = payload.protein_goal_g
        row.carbs_goal_g = payload.carbs_goal_g
        row.fat_goal_g = payload.fat_goal_g
        db.commit()
    db.refresh(row)
    logger.info("Nutrition prefs saved client=%s", cid)
    return NutritionPrefsOut(
        client_id=payload.client_id,
        calories_goal_kcal=row.calories_goal_kcal,
        protein_goal_g=row.protein_goal_g,
        carbs_goal_g=row.carbs_goal_g,
        fat_goal_g=row.fat_goal_g,
        source="prefs",
        updated_at=row.updated_at,
    )
