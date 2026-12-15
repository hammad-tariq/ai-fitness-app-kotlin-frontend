"""Assessment API — single create endpoint for Figma steps 1–9 + plan analyze."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Request, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.assessment import AssessmentCreateRequest, AssessmentResponse
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.assessment_service import (
    DuplicateAssessmentError,
    create_assessment,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/assessments", tags=["assessments"])


@router.post(
    "",
    response_model=AssessmentResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Submit full fitness assessment (single request)",
    description=(
        "Accepts all Figma assessment answers (steps 1–9) in one payload, "
        "persists them, and returns a rule-based analyzed plan (step 10). "
        "Mobile must collect answers locally — do not call this per screen."
    ),
)
def submit_assessment(
    request: Request,
    payload: AssessmentCreateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> AssessmentResponse:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.assessment_rate_limit,
        scope="assessment",
        client_id=str(payload.client_id),
    )
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    assert_client_owner(
        str(payload.client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="assessment",
    )
    try:
        return create_assessment(db, payload, settings)
    except DuplicateAssessmentError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=(
                f"An assessment already exists for client_id={exc.client_id}. "
                "Use a new client_id or disable ASSESSMENT_REJECT_DUPLICATE_CLIENT."
            ),
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail=str(exc),
        ) from exc
    except Exception:
        logger.exception("Failed to create assessment")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save assessment. Please try again.",
        ) from None
