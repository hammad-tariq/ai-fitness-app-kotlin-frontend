"""Top-card workout API — auth, streaming S3, ownership, idempotency, slim list."""

from __future__ import annotations

import asyncio
import json
import logging
import re
from typing import Annotated
from uuid import UUID

from fastapi import (
    APIRouter,
    Depends,
    File,
    Header,
    HTTPException,
    Query,
    Request,
    UploadFile,
    status,
)
from sqlalchemy.orm import Session
from starlette.datastructures import UploadFile as StarletteUploadFile

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.workout import (
    MediaItemOut,
    MediaUploadResponse,
    WorkoutCreateRequest,
    WorkoutListResponse,
    WorkoutResponse,
    WorkoutUpdateRequest,
)
from app.schemas.workout_catalog import (
    CustomWorkoutCreateRequest,
    WorkoutCardOut,
    WorkoutHomeResponse,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner, assert_workout_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.s3_storage import (
    S3ConfigError,
    S3UploadError,
    delete_keys_async,
    upload_file,
)
from app.services.workout_catalog_service import (
    CustomWorkoutQuotaError,
    ExerciseNotFoundError,
    create_custom_workout,
    filter_catalog_workouts,
    get_home,
    list_my_custom_workouts,
)
from app.services.workout_service import (
    WorkoutNotFoundError,
    create_workout,
    delete_workout,
    get_idempotent_response,
    get_workout,
    get_workout_row,
    list_workouts,
    store_idempotent_response,
    update_workout,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/workouts", tags=["workouts"])

_EX_THUMB_RE = re.compile(r"^exercise_(\d+)_thumbnail$", re.IGNORECASE)
_EX_VIDEO_RE = re.compile(r"^exercise_(\d+)_video$", re.IGNORECASE)


def _parse_create_payload(raw: str) -> WorkoutCreateRequest:
    try:
        data = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="payload must be valid JSON",
        ) from exc
    try:
        return WorkoutCreateRequest.model_validate(data)
    except Exception as exc:  # noqa: BLE001
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail=str(exc),
        ) from exc


def _parse_update_payload(raw: str | None) -> WorkoutUpdateRequest | None:
    if raw is None or not str(raw).strip():
        return None
    try:
        data = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="payload must be valid JSON",
        ) from exc
    if data == {}:
        return WorkoutUpdateRequest()
    try:
        return WorkoutUpdateRequest.model_validate(data)
    except Exception as exc:  # noqa: BLE001
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail=str(exc),
        ) from exc


def _as_upload(value: object) -> UploadFile | None:
    if isinstance(value, (UploadFile, StarletteUploadFile)):
        if getattr(value, "filename", None):
            return value  # type: ignore[return-value]
    return None


async def _upload_optional(
    file: UploadFile | None,
    *,
    kind: str,
    folder: str,
    settings: Settings,
    sem: asyncio.Semaphore,
) -> str | None:
    if file is None:
        return None
    async with sem:
        try:
            uploaded = await upload_file(
                file, kind=kind, folder=folder, settings=settings
            )
            return uploaded.url
        except S3ConfigError as exc:
            logger.error("S3 not available: %s", exc)
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="Media storage is not available.",
            ) from exc
        except S3UploadError as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)
            ) from exc


