"""AI Coach API tests (OpenAI mocked)."""

from __future__ import annotations

import uuid
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_home(client: TestClient):
    res = client.get("/api/ai-coach/home")
    assert res.status_code == 200, res.text
    data = res.json()
    assert "Coach" in data["greeting"]
    assert len(data["suggestions"]) >= 3
    assert data["suggestions"][0]["id"] == "full_body"


def test_chat_requires_openai_key(client: TestClient, monkeypatch):
    monkeypatch.setenv("OPENAI_API_KEY", "")
    from app.config import get_settings

    get_settings.cache_clear()
    cid = _cid()
    res = client.post(
        "/api/ai-coach/chat",
        json={"client_id": cid, "message": "Chest workout please"},
        headers=owner_headers(cid),
    )
    assert res.status_code == 503
    get_settings.cache_clear()


def test_chat_history_feedback_delete(client: TestClient, monkeypatch):
    monkeypatch.setenv("OPENAI_API_KEY", "sk-test-key-not-placeholder")
    from app.config import get_settings

    get_settings.cache_clear()
    cid = _cid()
    hdrs = owner_headers(cid)

    with patch(
        "app.services.ai_coach_service.chat_completion",
        new_callable=AsyncMock,
        return_value=(
            "Great goal! Start with 3 easy runs per week. "
            "Keep a conversational pace and increase distance gradually."
        ),
    ) as mock_chat:
        created = client.post(
            "/api/ai-coach/chat",
            json={
                "client_id": cid,
                "message": "I want to improve my running stamina.",
            },
            headers=hdrs,
        )
        assert created.status_code == 201, created.text
        body = created.json()
        conv_id = body["conversation_id"]
        asst_id = body["assistant_message"]["id"]
        assert body["assistant_message"]["refused"] is False
        assert mock_chat.await_count == 1
        # System prompt sent
        sys_msg = mock_chat.await_args.args[0][0]
        assert sys_msg["role"] == "system"
        assert "ONLY help with" in sys_msg["content"] or "STRICT SCOPE" in sys_msg["content"]

        # Continue conversation
        mock_chat.return_value = "Add one longer run on weekends."
        cont = client.post(
            "/api/ai-coach/chat",
            json={
                "client_id": cid,
                "conversation_id": conv_id,
                "message": "What about weekends?",
            },
            headers=hdrs,
        )
        assert cont.status_code == 201, cont.text

        # Off-topic refusal marker
        mock_chat.return_value = (
            "[OUT_OF_SCOPE] I'm Coach — I only help with fitness, workouts, and nutrition. "
            "Ask me about a training goal, exercise, or meal plan!"
        )
        refused = client.post(
            "/api/ai-coach/chat",
            json={
                "client_id": cid,
                "conversation_id": conv_id,
                "message": "Who won the election?",
            },
            headers=hdrs,
        )
        assert refused.status_code == 201
        assert refused.json()["assistant_message"]["refused"] is True
        assert "OUT_OF_SCOPE" not in refused.json()["assistant_message"]["content"]

        # Feedback
        fb = client.post(
            f"/api/ai-coach/messages/{asst_id}/feedback",
            json={"client_id": cid, "feedback": "up"},
            headers=hdrs,
        )
        assert fb.status_code == 200
        assert fb.json()["feedback"] == "up"

        # Regenerate
        mock_chat.return_value = "Revised: 2 easy runs + 1 tempo run."
        regen = client.post(
            f"/api/ai-coach/messages/{asst_id}/regenerate",
            json={"client_id": cid},
            headers=hdrs,
        )
        assert regen.status_code == 200, regen.text
        assert "Revised" in regen.json()["content"]

    listed = client.get(
        "/api/ai-coach/conversations",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert listed.status_code == 200
    assert listed.json()["total"] >= 1

    detail = client.get(
        f"/api/ai-coach/conversations/{conv_id}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert detail.status_code == 200
    assert "You:" in detail.json()["share_text"]
    assert "Coach:" in detail.json()["share_text"]
    assert len(detail.json()["messages"]) >= 4

    deleted = client.delete(
        f"/api/ai-coach/conversations/{conv_id}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert deleted.status_code == 204

    gone = client.get(
        f"/api/ai-coach/conversations/{conv_id}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert gone.status_code == 404

    get_settings.cache_clear()


def test_conversations_forbidden(client: TestClient):
    res = client.get(
        "/api/ai-coach/conversations",
        params={"client_id": _cid()},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403
