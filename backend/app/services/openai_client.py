"""Thin OpenAI Chat Completions client (key + model from Settings)."""

from __future__ import annotations

import logging
from typing import Any

import httpx

from app.config import Settings, get_settings

logger = logging.getLogger(__name__)


class OpenAIConfigError(Exception):
    pass


class OpenAIRequestError(Exception):
    pass


_client: httpx.AsyncClient | None = None


def _get_client(settings: Settings) -> httpx.AsyncClient:
    """Module-level lazy AsyncClient (connection reuse; per-request timeout below)."""
    global _client  # noqa: PLW0603
    if _client is None or _client.is_closed:
        _client = httpx.AsyncClient(
            timeout=settings.openai_timeout_seconds,
            limits=httpx.Limits(max_connections=50, max_keepalive_connections=20),
        )
    return _client


async def close_client() -> None:
    """Close the shared client (call on app shutdown)."""
    global _client  # noqa: PLW0603
    if _client is not None and not _client.is_closed:
        await _client.aclose()
    _client = None


def _require_key(settings: Settings) -> str:
    key = (settings.openai_api_key or "").strip()
    if not key or settings.is_placeholder_secret(key):
        raise OpenAIConfigError(
            "OPENAI_API_KEY is not configured. Set it in .env to use AI Coach."
        )
    return key


async def chat_completion(
    messages: list[dict[str, str]],
    *,
    settings: Settings | None = None,
) -> str:
    """Call OpenAI chat completions; return assistant text content."""
    settings = settings or get_settings()
    api_key = _require_key(settings)
    model = (settings.openai_model or "").strip()
    if not model:
        raise OpenAIConfigError("OPENAI_MODEL is empty. Set it in .env.")

    url = settings.openai_base_url.rstrip("/") + "/chat/completions"
    payload: dict[str, Any] = {
        "model": model,
        "messages": messages,
        "temperature": settings.openai_temperature,
        "max_tokens": settings.openai_max_tokens,
    }
    headers = {
        "Authorization": f"Bearer {api_key}",
        "Content-Type": "application/json",
    }

    try:
        client = _get_client(settings)
        response = await client.post(
            url,
            json=payload,
            headers=headers,
            timeout=settings.openai_timeout_seconds,
        )
    except httpx.TimeoutException as exc:
        raise OpenAIRequestError("OpenAI request timed out") from exc
    except httpx.HTTPError as exc:
        logger.exception("OpenAI transport error")
        raise OpenAIRequestError("Could not reach OpenAI") from exc

    if response.status_code == 401:
        raise OpenAIConfigError("OpenAI rejected the API key (401)")
    if response.status_code == 429:
        raise OpenAIRequestError("OpenAI rate limit exceeded. Try again shortly.")
    if response.status_code >= 400:
        detail = response.text[:300]
        logger.error("OpenAI error %s: %s", response.status_code, detail)
        raise OpenAIRequestError("OpenAI request failed")

    data = response.json()
    try:
        content = data["choices"][0]["message"]["content"]
    except (KeyError, IndexError, TypeError) as exc:
        raise OpenAIRequestError("Unexpected OpenAI response shape") from exc
    text = (content or "").strip()
    if not text:
        raise OpenAIRequestError("OpenAI returned an empty reply")
    return text
