"""API integration tests with mocked classifier."""

from __future__ import annotations

import io


def test_health(client):
    res = client.get("/health")
    assert res.status_code == 200
    data = res.json()
    assert data == {"status": "ok"}
    assert "food_count" not in data
    assert "model_path" not in data
    assert "model_error" not in data


def test_home_page(client):
    res = client.get("/")
    assert res.status_code == 200
    assert "Estimate meal calories" in res.text


def test_predict_valid_image(client, sample_jpeg_bytes):
    res = client.post(
        "/api/predict",
        files={"file": ("meal.jpg", sample_jpeg_bytes, "image/jpeg")},
    )
    assert res.status_code == 200
    data = res.json()
    assert len(data["predictions"]) == 3
    assert data["predictions"][0]["label"] == "pizza"
    assert data["predictions"][0]["matched"] is True
    assert data["predictions"][0]["food_id"] is not None
    assert "do not measure" in data["disclaimer"].lower() or "estimates" in data["disclaimer"].lower()


def test_predict_invalid_extension(client):
    res = client.post(
        "/api/predict",
        files={"file": ("notes.txt", b"not an image", "text/plain")},
    )
    assert res.status_code == 400


def test_predict_invalid_content(client):
    res = client.post(
        "/api/predict",
        files={"file": ("fake.jpg", b"not-really-jpeg", "image/jpeg")},
    )
    assert res.status_code == 400


def test_predict_too_large(client, monkeypatch, sample_jpeg_bytes):
    from app.config import get_settings

    get_settings.cache_clear()
    monkeypatch.setenv("MAX_IMAGE_SIZE_MB", "0.00001")
    get_settings.cache_clear()
    # Rebuild settings used inside dependency — TestClient still uses cached settings
    # from app startup. Call validate path by posting huge payload instead.
    huge = sample_jpeg_bytes + b"\x00" * (11 * 1024 * 1024)
    # Prepend valid JPEG header so mime check might pass size first
    res = client.post(
        "/api/predict",
        files={"file": ("big.jpg", huge, "image/jpeg")},
    )
    assert res.status_code in (400, 413)
    get_settings.cache_clear()


def test_food_search(client):
    res = client.get("/api/foods/search", params={"q": "piz"})
    assert res.status_code == 200
    data = res.json()
    assert any(f["name"] == "Pizza" for f in data)


def test_food_search_empty(client):
    res = client.get("/api/foods/search", params={"q": "zzzznotfound"})
    assert res.status_code == 200
    assert data_empty(res.json())


def data_empty(items):
    return items == []


def test_get_food(client):
    search = client.get("/api/foods/search", params={"q": "Pizza"}).json()
    food_id = search[0]["id"]
    res = client.get(f"/api/foods/{food_id}")
    assert res.status_code == 200
    data = res.json()
    assert data["name"] == "Pizza"
    assert data["common_servings"]
    assert any(n["name"] == "calories" for n in data["nutrients"])


def test_get_food_not_found(client):
    res = client.get("/api/foods/999999")
    assert res.status_code == 404


def test_nutrition_calculate(client):
    food_id = client.get("/api/foods/search", params={"q": "Pizza"}).json()[0]["id"]
    res = client.post(
        "/api/nutrition/calculate",
        json={
            "food_id": food_id,
            "serving_weight_grams": 250,
            "serving_count": 1,
            "predicted_label": "pizza",
            "confidence": 0.9,
        },
    )
    assert res.status_code == 200
    data = res.json()
    # 200 kcal/100g * 250/100 = 500
    assert data["calories_kcal"] == 500.0
    assert data["protein_g"] == 25.0
    assert data["carbohydrates_g"] == 75.0
    assert data["fat_g"] == 20.0
    assert data["fiber_g"] == 5.0
    # sugar missing → null, not zero
    assert data["sugar_g"] is None
    assert "sugar" in data["breakdown"]["missing_nutrients"]
    assert data["breakdown"]["total_weight_grams"] == 250.0


def test_nutrition_serving_count(client):
    food_id = client.get("/api/foods/search", params={"q": "Banana"}).json()[0]["id"]
    res = client.post(
        "/api/nutrition/calculate",
        json={"food_id": food_id, "serving_weight_grams": 100, "serving_count": 2},
    )
    assert res.status_code == 200
    data = res.json()
    assert data["calories_kcal"] == 178.0  # 89 * 2
    assert data["sugar_g"] == 24.0


def test_nutrition_missing_food(client):
    res = client.post(
        "/api/nutrition/calculate",
        json={"food_id": 999999, "serving_weight_grams": 100},
    )
    assert res.status_code == 404


def test_nutrition_history_requires_admin(client):
    food_id = client.get("/api/foods/search", params={"q": "Pizza"}).json()[0]["id"]
    client.post(
        "/api/nutrition/calculate",
        json={"food_id": food_id, "serving_weight_grams": 100, "save_history": True},
    )
    # Shared API_KEY alone is not enough — admin key required
    res = client.get("/api/nutrition/history")
    assert res.status_code == 401


def test_nutrition_history_with_admin(client, monkeypatch):
    from app.config import get_settings

    admin_key = "test-admin-key-for-pytest"
    monkeypatch.setenv("ADMIN_API_KEY", admin_key)
    get_settings.cache_clear()
    try:
        food_id = client.get("/api/foods/search", params={"q": "Pizza"}).json()[0]["id"]
        client.post(
            "/api/nutrition/calculate",
            json={
                "food_id": food_id,
                "serving_weight_grams": 100,
                "save_history": True,
            },
        )
        res = client.get(
            "/api/nutrition/history",
            headers={"X-API-Key": admin_key},
        )
        assert res.status_code == 200
        assert len(res.json()) >= 1
    finally:
        get_settings.cache_clear()
