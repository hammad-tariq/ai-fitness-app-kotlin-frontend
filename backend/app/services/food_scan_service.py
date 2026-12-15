"""Food scan analyze + private meal logs (CPU classifier + local nutrition)."""

from __future__ import annotations

import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID

from PIL import Image
from sqlalchemy import func
from sqlalchemy.orm import Session, joinedload

from app.config import Settings, get_settings
from app.database.entities import Food, FoodScanLog
from app.schemas.food_scan import (
    MEAL_TYPE_LABELS,
    FoodScanAnalyzeResponse,
    FoodScanBulkDeleteResponse,
    FoodScanItemOut,
    FoodScanLogCreateRequest,
    FoodScanLogDetailOut,
    FoodScanLogListResponse,
    FoodScanLogSummaryOut,
    FoodScanMacros,
    MealType,
)
from app.services.food_classifier import get_classifier
from app.services.food_search import get_food_by_classifier_label
from app.services.nutrition_service import (
    NUTRIENT_KEYS,
    _lookup_amount,
    _nutrient_map,
    get_common_servings,
    scale_nutrient,
)

logger = logging.getLogger(__name__)


class FoodScanNotFoundError(Exception):
    pass


class FoodScanQuotaExceededError(Exception):
    pass


class FoodScanAnalyzeError(Exception):
    pass