async def _media_from_form(
    form,
    *,
    settings: Settings,
) -> tuple[str | None, str | None, dict[int, str], dict[int, str], list[str]]:
    """Upload workout + per-exercise media concurrently; return URLs + all new keys' URLs."""
    sem = asyncio.Semaphore(max(1, settings.s3_upload_concurrency))
    tasks: list[asyncio.Task] = []
    labels: list[tuple[str, int | None]] = []

    def _schedule(upload: UploadFile | None, kind: str, folder: str, label: str, idx: int | None):
        if upload is None:
            return
        labels.append((label, idx))
        tasks.append(
            asyncio.create_task(
                _upload_optional(
                    upload, kind=kind, folder=folder, settings=settings, sem=sem
                )
            )
        )

    _schedule(_as_upload(form.get("thumbnail")), "thumbnail", "cards", "thumb", None)
    _schedule(_as_upload(form.get("video")), "video", "cards", "video", None)

    for key in form.keys():
        upload = _as_upload(form.get(key))
        if upload is None:
            continue
        m_thumb = _EX_THUMB_RE.match(key)
        m_video = _EX_VIDEO_RE.match(key)
        if m_thumb:
            idx = int(m_thumb.group(1))
            _schedule(upload, "thumbnail", f"exercises/{idx}", "ex_thumb", idx)
        elif m_video:
            idx = int(m_video.group(1))
            _schedule(upload, "video", f"exercises/{idx}", "ex_video", idx)

    results = await asyncio.gather(*tasks, return_exceptions=True) if tasks else []

    thumb: str | None = None
    video: str | None = None
    thumbs: dict[int, str] = {}
    videos: dict[int, str] = {}
    uploaded_urls: list[str] = []
    first_error: BaseException | None = None

    for (label, idx), result in zip(labels, results):
        if isinstance(result, BaseException):
            first_error = first_error or result
            continue
        if not result:
            continue
        uploaded_urls.append(result)
        if label == "thumb":
            thumb = result
        elif label == "video":
            video = result
        elif label == "ex_thumb" and idx is not None:
            thumbs[idx] = result
        elif label == "ex_video" and idx is not None:
            videos[idx] = result

    if first_error is not None:
        # Compensating cleanup for partial uploads
        from app.services.s3_storage import key_from_public_url

        keys = [key_from_public_url(u, settings) for u in uploaded_urls]
        await delete_keys_async([k for k in keys if k], settings)
        if isinstance(first_error, HTTPException):
            raise first_error
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=str(first_error),
        ) from first_error

    return thumb, video, thumbs, videos, uploaded_urls


@router.post(
    "/media",
    response_model=MediaUploadResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Upload thumbnail and/or video files to S3",
    description=(
        "multipart/form-data. File fields: `thumbnail` and/or `video`. "
        "Requires X-API-Key when REQUIRE_WRITE_AUTH=true and the X-Client-Id header. "
        "Returns public S3 URLs (object keys are not exposed)."
    ),
)
async def upload_media(
    request: Request,
    thumbnail: Annotated[
        UploadFile | None,
        File(description="Thumbnail image file (JPG/PNG/WEBP)", media_type="image/*"),
    ] = None,
    video: Annotated[
        UploadFile | None,
        File(description="Video file (MP4/MOV/WEBM/M4V)", media_type="video/*"),
    ] = None,
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    settings: Settings = Depends(get_settings),
) -> MediaUploadResponse:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.workout_rate_limit,
        scope="workout",
        client_id=str(x_client_id) if x_client_id else None,
    )
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    if x_client_id is None:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="X-Client-Id header is required for media uploads.",
        )
    # The header IS the owner identity for uploads (no pre-existing row to compare).
    assert_client_owner(
        str(x_client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="media upload",
    )

    has_thumb = thumbnail is not None and bool(getattr(thumbnail, "filename", None))
    has_video = video is not None and bool(getattr(video, "filename", None))

    if not has_thumb and not has_video:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="Provide at least one file: thumbnail and/or video.",
        )

    result = MediaUploadResponse()
    uploaded_keys: list[str] = []
    try:
        sem = asyncio.Semaphore(max(1, settings.s3_upload_concurrency))

        async def _one(file: UploadFile, kind: str, folder: str):
            async with sem:
                return await upload_file(
                    file, kind=kind, folder=folder, settings=settings
                )

        jobs = []
        kinds: list[str] = []
        if has_thumb and thumbnail is not None:
            kinds.append("thumbnail")
            jobs.append(_one(thumbnail, "thumbnail", "thumbnail"))
        if has_video and video is not None:
            kinds.append("video")
            jobs.append(_one(video, "video", "video"))

        outcomes = await asyncio.gather(*jobs, return_exceptions=True)
        for kind, outcome in zip(kinds, outcomes):
            if isinstance(outcome, BaseException):
                raise outcome
            uploaded_keys.append(outcome.key)
            item = MediaItemOut(
                url=outcome.url,
                content_type=outcome.content_type,
                size_bytes=outcome.size_bytes,
            )
            if kind == "thumbnail":
                result.thumbnail = item
            else:
                result.video = item
    except S3ConfigError as exc:
        logger.error("S3 not available: %s", exc)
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
        raise
    return result


