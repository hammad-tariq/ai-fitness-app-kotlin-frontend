"""AI Coach chat schemas (Figma AI Coach home / chat / Recent Chat)."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from uuid import UUID

from pydantic import BaseModel, Field, field_validator

from app.config import get_settings


class CoachFeedback(str, Enum):
    UP = "up"
    DOWN = "down"


class CoachSuggestionOut(BaseModel):
    id: str
    label: str
    prompt: str


class CoachHomeResponse(BaseModel):
    greeting: str
    suggestions_title: str
    suggestions: list[CoachSuggestionOut]
    input_placeholder: str = "Generate workout plan..."


class CoachMessageOut(BaseModel):
    id: int
    role: str
    content: str
    feedback: str | None = None
    refused: bool = False
    created_at: datetime


class CoachConversationSummaryOut(BaseModel):
    id: int
    title: str
    preview: str | None = None
    updated_at: datetime
    created_at: datetime


class CoachConversationListResponse(BaseModel):
    total: int
    items: list[CoachConversationSummaryOut]


class CoachConversationDetailOut(BaseModel):
    id: int
    title: str
    preview: str | None = None
    share_text: str
    messages: list[CoachMessageOut]
    created_at: datetime
    updated_at: datetime


class CoachChatRequest(BaseModel):
    client_id: UUID
    message: str = Field(..., min_length=1)
    conversation_id: int | None = Field(default=None, gt=0)
    suggestion_id: str | None = Field(default=None, max_length=64)

    @field_validator("message")
    @classmethod
    def _msg(cls, value: str) -> str:
        text = " ".join(value.strip().split())
        if not text:
            raise ValueError("message cannot be empty")
        settings = get_settings()
        if len(text) > settings.ai_coach_max_message_length:
            raise ValueError(
                f"message must be at most {settings.ai_coach_max_message_length} characters"
            )
        return text


class CoachChatResponse(BaseModel):
    conversation_id: int
    user_message: CoachMessageOut
    assistant_message: CoachMessageOut


class CoachFeedbackRequest(BaseModel):
    client_id: UUID
    feedback: CoachFeedback


class CoachRegenerateRequest(BaseModel):
    client_id: UUID
