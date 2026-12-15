"""Weight progress API tests (auth, daily upsert, privacy, bulk delete)."""

from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def _log(client: TestClient, cid: str, weight: float, **extra):
    body = {"client_id": cid, "weight": weight, "unit": "kg"}
    body.update(extra)
    return client.post("/api/weight/logs", json=body, headers=owner_headers(cid))


def test_progress_empty(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["has_records"] is False
    assert data["chart"] == []
    assert data["recent_logs"] == []
    assert data["current_weight_kg"] is None
    assert data["target_weight_kg"] is None


def test_progress_forbidden_without_matching_owner(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_create_log_requires_auth(client: TestClient):
    res = client.post(
        "/api/weight/logs",
        json={"client_id": _cid(), "weight": 75, "unit": "kg"},
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401


def test_create_and_progress(client: TestClient):
    cid = _cid()
    created = _log(client, cid, 75.0)
    assert created.status_code == 201, created.text
    body = created.json()
    assert body["weight_kg"] == 75.0
    assert body["created"] is True
    assert body["log_date"]

    target = client.put(
        "/api/weight/target",
        json={"client_id": cid, "target_weight": 65, "unit": "kg"},
        headers=owner_headers(cid),
    )
    assert target.status_code == 200, target.text
    assert target.json()["target_weight_kg"] == 65.0

    progress = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert progress.status_code == 200
    data = progress.json()
    assert data["has_records"] is True
    assert data["current_weight_kg"] == 75.0
    assert data["target_weight_kg"] == 65.0
    assert len(data["chart"]) == 1
    assert len(data["recent_logs"]) == 1


def test_same_day_upsert(client: TestClient):
    cid = _cid()
    first = _log(client, cid, 80.0)
    assert first.status_code == 201
    second = _log(client, cid, 79.2)
    assert second.status_code == 200, second.text
    assert second.json()["id"] == first.json()["id"]
    assert second.json()["weight_kg"] == 79.2
    assert second.json()["created"] is False

    listed = client.get(
        "/api/weight/logs",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert listed.status_code == 200
    assert listed.json()["total"] == 1


def test_idempotency_key(client: TestClient):
    cid = _cid()
    headers = {**owner_headers(cid), "Idempotency-Key": "weight-key-1"}
    first = client.post(
        "/api/weight/logs",
        json={"client_id": cid, "weight": 70, "unit": "kg"},
        headers=headers,
    )
    second = client.post(
        "/api/weight/logs",
        json={"client_id": cid, "weight": 70, "unit": "kg"},
        headers=headers,
    )
    assert first.status_code == 201
    assert second.status_code == 201
    assert first.json()["id"] == second.json()["id"]


def test_list_isolation(client: TestClient):
    a, b = _cid(), _cid()
    _log(client, a, 70)
    _log(client, b, 90)
    res = client.get(
        "/api/weight/logs",
        params={"client_id": a},
        headers=owner_headers(a),
    )
    assert res.status_code == 200
    data = res.json()
    assert data["total"] == 1
    assert data["items"][0]["weight_kg"] == 70


def test_bulk_delete_only_own_ids(client: TestClient):
    a, b = _cid(), _cid()
    log_a = _log(client, a, 70).json()
    log_b = _log(client, b, 90).json()
    res = client.request(
        "DELETE",
        "/api/weight/logs",
        json={"client_id": a, "ids": [log_a["id"], log_b["id"]]},
        headers=owner_headers(a),
    )
    assert res.status_code == 200, res.text
    assert res.json()["deleted"] == 1
    assert (
        client.get(
            "/api/weight/logs",
            params={"client_id": a},
            headers=owner_headers(a),
        ).json()["total"]
        == 0
    )
    assert (
        client.get(
            "/api/weight/logs",
            params={"client_id": b},
            headers=owner_headers(b),
        ).json()["total"]
        == 1
    )


def test_reject_out_of_range_weight(client: TestClient):
    res = _log(client, _cid(), 10)
    assert res.status_code == 422


def test_reject_future_logged_at(client: TestClient):
    future = (datetime.now(timezone.utc) + timedelta(days=2)).isoformat()
    res = _log(client, _cid(), 70, logged_at=future)
    assert res.status_code == 422


def test_chart_downsample(client: TestClient, monkeypatch):
    from app.config import get_settings

    settings = get_settings()
    monkeypatch.setattr(settings, "weight_chart_max_points", 5)
    cid = _cid()
    start = datetime.now(timezone.utc) - timedelta(days=12)
    for i in range(12):
        day = start + timedelta(days=i)
        res = _log(
            client,
            cid,
            80 - i * 0.2,
            logged_at=day.isoformat(),
        )
        assert res.status_code in (200, 201), res.text
    progress = client.get(
        "/api/weight/progress",
        params={"client_id": cid},
        headers=owner_headers(cid),
    ).json()
    assert len(progress["chart"]) <= 5
    assert progress["chart"][0]["date"] <= progress["chart"][-1]["date"]