@router.post(
    "",
    response_model=WorkoutResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Create top-card workout (multipart: payload + media files)",
)
async def create_top_card_workout(
    request: Request,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[
        str | None, Header(alias="Idempotency-Key")
    ] = None,
) -> WorkoutResponse:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )

    form = await request.form()
    payload_raw = form.get("payload")
    if not isinstance(payload_raw, str) or not payload_raw.strip():
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="Missing form field 'payload' (JSON string).",
        )
    body = _parse_create_payload(payload_raw)
    assert_client_owner(
        str(body.client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="workout",
    )

    if idempotency_key:
        cached = get_idempotent_response(
            db,
            scope="workout_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=body.client_id,
        )
        if cached is not None:
            return cached

    uploaded_urls: list[str] = []
    try:
        thumb_url, video_url, ex_thumbs, ex_videos, uploaded_urls = await _media_from_form(
            form, settings=settings
        )
        # compensating S3 delete on failure is blocking boto3 -> worker thread
        response = await asyncio.to_thread(
            create_workout,
            db,
            body,
            thumbnail_url=thumb_url,
            video_url=video_url,
            exercise_thumbnail_urls=ex_thumbs,
            exercise_video_urls=ex_videos,
            settings=settings,
        )
        if idempotency_key:
            store_idempotent_response(
                db,
                scope="workout_create",
                idem_key=idempotency_key.strip()[:128],
                client_id=body.client_id,
                response=response,
                settings=settings,
            )
        return response
    except HTTPException:
        raise
    except ValueError as exc:
        from app.services.s3_storage import key_from_public_url

        await delete_keys_async(
            [k for k in (key_from_public_url(u, settings) for u in uploaded_urls) if k],
            settings,
        )
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        from app.services.s3_storage import key_from_public_url

        await delete_keys_async(
            [k for k in (key_from_public_url(u, settings) for u in uploaded_urls) if k],
            settings,
        )
        logger.exception("Failed to create workout")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not create workout. Please try again.",
        ) from None


@router.put(
    "/{workout_id}",
    response_model=WorkoutResponse,
    summary="Update top-card workout (multipart: payload + optional media)",
)
async def update_top_card_workout(
    request: Request,
    workout_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutResponse:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )

    try:
        existing = get_workout_row(db, workout_id)
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc

    assert_workout_owner(
        existing,
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
    )

    form = await request.form()
    payload_raw = form.get("payload")
    body = _parse_update_payload(
        payload_raw if isinstance(payload_raw, str) else None
    )

    uploaded_urls: list[str] = []
    try:
        thumb_url, video_url, ex_thumbs, ex_videos, uploaded_urls = await _media_from_form(
            form, settings=settings
        )
        # update_workout does blocking boto3 deletes for replaced media → thread
        return await asyncio.to_thread(
            update_workout,
            db,
            workout_id,
            body,
            thumbnail_url=thumb_url,
            video_url=video_url,
            exercise_thumbnail_urls=ex_thumbs or None,
            exercise_video_urls=ex_videos or None,
            settings=settings,
        )
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc
    except HTTPException:
        raise
    except ValueError as exc:
        from app.services.s3_storage import key_from_public_url

        await delete_keys_async(
            [k for k in (key_from_public_url(u, settings) for u in uploaded_urls) if k],
            settings,
        )
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        from app.services.s3_storage import key_from_public_url

        await delete_keys_async(
            [k for k in (key_from_public_url(u, settings) for u in uploaded_urls) if k],
            settings,
        )
        logger.exception("Failed to update workout %s", workout_id)
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not update workout. Please try again.",
        ) from None


