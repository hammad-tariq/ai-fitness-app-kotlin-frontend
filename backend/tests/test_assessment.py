"""Assessment API and plan analyzer tests."""

from __future__ import annotations

import uuid

import pytest
from fastapi.testclient import TestClient

from app.config import get_settings
from app.schemas.assessment import (
    AssessmentCreateRequest,
    DietPreference,
    FitnessGoal,
    Gender,
    SleepQuality,
    WeightUnit,
)
from app.services.plan_analyzer import analyze_plan, weight_to_kg
from tests.conftest import owner_headers


def _payload(**overrides):
    base = {
        "client_id": str(uuid.uuid4()),
        "fitness_goal": "try_ai_coach",
        "gender": "female",
        "weight": 128,
        "weight_unit": "kg",
        "age": 18,
        "previous_fitness_experience": True,
        "physical_limitations": ["Back Pain", "Knee pain"],
        "diet_preference": "carbo_diet",
        "commitment_days": 5,
        "sleep_quality": "great",
    }
    base.update(overrides)
    return base


def _post(client: TestClient, **overrides):
    body = _payload(**overrides)
    return client.post(
        "/api/assessments",
        json=body,
        headers=owner_headers(body["client_id"]),
    )


def test_weight_to_kg_lbs():
    assert weight_to_kg(220, WeightUnit.LBS) == pytest.approx(99.79, rel=1e-3)


def test_analyze_plan_deterministic():
    req = AssessmentCreateRequest(
        client_id=uuid.uuid4(),
        fitness_goal=FitnessGoal.LOSE_WEIGHT,
        gender=Gender.MALE,
        weight=80,
        weight_unit=WeightUnit.KG,
        age=30,
        previous_fitness_experience=False,
        physical_limitations=["Arthritis"],
        diet_preference=DietPreference.PLANT_BASED,
        commitment_days=3,
        sleep_quality=SleepQuality.NORMAL,
    )
    a = analyze_plan(req)
    b = analyze_plan(req)
    assert a.model_dump() == b.model_dump()
    assert a.weekly_days == 3
    assert a.calorie_target_kcal >= 1500
    assert len(a.weekly_schedule) == 3
    assert a.limitations_applied == ["Arthritis"]


def test_submit_assessment_success(client: TestClient):
    res = _post(client)
    assert res.status_code == 201, res.text
    data = res.json()
    assert data["fitness_goal"] == "try_ai_coach"
    assert data["fitness_goal_label"] == "I wanna try AI Coach"
    assert data["gender"] == "female"
    assert data["weight_kg"] == 128.0
    assert data["age"] == 18
    assert data["previous_fitness_experience"] is True
    assert "Back Pain" in data["physical_limitations"]
    assert data["diet_preference"] == "carbo_diet"
    assert data["commitment_days"] == 5
    assert data["sleep_quality"] == "great"
    assert data["sleep_quality_label"].startswith("Great")
    plan = data["plan"]
    assert plan["plan_name"]
    assert plan["weekly_days"] == 5
    assert len(plan["weekly_schedule"]) == 5
    assert plan["macros"]["calories_kcal"] == plan["calorie_target_kcal"]
    assert plan["method"] == "rule_based_templates"


def test_submit_all_goals(client: TestClient):
    for goal in (
        "lose_weight",
        "try_ai_coach",
        "get_bulks",
        "gain_endurance",
        "just_trying",
    ):
        res = _post(client, fitness_goal=goal)
        assert res.status_code == 201, res.text
        assert res.json()["fitness_goal"] == goal


def test_submit_lbs_converts(client: TestClient):
    res = _post(client, weight=154.32, weight_unit="lbs", gender="male", age=25)
    assert res.status_code == 201
    assert res.json()["weight_kg"] == pytest.approx(70.0, abs=0.05)


def test_invalid_goal(client: TestClient):
    res = client.post("/api/assessments", json=_payload(fitness_goal="fly"))
    assert res.status_code == 422


def test_invalid_age(client: TestClient):
    res = client.post("/api/assessments", json=_payload(age=9))
    assert res.status_code == 422


def test_invalid_commitment_days(client: TestClient):
    res = client.post("/api/assessments", json=_payload(commitment_days=8))
    assert res.status_code == 422


def test_too_many_limitations(client: TestClient):
    tags = [f"Issue {i}" for i in range(11)]
    res = client.post("/api/assessments", json=_payload(physical_limitations=tags))
    assert res.status_code == 422


def test_empty_limitations_ok(client: TestClient):
    res = _post(client, physical_limitations=[])
    assert res.status_code == 201
    assert res.json()["physical_limitations"] == []


def test_invalid_client_id(client: TestClient):
    body = _payload()
    body["client_id"] = "not-a-uuid"
    res = client.post("/api/assessments", json=body)
    assert res.status_code == 422


def test_missing_required_field(client: TestClient):
    body = _payload()
    del body["sleep_quality"]
    res = client.post("/api/assessments", json=body)
    assert res.status_code == 422


def test_duplicate_rejected_when_enabled(client: TestClient, monkeypatch):
    monkeypatch.setenv("ASSESSMENT_REJECT_DUPLICATE_CLIENT", "true")
    get_settings.cache_clear()
    try:
        cid = str(uuid.uuid4())
        first = _post(client, client_id=cid)
        assert first.status_code == 201, first.text
        second = _post(client, client_id=cid)
        assert second.status_code == 409, second.text
    finally:
        get_settings.cache_clear()


def test_sleep_and_diet_enums(client: TestClient):
    for sleep in ("excellent", "great", "normal", "bad", "insomniac"):
        res = _post(client, sleep_quality=sleep)
        assert res.status_code == 201, sleep
    for diet in ("plant_based", "traditional", "specialized", "carbo_diet"):
        res = _post(client, diet_preference=diet)
        assert res.status_code == 201, diet
