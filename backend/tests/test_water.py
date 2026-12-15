"""Water tracker API tests."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_water_day_empty(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/water/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["intake_ml"] == 0
    assert data["goal_ml"] == 2000
    assert data["serving_ml"] == 250
    assert data["glasses_consumed"] == 0
    assert data["glasses_goal"] == 8
    assert data["status_text"] == "0 of 8 glasses"


def test_water_day_forbidden(client: TestClient):
    res = client.get(
        "/api/water/day",
        params={"client_id": _cid(), "date": "2026-10-26"},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_adjust_and_set_intake(client: TestClient):
    cid = _cid()
    day = "2026-10-26"
    hdrs = owner_headers(cid)

    plus = client.post(
        "/api/water/adjust",
        json={"client_id": cid, "log_date": day, "delta_servings": 3},
        headers=hdrs,
    )
    assert plus.status_code == 200, plus.text
    assert plus.json()["intake_ml"] == 750
    assert plus.json()["glasses_consumed"] == 3

    minus = client.post(
        "/api/water/adjust",
        json={"client_id": cid, "log_date": day, "delta_servings": -1},
        headers=hdrs,
    )
    assert minus.status_code == 200
    assert minus.json()["intake_ml"] == 500

    custom = client.put(
        "/api/water/intake",
        json={"client_id": cid, "log_date": day, "intake_ml": 800},
        headers=hdrs,
    )
    assert custom.status_code == 200, custom.text
    assert custom.json()["intake_ml"] == 800
    assert custom.json()["intake_liters"] == 0.8


def test_water_prefs(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    got = client.get("/api/water/prefs", params={"client_id": cid}, headers=hdrs)
    assert got.status_code == 200
    assert got.json()["serving_ml"] == 250

    saved = client.put(
        "/api/water/prefs",
        json={
            "client_id": cid,
            "serving_ml": 500,
            "goal_liters": 2.3,
            "notifications_enabled": True,
        },
        headers=hdrs,
    )
    assert saved.status_code == 200, saved.text
    body = saved.json()
    assert body["serving_ml"] == 500
    assert body["goal_ml"] == 2300
    assert body["notifications_enabled"] is True

    day = client.get(
        "/api/water/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=hdrs,
    )
    assert day.json()["goal_ml"] == 2300
    assert day.json()["serving_ml"] == 500

    # 1 serving of 500
    adj = client.post(
        "/api/water/adjust",
        json={"client_id": cid, "log_date": "2026-10-26", "delta_servings": 1},
        headers=hdrs,
    )
    assert adj.json()["intake_ml"] == 500
    assert adj.json()["glasses_consumed"] == 1


def test_nutrition_prefs_and_day_goals(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    prefs = client.get("/api/nutrition/prefs", params={"client_id": cid}, headers=hdrs)
    assert prefs.status_code == 200, prefs.text
    assert prefs.json()["source"] == "default"
    assert prefs.json()["calories_goal_kcal"] == 2000

    saved = client.put(
        "/api/nutrition/prefs",
        json={
            "client_id": cid,
            "calories_goal_kcal": 1000,
            "protein_goal_g": 60,
            "carbs_goal_g": 120,
            "fat_goal_g": 40,
        },
        headers=hdrs,
    )
    assert saved.status_code == 200, saved.text
    assert saved.json()["source"] == "prefs"

    day = client.get(
        "/api/meal-plans/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=hdrs,
    )
    assert day.status_code == 200, day.text
    n = day.json()["nutrition"]
    assert n["calories_goal_kcal"] == 1000
    assert n["protein_goal_g"] == 60
    assert n["goals_source"] == "prefs"
    assert n["calories_progress_ratio"] == 0.0
