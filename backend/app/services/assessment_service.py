"""Assessment persistence and plan attachment."""

from __future__ import annotations

import logging
from uuid import UUID

from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.entities import Assessment
from app.schemas.assessment import (
    DIET_PREFERENCE_LABELS,
    FITNESS_GOAL_LABELS,
    SLEEP_QUALITY_LABELS,
    AssessmentCreateRequest,
    AssessmentResponse,
    DietPreference,
    FitnessGoal,
    PlanAnalysis,
    SleepQuality,
)
from app.services.plan_analyzer import analyze_plan, weight_to_kg

logger = logging.getLogger(__name__)


class DuplicateAssessmentError(Exception):
    """Raised when reject-duplicate mode is on and client_id already exists."""

    def __init__(self, client_id: UUID) -> None:
        self.client_id = client_id
        super().__init__(f"Assessment already exists for client_id={client_id}")


def create_assessment(
    db: Session,
    payload: AssessmentCreateRequest,
    settings: Settings | None = None,
) -> AssessmentResponse:
    settings = settings or get_settings()
    client_id_str = str(payload.client_id)

    if settings.assessment_reject_duplicate_client:
        exists = (
            db.query(Assessment.id)
            .filter(Assessment.client_id == client_id_str)
            .limit(1)
            .first()
        )
        if exists:
            raise DuplicateAssessmentError(payload.client_id)

    plan = analyze_plan(payload, settings)
    weight_kg = weight_to_kg(payload.weight, payload.weight_unit)

    row = Assessment(
        client_id=client_id_str,
        fitness_goal=payload.fitness_goal.value,
        gender=payload.gender.value,
        weight=float(payload.weight),
        weight_unit=payload.weight_unit.value,
        weight_kg=weight_kg,
        age=payload.age,
        previous_fitness_experience=payload.previous_fitness_experience,
        physical_limitations=list(payload.physical_limitations),
        diet_preference=payload.diet_preference.value,
        commitment_days=payload.commitment_days,
        sleep_quality=payload.sleep_quality.value,
        plan_json=plan.model_dump(mode="json"),
    )

    db.add(row)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        logger.exception("Integrity error creating assessment for %s", client_id_str)
        raise
    db.refresh(row)

    logger.info(
        "Assessment created id=%s client_id=%s goal=%s days=%s",
        row.id,
        client_id_str,
        row.fitness_goal,
        row.commitment_days,
    )
    return _to_response(row, plan)


def _to_response(row: Assessment, plan: PlanAnalysis | None = None) -> AssessmentResponse:
    goal = FitnessGoal(row.fitness_goal)
    diet = DietPreference(row.diet_preference)
    sleep = SleepQuality(row.sleep_quality)
    if plan is None:
        plan = PlanAnalysis.model_validate(row.plan_json)

    return AssessmentResponse(
        id=row.id,
        client_id=UUID(row.client_id),
        fitness_goal=goal,
        fitness_goal_label=FITNESS_GOAL_LABELS[goal],
        gender=row.gender,  # type: ignore[arg-type]
        weight=row.weight,
        weight_unit=row.weight_unit,  # type: ignore[arg-type]
        weight_kg=row.weight_kg,
        age=row.age,
        previous_fitness_experience=row.previous_fitness_experience,
        physical_limitations=list(row.physical_limitations or []),
        diet_preference=diet,
        diet_preference_label=DIET_PREFERENCE_LABELS[diet],
        commitment_days=row.commitment_days,
        sleep_quality=sleep,
        sleep_quality_label=SLEEP_QUALITY_LABELS[sleep],
        plan=plan,
        created_at=row.created_at,
    )
