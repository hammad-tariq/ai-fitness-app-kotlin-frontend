"""Meal planner day view + recipes (SQLite + Postgres)."""

from __future__ import annotations

import logging
from datetime import date
from uuid import UUID

from sqlalchemy import func, or_
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import MealPlanEntry, Recipe
from app.schemas.food_scan import MEAL_TYPE_LABELS, MealType
from app.schemas.meal_plan import (
    DayNutritionOut,
    MealEntrySource,
    MealPlanDayResponse,
    MealPlanEntryCreateRequest,
    MealPlanEntryFromScanRequest,
    MealPlanSlotOut,
    RecipeCreateRequest,
    RecipeDetailOut,
    RecipeListResponse,
    RecipeSummaryOut,
)

logger = logging.getLogger(__name__)

_MEAL_SLOTS = (
    MealType.BREAKFAST,
    MealType.LUNCH,
    MealType.SNACK,
    MealType.DINNER,
)

_BUILTIN_RECIPES: tuple[dict, ...] = (
    {
        "title": "Roasted Sweet Potato & Eggplant Pitas",
        "description": "Warm pita pockets with roasted veg and yogurt sauce.",
        "meal_type": "breakfast",
        "prep_minutes": 35,
        "servings": 2,
        "calories_kcal": 365,
        "protein_g": 14,
        "carbs_g": 48,
        "fat_g": 12,
        "fiber_g": 8,
        "ingredients": [
            "Sweet potato",
            "Eggplant",
            "Whole wheat pita",
            "Greek yogurt",
            "Lemon",
            "Garlic",
            "Olive oil",
            "Parsley",
        ],
        "steps": [
            "Roast cubed sweet potato and eggplant until tender.",
            "Warm pitas and fill with vegetables.",
            "Drizzle yogurt-lemon sauce and serve.",
        ],
    },
    {
        "title": "Roasted Sweet Potato & Eggplant Pitas",
        "description": "Same pita bowl — lunch portion.",
        "meal_type": "lunch",
        "prep_minutes": 35,
        "servings": 2,
        "calories_kcal": 365,
        "protein_g": 14,
        "carbs_g": 48,
        "fat_g": 12,
        "fiber_g": 8,
        "ingredients": [
            "Sweet potato",
            "Eggplant",
            "Whole wheat pita",
            "Greek yogurt",
            "Lemon",
            "Garlic",
            "Olive oil",
            "Parsley",
        ],
        "steps": [
            "Roast vegetables.",
            "Assemble pitas.",
            "Serve warm.",
        ],
    },
    {
        "title": "Greek Yogurt Berry Bowl",
        "description": "High-protein snack with berries and seeds.",
        "meal_type": "snack",
        "prep_minutes": 5,
        "servings": 1,
        "calories_kcal": 280,
        "protein_g": 22,
        "carbs_g": 28,
        "fat_g": 8,
        "fiber_g": 5,
        "ingredients": [
            "Greek yogurt",
            "Mixed berries",
            "Honey",
            "Chia seeds",
            "Almonds",
        ],
        "steps": ["Add yogurt to a bowl.", "Top with berries, honey, and seeds."],
    },
    {
        "title": "One-Pan Chicken and Rice",
        "description": "Simple dinner skillet — protein + carbs.",
        "meal_type": "dinner",
        "prep_minutes": 40,
        "servings": 3,
        "calories_kcal": 520,
        "protein_g": 38,
        "carbs_g": 45,
        "fat_g": 18,
        "fiber_g": 3,
        "ingredients": [
            "Chicken thighs",
            "Rice",
            "Onion",
            "Garlic",
            "Broth",
            "Olive oil",
            "Spices",
        ],
        "steps": [
            "Brown chicken.",
            "Add rice and broth; simmer covered.",
            "Rest 5 minutes and serve.",
        ],
    },
)


class RecipeNotFoundError(Exception):
    pass


class MealPlanEntryNotFoundError(Exception):
    pass


class RecipeQuotaExceededError(Exception):
    pass


