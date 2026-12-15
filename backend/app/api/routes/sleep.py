"""Sleep tracker API — private per client, auth + rate limits + caps."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, Response, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.sleep import (
    SleepLogCreateRequest,
    SleepLogListResponse,
    SleepLogOut,
    SleepOverviewResponse,
    SleepSessionOut,
    SleepSessionRateRequest,
    SleepSessionStartRequest,
    SleepSessionWakeRequest,
    SleepSettingsOut,
    SleepSettingsUpdateRequest,
    SleepSoundOut,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.sleep_service import (
    SleepConflictError,
    SleepNotFoundError,
    SleepQuotaExceededError,
    create_or_update_log,
    delete_log,
    get_active_session,
    get_or_default_settings,
    get_overview,
    list_logs,
    list_sounds,
    rate_session,
    session_to_out,
    start_session,
    upsert_settings,
    wake_session,
)

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/sleep", tags=["sleep"])


def _rate(
    request: Request, settings: Settings, *, client_id: UUID | str | None = None
) -> None:
    enforce_rate_limit(
        request,
        settings,
        limit_spec=settings.sleep_rate_limit,
        scope="sleep",
        client_id=str(client_id) if client_id else None,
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
        resource="sleep data",
    )


@router.get(
    "/overview",
    response_model=SleepOverviewResponse,
    summary="Sleep tracker home (analytics, timer settings, recent logs)",
)
def sleep_overview(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepOverviewResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_overview(db, client_id=client_id, settings=settings)


@router.get(
    "/sounds",
    response_model=list[SleepSoundOut],
    summary="Alarm sound catalog for Set Alarm UI",
)
def sleep_sounds(
    request: Request,
    settings: Settings = Depends(get_settings),
) -> list[SleepSoundOut]:
    _rate(request, settings)
    return list_sounds()


@router.get(
    "/settings",
    response_model=SleepSettingsOut,
    summary="Get bed/alarm timer settings",
)
def get_sleep_settings(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSettingsOut:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return get_or_default_settings(db, client_id, settings=settings)


@router.put(
    "/settings",
    response_model=SleepSettingsOut,
    summary="Save bed/alarm timer (device still fires locally)",
)
def put_sleep_settings(
    request: Request,
    payload: SleepSettingsUpdateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSettingsOut:
    _rate(request, settings, client_id=payload.client_id)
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
        return upsert_settings(db, payload, settings=settings)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save sleep settings")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save sleep settings. Please try again.",
        ) from None


@router.get(
    "/logs",
    response_model=SleepLogListResponse,
    summary="List sleep logs (paginated, newest first)",
)
def get_sleep_logs(
    request: Request,
    client_id: UUID = Query(...),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepLogListResponse:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return list_logs(
        db, client_id=client_id, limit=limit, offset=offset, settings=settings
    )


@router.post(
    "/logs",
    response_model=SleepLogOut,
    status_code=status.HTTP_201_CREATED,
    summary="Enter sleep manually (upserts same sleep_date)",
)
def post_sleep_log(
    request: Request,
    payload: SleepLogCreateRequest,
    response: Response,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[str | None, Header(alias="Idempotency-Key")] = None,
) -> SleepLogOut:
    _rate(request, settings, client_id=payload.client_id)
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
    if idempotency_key:
        cached = get_cached_response(
            db,
            scope="sleep_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=SleepLogOut,
        )
        if cached is not None:
            out = cached  # type: ignore[assignment]
            response.status_code = (
                status.HTTP_201_CREATED
                if getattr(out, "created", True)
                else status.HTTP_200_OK
            )
            return out  # type: ignore[return-value]
    try:
        result = create_or_update_log(db, payload, settings=settings)
    except SleepQuotaExceededError as exc:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to save sleep log")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save sleep log. Please try again.",
        ) from None
    if idempotency_key:
        store_cached_response(
            db,
            scope="sleep_log_create",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            response=result,
            ttl_hours=settings.sleep_idempotency_ttl_hours,
            status_code=201 if result.created else 200,
        )
    response.status_code = (
        status.HTTP_201_CREATED if result.created else status.HTTP_200_OK
    )
    return result


@router.delete(
    "/logs/{log_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete one sleep log owned by client",
)
def delete_sleep_log(
    request: Request,
    log_id: int,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> None:
    _rate(request, settings, client_id=client_id)
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        delete_log(db, client_id=client_id, log_id=log_id)
    except SleepNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail=f"{exc.resource} not found"
        ) from exc


@router.get(
    "/sessions/active",
    response_model=SleepSessionOut | None,
    summary="Resume active Track Sleep session if any",
)
def get_active_sleep_session(
    request: Request,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSessionOut | None:
    _rate(request, settings)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    row = get_active_session(db, client_id)
    return session_to_out(row) if row else None


@router.post(
    "/sessions/start",
    response_model=SleepSessionOut,
    status_code=status.HTTP_201_CREATED,
    summary="Start Track Sleep (returns existing active session if any)",
)
def post_start_session(
    request: Request,
    payload: SleepSessionStartRequest,
    response: Response,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSessionOut:
    _rate(request, settings, client_id=payload.client_id)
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
        existing = get_active_session(db, payload.client_id)
        result = start_session(db, payload, settings=settings)
        if existing is not None:
            response.status_code = status.HTTP_200_OK
        return result
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to start sleep session")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not start sleep session. Please try again.",
        ) from None


@router.post(
    "/sessions/{session_id}/wake",
    response_model=SleepSessionOut,
    summary="Wake Up — end tracking and create sleep log",
)
def post_wake_session(
    request: Request,
    session_id: int,
    payload: SleepSessionWakeRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSessionOut:
    _rate(request, settings, client_id=payload.client_id)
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
        return wake_session(db, session_id, payload, settings=settings)
    except SleepNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail=f"{exc.resource} not found"
        ) from exc
    except SleepConflictError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to wake sleep session")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not complete sleep session. Please try again.",
        ) from None


@router.post(
    "/sessions/{session_id}/rate",
    response_model=SleepSessionOut,
    summary="How was your sleep? (Great / Good / Okay / Not Good / Bad)",
)
def post_rate_session(
    request: Request,
    session_id: int,
    payload: SleepSessionRateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> SleepSessionOut:
    _rate(request, settings, client_id=payload.client_id)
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
        return rate_session(db, session_id, payload)
    except SleepNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail=f"{exc.resource} not found"
        ) from exc
    except SleepConflictError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("Failed to rate sleep session")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not save sleep rating. Please try again.",
        ) from None