@router.delete(
    "/{workout_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete a top-card workout and its S3 media",
)
async def delete_top_card_workout(
    request: Request,
    workout_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> None:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    try:
        existing = get_workout_row(db, workout_id)
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc

    assert_workout_owner(
        existing,
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        # delete_workout does blocking boto3 deletes → keep off the event loop
        await asyncio.to_thread(delete_workout, db, workout_id, settings=settings)
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc


@router.get(
    "/home",
    response_model=WorkoutHomeResponse,
    summary="Workout home — focus chips, pick for you, warmups",
)
def workout_home(
    request: Request,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> WorkoutHomeResponse:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    return get_home(db)


@router.get(
    "/discover",
    response_model=list[WorkoutCardOut],
    summary="Browse catalog workouts (category / focus / search)",
)
def discover_workouts(
    request: Request,
    category: str | None = Query(default=None, max_length=64),
    focus: str | None = Query(default=None, max_length=32),
    q: str | None = Query(default=None, max_length=120),
    warmups_only: bool = Query(default=False),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> list[WorkoutCardOut]:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    return filter_catalog_workouts(
        db,
        category=category,
        focus=focus,
        q=q,
        warmups_only=warmups_only,
        limit=limit,
        offset=offset,
        settings=settings,
    )


@router.post(
    "/custom",
    response_model=WorkoutResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Create Your Own — build a custom workout from exercise library ids",
)
def create_custom(
    request: Request,
    payload: CustomWorkoutCreateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutResponse:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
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
        resource="custom workouts",
    )
    try:
        return create_custom_workout(db, payload, settings=settings)
    except ExerciseNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="One or more exercises were not found",
        ) from exc
    except CustomWorkoutQuotaError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to create custom workout")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not create custom workout. Please try again.",
        ) from None


@router.get(
    "/custom/mine",
    response_model=list[WorkoutCardOut],
    summary="List your custom workouts",
)
def list_my_custom(
    request: Request,
    client_id: UUID = Query(...),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> list[WorkoutCardOut]:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    assert_client_owner(
        str(client_id),
        client_id=x_client_id,
        api_key_header=x_api_key,
        authorization=authorization,
        settings=settings,
        resource="custom workouts",
    )
    return list_my_custom_workouts(
        db, client_id=client_id, limit=limit, offset=offset, settings=settings
    )


@router.get(
    "",
    response_model=WorkoutListResponse,
    summary="List top-card workouts (slim cards; use GET /{id} for full detail)",
)
def list_top_card_workouts(
    request: Request,
    client_id: UUID | None = Query(default=None),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutListResponse:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.workout_rate_limit,
        scope="workout",
        client_id=str(client_id) if client_id else None,
    )
    if client_id is not None:
        assert_client_owner(
            str(client_id),
            client_id=x_client_id,
            api_key_header=x_api_key,
            authorization=authorization,
            settings=settings,
            resource="workouts",
        )
    return list_workouts(
        db, client_id=client_id, limit=limit, offset=offset, settings=settings
    )


@router.get(
    "/{workout_id}",
    response_model=WorkoutResponse,
    summary="Get one top-card workout (full detail + S3 media URLs)",
)
def get_top_card_workout(
    request: Request,
    workout_id: int,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> WorkoutResponse:
    enforce_rate_limit(
        request, settings, limit_spec=settings.workout_rate_limit, scope="workout"
    )
    try:
        row = get_workout_row(db, workout_id)
        # Owned / custom workouts are private; catalog (no client_id) stays public
        if row.client_id:
            assert_client_owner(
                row.client_id,
                client_id=x_client_id,
                api_key_header=x_api_key,
                authorization=authorization,
                settings=settings,
                resource="workout",
            )
        return get_workout(db, workout_id)
    except WorkoutNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Workout {exc.workout_id} not found.",
        ) from exc
