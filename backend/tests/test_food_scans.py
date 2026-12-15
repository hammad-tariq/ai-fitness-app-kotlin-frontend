"""Food scan analyze + private meal log tests."""

from __future__ import annotations

import io
import uuid
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient
from PIL import Image

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def _jpeg_bytes() -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", (64, 64), color=(180, 90, 40)).save(buf, format="JPEG")
    return buf.getvalue()


def _log_payload(cid: str, **overrides):
    base = {
        "client_id": cid,
        "title": "One-Pan Chicken and Rice",
        "tag": "Moderate; high protein but calorie dense",
        "meal_type": "breakfast",
        "servings": 3,
        "total_grams": 900,
        "total_kcal": 1850,
        "macros": {
            "protein_g": 110,
            "carbs_g": 130,
            "fat_g": 95,
            "fiber_g": 12,
        },
        "items": [
            {
                "name": "Chicken Thighs",
                "food_id": 1,
                "grams": 500,
                "kcal": 1250,
                "protein_g": 90,
            },
            {
                "name": "Rice & Veggies",
                "grams": 400,
                "kcal": 600,
                "carbs_g": 120,
            },
        ],
        "logged_at": (datetime.now(timezone.utc) - timedelta(hours=2)).isoformat(),
    }
    base.update(overrides)
    return base


def test_list_empty(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/food-scans/logs",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200
    data = res.json()
    assert data["total"] == 0
    assert data["items"] == []


def test_list_forbidden(client: TestClient):
    res = client.get(
        "/api/food-scans/logs",
        params={"client_id": _cid()},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_analyze_requires_auth(client: TestClient):
    res = client.post(
        "/api/food-scans/analyze",
        files={"file": ("food.jpg", _jpeg_bytes(), "image/jpeg")},
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401


def test_analyze_returns_draft(client: TestClient):
    res = client.post(
        "/api/food-scans/analyze",
        files={"file": ("food.jpg", _jpeg_bytes(), "image/jpeg")},
        headers={"X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["title"]
    assert data["total_kcal"] >= 0
    assert data["items"]
    assert data["items"][0]["name"]
    assert data["suggested_meal_type"] in {
        "breakfast",
        "lunch",
        "dinner",
        "snack",
    }
    # Mock classifier → pizza fixture food
    assert data["predicted_label"] == "pizza"
    assert data["items"][0]["food_id"] is not None


def test_create_log_and_list_slim(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    created = client.post(
        "/api/food-scans/logs",
        json=_log_payload(cid),
        headers=hdrs,
    )
    assert created.status_code == 201, created.text
    body = created.json()
    assert body["title"] == "One-Pan Chicken and Rice"
    assert body["meal_type_label"] == "Breakfast"
    assert body["time_display"]
    assert body["total_kcal"] == 1850
    assert len(body["items"]) == 2
    assert body["macros"]["protein_g"] == 110

    listed = client.get(
        "/api/food-scans/logs",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert listed.status_code == 200
    data = listed.json()
    assert data["total"] == 1
    card = data["items"][0]
    assert "items" not in card  # slim list
    assert card["meal_type_label"] == "Breakfast"
    assert card["total_kcal"] == 1850

    detail = client.get(
        f"/api/food-scans/logs/{body['id']}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert detail.status_code == 200
    assert len(detail.json()["items"]) == 2


def test_idempotency(client: TestClient):
    cid = _cid()
    headers = {**owner_headers(cid), "Idempotency-Key": "food-scan-1"}
    a = client.post("/api/food-scans/logs", json=_log_payload(cid), headers=headers)
    b = client.post("/api/food-scans/logs", json=_log_payload(cid), headers=headers)
    assert a.status_code == 201
    assert b.status_code == 201
    assert a.json()["id"] == b.json()["id"]


def test_bulk_delete_own_only(client: TestClient):
    a, b = _cid(), _cid()
    log_a = client.post(
        "/api/food-scans/logs",
        json=_log_payload(a),
        headers=owner_headers(a),
    ).json()
    log_b = client.post(
        "/api/food-scans/logs",
        json=_log_payload(b, title="Other"),
        headers=owner_headers(b),
    ).json()
    res = client.request(
        "DELETE",
        "/api/food-scans/logs",
        json={"client_id": a, "ids": [log_a["id"], log_b["id"]]},
        headers=owner_headers(a),
    )
    assert res.status_code == 200, res.text
    assert res.json()["deleted"] == 1
    assert (
        client.get(
            "/api/food-scans/logs",
            params={"client_id": a},
            headers=owner_headers(a),
        ).json()["total"]
        == 0
    )
    assert (
        client.get(
            "/api/food-scans/logs",
            params={"client_id": b},
            headers=owner_headers(b),
        ).json()["total"]
        == 1
    )


def test_isolation(client: TestClient):
    a, b = _cid(), _cid()
    client.post(
        "/api/food-scans/logs",
        json=_log_payload(a),
        headers=owner_headers(a),
    )
    client.post(
        "/api/food-scans/logs",
        json=_log_payload(b),
        headers=owner_headers(b),
    )
    assert (
        client.get(
            "/api/food-scans/logs",
            params={"client_id": a},
            headers=owner_headers(a),
        ).json()["total"]
        == 1
    )


def test_reject_future_logged_at(client: TestClient):
    cid = _cid()
    future = (datetime.now(timezone.utc) + timedelta(days=2)).isoformat()
    res = client.post(
        "/api/food-scans/logs",
        json=_log_payload(cid, logged_at=future),
        headers=owner_headers(cid),
    )
    assert res.status_code == 422


def test_create_requires_auth(client: TestClient):
    res = client.post(
        "/api/food-scans/logs",
        json=_log_payload(_cid()),
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401
