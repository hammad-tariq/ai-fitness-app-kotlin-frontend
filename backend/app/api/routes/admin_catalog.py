"""Admin-only catalog helpers (does not change mobile workout/exercise read APIs)."""

from __future__ import annotations

import json
import logging
from typing import Annotated

from fastapi import (
    APIRouter,
    Depends,
    File,
    Form,
    Header,
    HTTPException,
    Request,
    UploadFile,
    status,
)
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.workout_catalog import ExerciseDetailOut
from app.security.api_key import verify_admin_api_key
from app.security.rate_limit import enforce_rate_limit
from app.services.s3_storage import S3ConfigError, S3UploadError, delete_keys_async, upload_file
from app.services.workout_catalog_service import (
    ExerciseNotFoundError,
    create_exercise,
    delete_exercise,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/admin", tags=["admin"])


def _require_admin(
    *,
    x_api_key: str | None,
    authorization: str | None,
    settings: Settings,
) -> None:
    if verify_admin_api_key(
        api_key_header=x_api_key, authorization=authorization, settings=settings
    ):
        return
    raise HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Admin API key required.",
        headers={"WWW-Authenticate": "Bearer"},
    )


def _lines(raw: str | None) -> list[str]:
    if not raw:
        return []
    # Accept JSON array or newline-separated text
    text = raw.strip()
    if text.startswith("["):
        try:
            data = json.loads(text)
            if isinstance(data, list):
                return [str(x).strip() for x in data if str(x).strip()]
        except json.JSONDecodeError:
            pass
    return [ln.strip() for ln in text.splitlines() if ln.strip()]


@router.post(
    "/exercises",
    response_model=ExerciseDetailOut,
    status_code=status.HTTP_201_CREATED,
    summary="Admin: create library exercise (multipart)",
)
async def admin_create_exercise(
    request: Request,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    name: str = Form(..., min_length=1, max_length=160),
    focus: Annotated[str, Form()] = "full_body",
    default_sets: Annotated[int, Form()] = 3,
    default_reps: Annotated[int, Form()] = 12,
    duration_seconds: Annotated[int, Form()] = 30,
    equipment: Annotated[str, Form()] = "",
    instructions: Annotated[str, Form()] = "",
    focus_areas: Annotated[str, Form()] = "",
    common_mistakes: Annotated[str, Form()] = "",
    breathing_tips: Annotated[str, Form()] = "",
    thumbnail: Annotated[UploadFile | None, File()] = None,
    video: Annotated[UploadFile | None, File()] = None,
    muscle_diagram: Annotated[UploadFile | None, File()] = None,
) -> ExerciseDetailOut:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="admin"
    )
    _require_admin(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )

    uploaded_keys: list[str] = []
    thumb_url = video_url = diagram_url = None
    try:
        if thumbnail is not None and thumbnail.filename:
            up = await upload_file(
                thumbnail, kind="thumbnail", folder="exercises", settings=settings
            )
            uploaded_keys.append(up.key)
            thumb_url = up.url
        if video is not None and video.filename:
            up = await upload_file(
                video, kind="video", folder="exercises", settings=settings
            )
            uploaded_keys.append(up.key)
            video_url = up.url
        if muscle_diagram is not None and muscle_diagram.filename:
            up = await upload_file(
                muscle_diagram, kind="thumbnail", folder="exercises", settings=settings
            )
            uploaded_keys.append(up.key)
            diagram_url = up.url

        return create_exercise(
            db,
            name=name,
            focus=focus,
            default_sets=default_sets,
            default_reps=default_reps,
            duration_seconds=duration_seconds,
            equipment=_lines(equipment),
            instructions=_lines(instructions),
            focus_areas=_lines(focus_areas),
            common_mistakes=_lines(common_mistakes),
            breathing_tips=_lines(breathing_tips),
            thumbnail_url=thumb_url,
            video_url=video_url,
            muscle_diagram_url=diagram_url,
            is_builtin=False,
        )
    except ValueError as exc:
        await delete_keys_async(uploaded_keys, settings)
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except S3ConfigError as exc:
        await delete_keys_async(uploaded_keys, settings)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Media storage is not available.",
        ) from exc
    except S3UploadError as exc:
        await delete_keys_async(uploaded_keys, settings)
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)
        ) from exc
    except Exception:
        await delete_keys_async(uploaded_keys, settings)
        logger.exception("Admin create exercise failed")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not create exercise.",
        ) from None


@router.delete(
    "/exercises/{exercise_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Admin: delete library exercise",
)
def admin_delete_exercise(
    request: Request,
    exercise_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
) -> None:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="admin"
    )
    _require_admin(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    try:
        delete_exercise(db, exercise_id)
    except ExerciseNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found"
        ) from exc