class FoodScanModelUnavailableError(FoodScanAnalyzeError):
    """Classifier not loaded — callers should answer 503, not 422."""


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _as_aware(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def suggest_meal_type(when: datetime | None = None) -> MealType:
    hour = _as_aware(when or _utcnow()).hour
    if 5 <= hour < 11:
        return MealType.BREAKFAST
    if 11 <= hour < 15:
        return MealType.LUNCH
    if 17 <= hour < 22:
        return MealType.DINNER
    return MealType.SNACK


def _time_display(dt: datetime) -> str:
    local = _as_aware(dt)
    hour = local.hour % 12 or 12
    ampm = "AM" if local.hour < 12 else "PM"
    return f"{hour}:{local.minute:02d} {ampm}"


def _build_tag(
    *,
    total_kcal: float,
    total_grams: float,
    protein_g: float | None,
    is_approximate: bool,
) -> str:
    if total_grams <= 0:
        return "Estimate only — confirm serving size"
    kcal_per_100 = total_kcal * 100.0 / total_grams
    protein_pct = None
    if protein_g is not None and total_kcal > 0:
        protein_pct = (protein_g * 4.0) / total_kcal

    density = (
        "calorie dense"
        if kcal_per_100 >= 220
        else "moderate calories"
        if kcal_per_100 >= 120
        else "lighter calories"
    )
    protein_note = (
        "high protein"
        if protein_pct is not None and protein_pct >= 0.25
        else "balanced protein"
        if protein_pct is not None and protein_pct >= 0.12
        else "lower protein"
    )
    prefix = "Approximate; " if is_approximate else ""
    # Figma-style: "Moderate; high protein but calorie dense"
    level = "Moderate" if 120 <= kcal_per_100 < 280 else ("Light" if kcal_per_100 < 120 else "Rich")
    return f"{prefix}{level}; {protein_note} but {density}"


def _macros_for_food(food: Food, grams: float) -> dict[str, float | None]:
    nmap = _nutrient_map(food.nutrients)
    out: dict[str, float | None] = {}
    for key, aliases in NUTRIENT_KEYS.items():
        per_100, _ = _lookup_amount(nmap, aliases)
        out[key] = scale_nutrient(per_100, grams)
    return out


def _default_grams(food: Food, settings: Settings) -> float:
    servings = get_common_servings(food)
    if servings:
        # Prefer a "medium" style option when present
        for s in servings:
            if s.get("grams", 0) >= 150:
                return float(s["grams"])
        return float(servings[0]["grams"])
    return float(settings.food_scan_default_serving_g)


def analyze_image(
    db: Session,
    image: Image.Image,
    *,
    settings: Settings | None = None,
) -> FoodScanAnalyzeResponse:
    settings = settings or get_settings()
    classifier = get_classifier()
    if not classifier.is_loaded:
        logger.warning("Food scan unavailable: %s", classifier.error)
        raise FoodScanModelUnavailableError("Food classifier is not available.")

    try:
        results = classifier.predict(image, top_k=settings.top_k_predictions)
    except Exception as exc:  # noqa: BLE001
        logger.exception("Classifier failed during food scan")
        raise FoodScanAnalyzeError("Prediction failed.") from exc

    items: list[FoodScanItemOut] = []
    any_approx = False
    for idx, pred in enumerate(results):
        if pred.confidence < settings.food_scan_min_item_confidence and idx > 0:
            continue
        food = get_food_by_classifier_label(db, pred.label)
        if food is None:
            # Still show unmatched top label as informational item with 0 nutrition
            if idx == 0:
                items.append(
                    FoodScanItemOut(
                        name=pred.display_name,
                        food_id=None,
                        label=pred.label,
                        confidence=round(pred.confidence, 4),
                        grams=settings.food_scan_default_serving_g,
                        kcal=0.0,
                    )
                )
            continue

        # Eager nutrients if not loaded
        if not food.nutrients:
            food = (
                db.query(Food)
                .options(joinedload(Food.nutrients))
                .filter(Food.id == food.id)
                .first()
            ) or food

        grams = _default_grams(food, settings)
        # Secondary predictions get a smaller share so totals stay realistic
        if idx > 0:
            grams = round(grams * 0.45, 1)
        macros = _macros_for_food(food, grams)
        any_approx = any_approx or bool(food.is_approximate)
        items.append(
            FoodScanItemOut(
                name=food.name,
                food_id=food.id,
                label=pred.label,
                confidence=round(pred.confidence, 4),
                grams=grams,
                kcal=float(macros.get("calories") or 0.0),
                protein_g=macros.get("protein"),
                carbs_g=macros.get("carbohydrates"),
                fat_g=macros.get("fat"),
                fiber_g=macros.get("fiber"),
            )
        )
        if len(items) >= settings.food_scan_max_items:
            break

    if not items and results:
        top = results[0]
        items.append(
            FoodScanItemOut(
                name=top.display_name,
                food_id=None,
                label=top.label,
                confidence=round(top.confidence, 4),
                grams=settings.food_scan_default_serving_g,
                kcal=0.0,
            )
        )
    if not items:
        raise FoodScanAnalyzeError("Could not identify food in the image.")

    total_grams = round(sum(i.grams for i in items), 2)
    total_kcal = round(sum(i.kcal for i in items), 2)

    def _sum(attr: str) -> float | None:
        vals = [getattr(i, attr) for i in items if getattr(i, attr) is not None]
        if not vals:
            return None
        return round(float(sum(vals)), 2)

    protein = _sum("protein_g")
    macros = FoodScanMacros(
        protein_g=protein,
        carbs_g=_sum("carbs_g"),
        fat_g=_sum("fat_g"),
        fiber_g=_sum("fiber_g"),
        sugar_g=None,
    )
    primary = items[0]
    title = primary.name
    tag = _build_tag(
        total_kcal=total_kcal,
        total_grams=total_grams,
        protein_g=protein,
        is_approximate=any_approx or primary.food_id is None,
    )
    top_pred = results[0] if results else None
    return FoodScanAnalyzeResponse(
        title=title,
        tag=tag,
        servings=1.0,
        total_grams=total_grams,
        total_kcal=total_kcal,
        macros=macros,
        items=items,
        predicted_label=top_pred.label if top_pred else primary.label,
        confidence=round(top_pred.confidence, 4) if top_pred else primary.confidence,
        suggested_meal_type=suggest_meal_type(),
    )


def _to_summary(row: FoodScanLog) -> FoodScanLogSummaryOut:
    meal = MealType(row.meal_type)
    return FoodScanLogSummaryOut(
        id=row.id,
        client_id=UUID(row.client_id),
        title=row.title,
        meal_type=meal,
        meal_type_label=MEAL_TYPE_LABELS[meal],
        logged_at=row.logged_at,
        time_display=_time_display(row.logged_at),
        total_kcal=row.total_kcal,
        thumbnail_url=row.thumbnail_url,
    )


def _to_detail(row: FoodScanLog) -> FoodScanLogDetailOut:
    base = _to_summary(row)
    items = [FoodScanItemOut.model_validate(i) for i in (row.items_json or [])]
    return FoodScanLogDetailOut(
        **base.model_dump(),
        tag=row.tag,
        servings=row.servings,
        total_grams=row.total_grams,
        macros=FoodScanMacros(
            protein_g=row.protein_g,
            carbs_g=row.carbs_g,
            fat_g=row.fat_g,
            fiber_g=row.fiber_g,
            sugar_g=row.sugar_g,
        ),
        items=items,
        predicted_label=row.predicted_label,
        confidence=row.confidence,
        created_at=row.created_at,
        updated_at=row.updated_at,
    )


def create_log(
    db: Session,
    payload: FoodScanLogCreateRequest,
    *,
    settings: Settings | None = None,
) -> FoodScanLogDetailOut:
    settings = settings or get_settings()
    cid = str(payload.client_id)
    logged_at = _as_aware(payload.logged_at) if payload.logged_at else _utcnow()
    if logged_at > _utcnow() + timedelta(minutes=5):
        raise ValueError("logged_at cannot be in the future")

    count = (
        db.query(func.count(FoodScanLog.id)).filter(FoodScanLog.client_id == cid).scalar()
        or 0
    )
    if int(count) >= settings.food_scan_max_logs_per_client:
        raise FoodScanQuotaExceededError(
            f"At most {settings.food_scan_max_logs_per_client} food scan logs per client"
        )

    row = FoodScanLog(
        client_id=cid,
        title=payload.title,
        tag=payload.tag,
        meal_type=payload.meal_type.value,
        servings=float(payload.servings),
        total_grams=float(payload.total_grams),
        total_kcal=float(payload.total_kcal),
        protein_g=payload.macros.protein_g,
        carbs_g=payload.macros.carbs_g,
        fat_g=payload.macros.fat_g,
        fiber_g=payload.macros.fiber_g,
        sugar_g=payload.macros.sugar_g,
        items_json=[i.model_dump(mode="json") for i in payload.items],
        predicted_label=payload.predicted_label,
        confidence=payload.confidence,
        thumbnail_url=payload.thumbnail_url,
        logged_at=logged_at,
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    logger.info("Food scan log created id=%s client=%s", row.id, cid)
    return _to_detail(row)


def list_logs(
    db: Session,
    *,
    client_id: UUID,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> FoodScanLogListResponse:
    settings = settings or get_settings()
    take = (
        settings.food_scan_list_default_limit
        if limit is None
        else min(max(1, limit), settings.food_scan_list_max_limit)
    )
    skip = max(0, offset)
    cid = str(client_id)
    base = db.query(FoodScanLog).filter(FoodScanLog.client_id == cid)
    total = base.with_entities(func.count(FoodScanLog.id)).scalar() or 0
    rows = (
        base.order_by(FoodScanLog.logged_at.desc(), FoodScanLog.id.desc())
        .offset(skip)
        .limit(take)
        .all()
    )
    return FoodScanLogListResponse(
        total=int(total),
        items=[_to_summary(r) for r in rows],
    )


def get_log(db: Session, *, client_id: UUID, log_id: int) -> FoodScanLogDetailOut:
    row = (
        db.query(FoodScanLog)
        .filter(FoodScanLog.id == log_id, FoodScanLog.client_id == str(client_id))
        .first()
    )
    if row is None:
        raise FoodScanNotFoundError()
    return _to_detail(row)


def bulk_delete_logs(
    db: Session,
    *,
    client_id: UUID,
    ids: list[int],
) -> FoodScanBulkDeleteResponse:
    deleted = (
        db.query(FoodScanLog)
        .filter(FoodScanLog.client_id == str(client_id), FoodScanLog.id.in_(ids))
        .delete(synchronize_session=False)
    )
    db.commit()
    logger.info("Food scan logs deleted count=%s client=%s", deleted, client_id)
    return FoodScanBulkDeleteResponse(deleted=int(deleted or 0))
