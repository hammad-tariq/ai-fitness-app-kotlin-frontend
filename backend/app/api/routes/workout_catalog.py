"""Exercise library, music, prefs, and workout sessions."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, Response, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.workout_catalog import (
    ExerciseDetailOut,
    ExerciseListResponse,
    FocusAreaOut,
    WorkoutMusicOut,
    WorkoutPrefsOut,
    WorkoutPrefsUpdateRequest,
    WorkoutSessionCompleteRequest,
    WorkoutSessionOut,
    WorkoutSessionStartRequest,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.workout_catalog_service import (
    ExerciseNotFoundError,
    WorkoutSessionConflictError,
    WorkoutSessionNotFoundError,
    complete_session,
    get_exercise,
    get_prefs,
    list_exercises,
    list_focus_areas,
    list_music,
    start_session,
    upsert_prefs,
)
from app.services.workout_service import WorkoutNotFoundError

logger = logging.getLogger(__name__)
router = APIRouter(tags=["workout-catalog"])


def _rate(request: Request, settings: Settings) -> None:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )


def _access(
    *,
    owner_client_id: UUID | str,
    x_client_id: UUID | None,
    x_api_key: str | None,
    authorization: str | None,
    settings: Settings,
) -> None:
    assert_client_owner(
        str(owner_client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="workout prefs",
    )


@router.get(
    "/api/focus-areas",
    response_model=list[FocusAreaOut],
    summary="Focus area chips (Chest, Abs, Back, Arms, Legs)",
)
def get_focus_areas(
    request: Request,
    settings: Settings = Depends(get_settings),
) -> list[FocusAreaOut]:
    _rate(request, settings)
    return list_focus_areas()


@router.get(
    "/api/exercises",
    response_model=ExerciseListResponse,
    summary="Exercise library (search / filter by focus)",
)
def get_exercises(
    request: Request,
    focus: str | None = Query(default=None),
    q: str | None = Query(default=None, max_length=120),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> ExerciseListResponse:
    _rate(request, settings)
    return list_exercises(
        db, focus=focus, q=q, limit=limit, offset=offset, settings=settings
    )


@router.get(
    "/api/exercises/{exercise_id}",
    response_model=ExerciseDetailOut,
    summary="Exercise instruction detail",
)
def get_exercise_detail(
    request: Request,
    exercise_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> ExerciseDetailOut:
    _rate(request, settings)
    try:
        return get_exercise(db, exercise_id)
    except ExerciseNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found"
        ) from exc


@router.get(
    "/api/workout-music",
    response_model=list[WorkoutMusicOut],
    summary="Background music tracks for workout settings",
)
def get_workout_music(
    request: Request,
    settings: Settings = Depends(get_settings),
) -> list[WorkoutMusicOut]:
    _rate(request, settings)
    return list_music()


@router.get(
    "/api/workout-prefs",
    response_model=WorkoutPrefsOut,
    summary="Get saved workout player preferences",
)
def get_workout_prefs(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutPrefsOut:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_prefs(db, client_id, settings=settings)


@router.put(
    "/api/workout-prefs",
    response_model=WorkoutPrefsOut,
    summary="Save workout player preferences",
)
def put_workout_prefs(
    request: Request,
    payload: WorkoutPrefsUpdateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutPrefsOut:
    _rate(request, settings)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return upsert_prefs(db, payload)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save workout prefs")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save workout preferences. Please try again.",
        ) from None


@router.post(
    "/api/workout-sessions/start",
    response_model=WorkoutSessionOut,
    status_code=status.HTTP_201_CREATED,
    summary="Start Exercise — begin a workout session",
)
def post_start_workout_session(
    request: Request,
    payload: WorkoutSessionStartRequest,
    response: Response,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutSessionOut:
    _rate(request, settings)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        result, created = start_session(db, payload)
        if not created:
            response.status_code = status.HTTP_200_OK
        return result
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc
    except Exception:
        logger.exception("Failed to start workout session")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not start workout session. Please try again.",
        ) from None


@router.post(
    "/api/workout-sessions/{session_id}/complete",
    response_model=WorkoutSessionOut,
    summary="Complete a workout session",
)
def post_complete_workout_session(
    request: Request,
    session_id: int,
    payload: WorkoutSessionCompleteRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutSessionOut:
    _rate(request, settings)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=payload.client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return complete_session(db, session_id, payload, settings=settings)
    except WorkoutSessionNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Workout session not found"
        ) from exc
    except WorkoutSessionConflictError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to complete workout session")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not complete workout session. Please try again.",
        ) from None
