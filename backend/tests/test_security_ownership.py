"""Ownership: shared API_KEY alone must not bypass X-Client-Id checks."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient

from tests.conftest import TEST_API_KEY, owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_api_key_alone_cannot_read_other_client_weight(client: TestClient):
    """Shared API_KEY without matching X-Client-Id → 403 (no ownership bypass)."""
    cid = _cid()
    # Fixture already attaches X-API-Key; omit matching X-Client-Id
    res = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers={"X-API-Key": TEST_API_KEY},
    )
    assert res.status_code == 403, res.text
    assert "X-Client-Id" in res.json()["detail"] or "Not allowed" in res.json()["detail"]


def test_matching_x_client_id_allows_weight_progress(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    assert res.json()["has_records"] is False


def test_admin_api_key_bypasses_x_client_id(client: TestClient, monkeypatch):
    from app.config import get_settings

    admin_key = "test-admin-key-distinct-from-app"
    assert admin_key != TEST_API_KEY
    monkeypatch.setenv("ADMIN_API_KEY", admin_key)
    get_settings.cache_clear()
    try:
        cid = _cid()
        # Admin key, no matching X-Client-Id
        res = client.get(
            "/api/weight/progress",
            params={"client_id": cid},
            headers={"X-API-Key": admin_key},
        )
        assert res.status_code == 200, res.text
        assert res.json()["has_records"] is False
    finally:
        get_settings.cache_clear()
