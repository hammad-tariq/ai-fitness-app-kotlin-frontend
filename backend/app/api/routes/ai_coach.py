"""AI Coach API — OpenAI fitness-only chat + Recent Chat history."""

from __future__ import annotations

import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.ai_coach import (
    CoachChatRequest,
    CoachChatResponse,
    CoachConversationDetailOut,
    CoachConversationListResponse,
    CoachFeedbackRequest,
    CoachHomeResponse,
    CoachMessageOut,
    CoachRegenerateRequest,
)
from app.security.api_key import require_write_auth
from app.security.ownership import assert_client_owner
from app.security.rate_limit import enforce_rate_limit
from app.services.ai_coach_service import (
    CoachConflictError,
    ConversationNotFoundError,
    ConversationQuotaError,
    MessageNotFoundError,
    MessageQuotaError,
    delete_conversation,
    get_conversation,
    get_home,
    list_conversations,
    regenerate_message,
    send_message,
    set_feedback,
)
from app.services.idempotency import get_cached_response, store_cached_response
from app.services.openai_client import OpenAIConfigError, OpenAIRequestError

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/ai-coach", tags=["ai-coach"])


def _rate(
    request: Request,
    settings: Settings,
    *,
    client_id: UUID | str | None = None,
    chat: bool = False,
) -> None:
    spec = (
        settings.ai_coach_chat_rate_limit
        if chat
        else settings.ai_coach_rate_limit
    )
    scope = "ai_coach_chat" if chat else "ai_coach"
    enforce_rate_limit(
        request,
        settings,
        limit_spec=spec,
        scope=scope,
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
        resource="AI Coach data",
    )


@router.get(
    "/home",
    response_model=CoachHomeResponse,
    summary="AI Coach landing — greeting + workout plan suggestions",
)
def ai_coach_home(
    request: Request,
    settings: Settings = Depends(get_settings),
) -> CoachHomeResponse:
    _rate(request, settings)
    return get_home()


@router.post(
    "/chat",
    response_model=CoachChatResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Send a message (new or existing conversation)",
)
async def ai_coach_chat(
    request: Request,
    payload: CoachChatRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
    idempotency_key: Annotated[
        str | None, Header(alias="Idempotency-Key")
    ] = None,
    x_timezone: Annotated[str | None, Header(alias="X-Timezone")] = None,
) -> CoachChatResponse:
    _rate(request, settings, client_id=payload.client_id, chat=True)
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
            scope="ai_coach_chat",
            idem_key=idempotency_key.strip()[:128],
            client_id=payload.client_id,
            model=CoachChatResponse,
        )
        if cached is not None:
            return cached  # type: ignore[return-value]
    try:
        result = await send_message(
            db, payload, settings=settings, tz_name=x_timezone
        )
        if idempotency_key:
            store_cached_response(
                db,
                scope="ai_coach_chat",
                idem_key=idempotency_key.strip()[:128],
                client_id=payload.client_id,
                response=result,
                ttl_hours=settings.ai_coach_idempotency_ttl_hours,
            )
        return result
    except ConversationNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Conversation not found"
        ) from exc
    except ConversationQuotaError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except MessageQuotaError as exc:
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail=str(exc)
        ) from exc
    except OpenAIConfigError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)
        ) from exc
    except OpenAIRequestError as exc:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("AI Coach chat failed")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not get a reply from Coach. Please try again.",
        ) from None


@router.post(
    "/messages/{message_id}/regenerate",
    response_model=CoachMessageOut,
    summary="Regenerate an assistant reply",
)
async def ai_coach_regenerate(
    request: Request,
    message_id: int,
    payload: CoachRegenerateRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> CoachMessageOut:
    _rate(request, settings, client_id=payload.client_id, chat=True)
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
        return await regenerate_message(
            db, message_id, client_id=payload.client_id, settings=settings
        )
    except MessageNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Message not found"
        ) from exc
    except CoachConflictError as exc:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT, detail=str(exc)
        ) from exc
    except OpenAIConfigError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(exc)
        ) from exc
    except OpenAIRequestError as exc:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY, detail=str(exc)
        ) from exc
    except Exception:
        logger.exception("AI Coach regenerate failed")
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail="Could not regenerate reply. Please try again.",
        ) from None


@router.post(
    "/messages/{message_id}/feedback",
    response_model=CoachMessageOut,
    summary="Thumbs up / thumbs down on an assistant message",
)
def ai_coach_feedback(
    request: Request,
    message_id: int,
    payload: CoachFeedbackRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> CoachMessageOut:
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
        return set_feedback(
            db, message_id, client_id=payload.client_id, feedback=payload.feedback
        )
    except MessageNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Message not found"
        ) from exc


@router.get(
    "/conversations",
    response_model=CoachConversationListResponse,
    summary="Recent Chat list",
)
def ai_coach_list(
    request: Request,
    client_id: UUID = Query(...),
    limit: int | None = Query(default=None, ge=1),
    offset: int = Query(default=0, ge=0),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> CoachConversationListResponse:
    _rate(request, settings, client_id=client_id)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    return list_conversations(
        db, client_id=client_id, limit=limit, offset=offset, settings=settings
    )


@router.get(
    "/conversations/{conversation_id}",
    response_model=CoachConversationDetailOut,
    summary="Preview conversation (includes share_text)",
)
def ai_coach_detail(
    request: Request,
    conversation_id: int,
    client_id: UUID = Query(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> CoachConversationDetailOut:
    _rate(request, settings, client_id=client_id)
    _access(
        owner_client_id=client_id,
        x_client_id=x_client_id,
        x_api_key=x_api_key,
        authorization=authorization,
        settings=settings,
    )
    try:
        return get_conversation(db, conversation_id, client_id=client_id)
    except ConversationNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Conversation not found"
        ) from exc


@router.delete(
    "/conversations/{conversation_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete a Recent Chat conversation",
)
def ai_coach_delete(
    request: Request,
    conversation_id: int,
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
        delete_conversation(db, conversation_id, client_id=client_id)
    except ConversationNotFoundError as exc:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND, detail="Conversation not found"
        ) from exc