class RecipeForbiddenError(Exception):
    pass


def ensure_builtin_recipes(db: Session) -> None:
    """Idempotent seed of shared catalog recipes."""
    count = (
        db.query(func.count(Recipe.id)).filter(Recipe.is_builtin.is_(True)).scalar() or 0
    )
    if int(count) >= len(_BUILTIN_RECIPES):
        return
    existing_titles = {
        (r.title, r.meal_type)
        for r in db.query(Recipe.title, Recipe.meal_type)
        .filter(Recipe.is_builtin.is_(True))
        .all()
    }
    added = 0
    for spec in _BUILTIN_RECIPES:
        key = (spec["title"], spec["meal_type"])
        if key in existing_titles:
            continue
        db.add(
            Recipe(
                client_id=None,
                is_builtin=True,
                title=spec["title"],
                description=spec["description"],
                meal_type=spec["meal_type"],
                prep_minutes=spec["prep_minutes"],
                servings=spec["servings"],
                calories_kcal=spec["calories_kcal"],
                protein_g=spec["protein_g"],
                carbs_g=spec["carbs_g"],
                fat_g=spec["fat_g"],
                fiber_g=spec["fiber_g"],
                ingredients=list(spec["ingredients"]),
                steps=list(spec["steps"]),
            )
        )
        added += 1
    if added:
        db.commit()
        logger.info("Seeded %d builtin recipes", added)


def _ingredient_count(ingredients: list | None) -> int:
    return len(ingredients or [])


def _to_recipe_summary(
    row: Recipe, *, already_added: bool = False
) -> RecipeSummaryOut:
    meal = MealType(row.meal_type)
    return RecipeSummaryOut(
        id=row.id,
        title=row.title,
        meal_type=meal,
        meal_type_label=MEAL_TYPE_LABELS[meal],
        calories_kcal=row.calories_kcal,
        ingredient_count=_ingredient_count(row.ingredients),
        thumbnail_url=row.thumbnail_url,
        is_builtin=bool(row.is_builtin),
        already_added=already_added,
    )


def _to_recipe_detail(row: Recipe) -> RecipeDetailOut:
    base = _to_recipe_summary(row)
    return RecipeDetailOut(
        **base.model_dump(),
        client_id=UUID(row.client_id) if row.client_id else None,
        description=row.description,
        prep_minutes=row.prep_minutes,
        servings=row.servings,
        protein_g=row.protein_g,
        carbs_g=row.carbs_g,
        fat_g=row.fat_g,
        fiber_g=row.fiber_g,
        ingredients=list(row.ingredients or []),
        steps=list(row.steps or []),
        created_at=row.created_at,
        updated_at=row.updated_at,
    )


def _to_slot(row: MealPlanEntry) -> MealPlanSlotOut:
    meal = MealType(row.meal_type)
    return MealPlanSlotOut(
        entry_id=row.id,
        recipe_id=row.recipe_id,
        title=row.title,
        calories_kcal=row.calories_kcal,
        protein_g=row.protein_g,
        carbs_g=row.carbs_g,
        fat_g=row.fat_g,
        fiber_g=row.fiber_g,
        ingredient_count=row.ingredient_count,
        thumbnail_url=row.thumbnail_url,
        source=MealEntrySource(row.source),
        meal_type=meal,
        meal_type_label=MEAL_TYPE_LABELS[meal],
    )


