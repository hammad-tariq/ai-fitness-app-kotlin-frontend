"""Meal planner + recipes API tests."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_day_empty(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/meal-plans/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["nutrition"]["meals_with_data"] == 0
    assert data["nutrition"]["status_text"] == "0 of 4 meals have Data."
    assert data["slots"]["breakfast"] is None
    assert data["slots"]["dinner"] is None


def test_day_forbidden(client: TestClient):
    res = client.get(
        "/api/meal-plans/day",
        params={"client_id": _cid(), "date": "2026-10-26"},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_catalog_seeds_builtins(client: TestClient):
    res = client.get("/api/recipes", params={"meal_type": "breakfast"})
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["total"] >= 1
    assert any(i["is_builtin"] for i in data["items"])
    assert data["items"][0]["ingredient_count"] >= 1


def test_create_recipe_and_add_to_day(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    created = client.post(
        "/api/recipes",
        json={
            "client_id": cid,
            "title": "Homemade chicken rice bowl",
            "description": "Custom dinner",
            "meal_type": "dinner",
            "prep_minutes": 25,
            "servings": 2,
            "calories_kcal": 520,
            "protein_g": 40,
            "carbs_g": 45,
            "fat_g": 15,
            "ingredients": ["Chicken", "Rice", "Broccoli"],
            "steps": ["Cook chicken", "Steam broccoli", "Combine"],
        },
        headers=hdrs,
    )
    assert created.status_code == 201, created.text
    recipe_id = created.json()["id"]
    assert created.json()["ingredient_count"] == 3
    assert created.json()["is_builtin"] is False

    entry = client.post(
        "/api/meal-plans/entries",
        json={
            "client_id": cid,
            "plan_date": "2026-10-26",
            "meal_type": "dinner",
            "recipe_id": recipe_id,
        },
        headers=hdrs,
    )
    assert entry.status_code == 201, entry.text
    assert entry.json()["title"] == "Homemade chicken rice bowl"
    assert entry.json()["calories_kcal"] == 520

    day = client.get(
        "/api/meal-plans/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=hdrs,
    ).json()
    assert day["slots"]["dinner"]["entry_id"] == entry.json()["entry_id"]
    assert day["nutrition"]["meals_with_data"] == 1
    assert day["nutrition"]["calories_kcal"] == 520
    assert day["nutrition"]["protein_g"] == 40


def test_add_builtin_and_remove(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    catalog = client.get(
        "/api/recipes",
        params={"meal_type": "lunch", "client_id": cid},
        headers=hdrs,
    )
    assert catalog.status_code == 200
    builtin = next(i for i in catalog.json()["items"] if i["is_builtin"])
    added = client.post(
        "/api/meal-plans/entries",
        json={
            "client_id": cid,
            "plan_date": "2026-10-26",
            "meal_type": "lunch",
            "recipe_id": builtin["id"],
        },
        headers=hdrs,
    )
    assert added.status_code == 201
    entry_id = added.json()["entry_id"]

    # Upsert same slot with another custom
    again = client.post(
        "/api/meal-plans/entries",
        json={
            "client_id": cid,
            "plan_date": "2026-10-26",
            "meal_type": "lunch",
            "title": "Quick salad",
            "calories_kcal": 200,
            "protein_g": 10,
            "ingredients": ["Lettuce", "Tomato"],
        },
        headers=hdrs,
    )
    assert again.status_code == 201
    assert again.json()["entry_id"] == entry_id
    assert again.json()["title"] == "Quick salad"
    assert again.json()["source"] == "custom"

    deleted = client.delete(
        f"/api/meal-plans/entries/{entry_id}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert deleted.status_code == 204
    day = client.get(
        "/api/meal-plans/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=hdrs,
    ).json()
    assert day["slots"]["lunch"] is None


def test_from_scan(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    res = client.post(
        "/api/meal-plans/entries/from-scan",
        json={
            "client_id": cid,
            "plan_date": "2026-10-26",
            "meal_type": "dinner",
            "title": "One-Pan Chicken and Rice",
            "calories_kcal": 1850,
            "protein_g": 110,
            "carbs_g": 130,
            "fat_g": 95,
            "fiber_g": 12,
            "ingredient_count": 2,
        },
        headers=hdrs,
    )
    assert res.status_code == 201, res.text
    assert res.json()["source"] == "scan"
    day = client.get(
        "/api/meal-plans/day",
        params={"client_id": cid, "date": "2026-10-26"},
        headers=hdrs,
    ).json()
    assert day["nutrition"]["calories_kcal"] == 1850


def test_your_meals_and_delete_recipe(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    created = client.post(
        "/api/recipes",
        json={
            "client_id": cid,
            "title": "My Snack Bowl",
            "meal_type": "snack",
            "calories_kcal": 250,
            "ingredients": ["Yogurt", "Berries"],
        },
        headers=hdrs,
    ).json()
    mine = client.get("/api/recipes/mine", params={"client_id": cid}, headers=hdrs)
    assert mine.status_code == 200
    assert mine.json()["total"] == 1
    assert mine.json()["items"][0]["id"] == created["id"]

    # Cannot delete builtin
    builtins = client.get("/api/recipes").json()["items"]
    builtin_id = next(i["id"] for i in builtins if i["is_builtin"])
    bad = client.delete(
        f"/api/recipes/{builtin_id}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert bad.status_code == 403

    ok = client.delete(
        f"/api/recipes/{created['id']}",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert ok.status_code == 204
    assert (
        client.get(
            "/api/recipes/mine",
            params={"client_id": cid},
            headers=hdrs,
        ).json()["total"]
        == 0
    )


def test_isolation(client: TestClient):
    a, b = _cid(), _cid()
    client.post(
        "/api/meal-plans/entries",
        json={
            "client_id": a,
            "plan_date": "2026-10-26",
            "meal_type": "breakfast",
            "title": "A meal",
            "calories_kcal": 300,
        },
        headers=owner_headers(a),
    )
    day_b = client.get(
        "/api/meal-plans/day",
        params={"client_id": b, "date": "2026-10-26"},
        headers=owner_headers(b),
    ).json()
    assert day_b["slots"]["breakfast"] is None


def test_create_recipe_requires_auth(client: TestClient):
    res = client.post(
        "/api/recipes",
        json={
            "client_id": _cid(),
            "title": "Nope",
            "calories_kcal": 100,
            "meal_type": "snack",
        },
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401