def create_recipe(
    db: Session,
    payload: RecipeCreateRequest,
    *,
    settings: Settings | None = None,
) -> RecipeDetailOut:
    settings = settings or get_settings()
    cid = str(payload.client_id)
    count = (
        db.query(func.count(Recipe.id))
        .filter(Recipe.client_id == cid, Recipe.is_builtin.is_(False))
        .scalar()
        or 0
    )
    if int(count) >= settings.meal_plan_max_recipes_per_client:
        raise RecipeQuotaExceededError(
            f"At most {settings.meal_plan_max_recipes_per_client} recipes per client"
        )
    row = Recipe(
        client_id=cid,
        is_builtin=False,
        title=payload.title,
        description=payload.description,
        meal_type=payload.meal_type.value,
        prep_minutes=payload.prep_minutes,
        servings=float(payload.servings),
        calories_kcal=float(payload.calories_kcal),
        protein_g=payload.protein_g,
        carbs_g=payload.carbs_g,
        fat_g=payload.fat_g,
        fiber_g=payload.fiber_g,
        ingredients=list(payload.ingredients),
        steps=list(payload.steps),
        thumbnail_url=payload.thumbnail_url,
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    logger.info("Recipe created id=%s client=%s", row.id, cid)
    return _to_recipe_detail(row)


def list_recipes(
    db: Session,
    *,
    client_id: UUID | None = None,
    meal_type: MealType | None = None,
    q: str | None = None,
    mine_only: bool = False,
    plan_date: date | None = None,
    limit: int | None = None,
    offset: int = 0,
    settings: Settings | None = None,
) -> RecipeListResponse:
    settings = settings or get_settings()
    ensure_builtin_recipes(db)
    take = (
        settings.meal_plan_recipe_list_default_limit
        if limit is None
        else min(max(1, limit), settings.meal_plan_recipe_list_max_limit)
    )
    skip = max(0, offset)

    query = db.query(Recipe)
    if mine_only:
        if client_id is None:
            raise ValueError("client_id required for mine_only")
        query = query.filter(
            Recipe.client_id == str(client_id), Recipe.is_builtin.is_(False)
        )
    else:
        # Catalog: builtins + this client's recipes
        if client_id is not None:
            query = query.filter(
                or_(
                    Recipe.is_builtin.is_(True),
                    Recipe.client_id == str(client_id),
                )
            )
        else:
            query = query.filter(Recipe.is_builtin.is_(True))

    if meal_type is not None:
        query = query.filter(Recipe.meal_type == meal_type.value)
    if q:
        pattern = f"%{q.strip().lower()}%"
        query = query.filter(func.lower(Recipe.title).like(pattern))

    total = query.with_entities(func.count(Recipe.id)).scalar() or 0
    rows = (
        query.order_by(Recipe.is_builtin.desc(), Recipe.title.asc(), Recipe.id.asc())
        .offset(skip)
        .limit(take)
        .all()
    )

    added_recipe_ids: set[int] = set()
    if client_id is not None and plan_date is not None and meal_type is not None:
        entries = (
            db.query(MealPlanEntry.recipe_id)
            .filter(
                MealPlanEntry.client_id == str(client_id),
                MealPlanEntry.plan_date == plan_date.isoformat(),
                MealPlanEntry.meal_type == meal_type.value,
                MealPlanEntry.recipe_id.isnot(None),
            )
            .all()
        )
        added_recipe_ids = {e[0] for e in entries if e[0] is not None}

    items = [
        _to_recipe_summary(r, already_added=r.id in added_recipe_ids) for r in rows
    ]
    empty_hint = None
    if int(total) == 0:
        empty_hint = "Can't find it? Create your own meal"
    return RecipeListResponse(total=int(total), items=items, empty_hint=empty_hint)


def get_recipe(db: Session, recipe_id: int, *, client_id: UUID | None = None) -> RecipeDetailOut:
    ensure_builtin_recipes(db)
    row = db.query(Recipe).filter(Recipe.id == recipe_id).first()
    if row is None:
        raise RecipeNotFoundError()
    if row.is_builtin:
        return _to_recipe_detail(row)
    if client_id is None or row.client_id != str(client_id):
        raise RecipeForbiddenError()
    return _to_recipe_detail(row)


def delete_recipe(db: Session, *, client_id: UUID, recipe_id: int) -> None:
    row = db.query(Recipe).filter(Recipe.id == recipe_id).first()
    if row is None:
        raise RecipeNotFoundError()
    if row.is_builtin or row.client_id != str(client_id):
        raise RecipeForbiddenError()
    db.delete(row)
    db.commit()
    logger.info("Recipe deleted id=%s client=%s", recipe_id, client_id)


def _upsert_entry_row(
    db: Session,
    *,
    client_id: str,
    plan_date: str,
    meal_type: str,
    recipe_id: int | None,
    title: str,
    calories_kcal: float,
    protein_g: float | None,
    carbs_g: float | None,
    fat_g: float | None,
    fiber_g: float | None,
    ingredient_count: int,
    thumbnail_url: str | None,
    source: str,
) -> MealPlanEntry:
    existing = (
        db.query(MealPlanEntry)
        .filter(
            MealPlanEntry.client_id == client_id,
            MealPlanEntry.plan_date == plan_date,
            MealPlanEntry.meal_type == meal_type,
        )
        .first()
    )
    if existing is None:
        row = MealPlanEntry(
            client_id=client_id,
            plan_date=plan_date,
            meal_type=meal_type,
            recipe_id=recipe_id,
            title=title,
            calories_kcal=calories_kcal,
            protein_g=protein_g,
            carbs_g=carbs_g,
            fat_g=fat_g,
            fiber_g=fiber_g,
            ingredient_count=ingredient_count,
            thumbnail_url=thumbnail_url,
            source=source,
        )
        db.add(row)
        try:
            db.commit()
        except IntegrityError:
            db.rollback()
            existing = (
                db.query(MealPlanEntry)
                .filter(
                    MealPlanEntry.client_id == client_id,
                    MealPlanEntry.plan_date == plan_date,
                    MealPlanEntry.meal_type == meal_type,
                )
                .first()
            )
            if existing is None:
                raise
            existing.recipe_id = recipe_id
            existing.title = title
            existing.calories_kcal = calories_kcal
            existing.protein_g = protein_g
            existing.carbs_g = carbs_g
            existing.fat_g = fat_g
            existing.fiber_g = fiber_g
            existing.ingredient_count = ingredient_count
            existing.thumbnail_url = thumbnail_url
            existing.source = source
            db.commit()
            db.refresh(existing)
            return existing
        db.refresh(row)
        return row

    existing.recipe_id = recipe_id
    existing.title = title
    existing.calories_kcal = calories_kcal
    existing.protein_g = protein_g
    existing.carbs_g = carbs_g
    existing.fat_g = fat_g
    existing.fiber_g = fiber_g
    existing.ingredient_count = ingredient_count
    existing.thumbnail_url = thumbnail_url
    existing.source = source
    db.commit()
    db.refresh(existing)
    return existing


def add_plan_entry(
    db: Session,
    payload: MealPlanEntryCreateRequest,
) -> MealPlanSlotOut:
    cid = str(payload.client_id)
    plan_date = payload.plan_date.isoformat()
    meal_type = payload.meal_type.value

    if payload.recipe_id is not None:
        recipe = db.query(Recipe).filter(Recipe.id == payload.recipe_id).first()
        if recipe is None:
            raise RecipeNotFoundError()
        if not recipe.is_builtin and recipe.client_id != cid:
            raise RecipeForbiddenError()
        row = _upsert_entry_row(
            db,
            client_id=cid,
            plan_date=plan_date,
            meal_type=meal_type,
            recipe_id=recipe.id,
            title=recipe.title,
            calories_kcal=float(recipe.calories_kcal),
            protein_g=recipe.protein_g,
            carbs_g=recipe.carbs_g,
            fat_g=recipe.fat_g,
            fiber_g=recipe.fiber_g,
            ingredient_count=_ingredient_count(recipe.ingredients),
            thumbnail_url=recipe.thumbnail_url,
            source=MealEntrySource.RECIPE.value,
        )
    else:
        assert payload.title is not None and payload.calories_kcal is not None
        row = _upsert_entry_row(
            db,
            client_id=cid,
            plan_date=plan_date,
            meal_type=meal_type,
            recipe_id=None,
            title=payload.title.strip(),
            calories_kcal=float(payload.calories_kcal),
            protein_g=payload.protein_g,
            carbs_g=payload.carbs_g,
            fat_g=payload.fat_g,
            fiber_g=payload.fiber_g,
            ingredient_count=len(payload.ingredients),
            thumbnail_url=payload.thumbnail_url,
            source=MealEntrySource.CUSTOM.value,
        )
    logger.info(
        "Meal plan entry upserted id=%s client=%s date=%s type=%s",
        row.id,
        cid,
        plan_date,
        meal_type,
    )
    return _to_slot(row)


def add_plan_entry_from_scan(
    db: Session,
    payload: MealPlanEntryFromScanRequest,
) -> MealPlanSlotOut:
    row = _upsert_entry_row(
        db,
        client_id=str(payload.client_id),
        plan_date=payload.plan_date.isoformat(),
        meal_type=payload.meal_type.value,
        recipe_id=None,
        title=payload.title,
        calories_kcal=float(payload.calories_kcal),
        protein_g=payload.protein_g,
        carbs_g=payload.carbs_g,
        fat_g=payload.fat_g,
        fiber_g=payload.fiber_g,
        ingredient_count=payload.ingredient_count,
        thumbnail_url=payload.thumbnail_url,
        source=MealEntrySource.SCAN.value,
    )
    return _to_slot(row)


def delete_plan_entry(db: Session, *, client_id: UUID, entry_id: int) -> None:
    row = (
        db.query(MealPlanEntry)
        .filter(
            MealPlanEntry.id == entry_id,
            MealPlanEntry.client_id == str(client_id),
        )
        .first()
    )
    if row is None:
        raise MealPlanEntryNotFoundError()
    db.delete(row)
    db.commit()
    logger.info("Meal plan entry deleted id=%s client=%s", entry_id, client_id)


def get_day_plan(
    db: Session,
    *,
    client_id: UUID,
    plan_date: date,
) -> MealPlanDayResponse:
    ensure_builtin_recipes(db)
    cid = str(client_id)
    day = plan_date.isoformat()
    rows = (
        db.query(MealPlanEntry)
        .filter(MealPlanEntry.client_id == cid, MealPlanEntry.plan_date == day)
        .all()
    )
    by_type = {r.meal_type: r for r in rows}
    slots: dict[str, MealPlanSlotOut | None] = {}
    calories = protein = carbs = fat = 0.0
    meals_with_data = 0
    for mt in _MEAL_SLOTS:
        row = by_type.get(mt.value)
        if row is None:
            slots[mt.value] = None
            continue
        slots[mt.value] = _to_slot(row)
        meals_with_data += 1
        calories += float(row.calories_kcal or 0)
        protein += float(row.protein_g or 0)
        carbs += float(row.carbs_g or 0)
        fat += float(row.fat_g or 0)

    from app.services.nutrition_prefs_service import resolve_goals  # noqa: PLC0415

    goals = resolve_goals(db, client_id)

    def _ratio(consumed: float, goal: float) -> float:
        if goal <= 0:
            return 0.0
        return round(min(1.0, consumed / goal), 4)

    nutrition = DayNutritionOut(
        calories_kcal=round(calories, 1),
        protein_g=round(protein, 1),
        carbs_g=round(carbs, 1),
        fat_g=round(fat, 1),
        calories_goal_kcal=float(goals.calories_goal_kcal),
        protein_goal_g=float(goals.protein_goal_g),
        carbs_goal_g=float(goals.carbs_goal_g),
        fat_goal_g=float(goals.fat_goal_g),
        calories_progress_ratio=_ratio(calories, goals.calories_goal_kcal),
        protein_progress_ratio=_ratio(protein, goals.protein_goal_g),
        carbs_progress_ratio=_ratio(carbs, goals.carbs_goal_g),
        fat_progress_ratio=_ratio(fat, goals.fat_goal_g),
        goals_source=goals.source,
        meals_with_data=meals_with_data,
        meals_total=4,
        status_text=f"{meals_with_data} of 4 meals have Data.",
    )
    return MealPlanDayResponse(
        client_id=client_id,
        plan_date=day,
        nutrition=nutrition,
        slots=slots,
    )
