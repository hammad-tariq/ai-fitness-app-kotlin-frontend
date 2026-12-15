"""Workout discovery, exercise library, custom builder, prefs, sessions."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_home_seeds_catalog(client: TestClient):
    res = client.get("/api/workouts/home")
    assert res.status_code == 200, res.text
    data = res.json()
    assert len(data["focus_areas"]) >= 5
    assert data["focus_areas"][0]["id"] == "chest"
    assert len(data["pick_for_you"]) >= 1
    assert all(not w["is_warmup"] for w in data["pick_for_you"])
    assert len(data["warmups"]) >= 1
    assert all(w["is_warmup"] for w in data["warmups"])


def test_discover_and_focus_filter(client: TestClient):
    home = client.get("/api/workouts/home")
    assert home.status_code == 200
    res = client.get("/api/workouts/discover", params={"focus": "chest"})
    assert res.status_code == 200, res.text
    items = res.json()
    assert isinstance(items, list)
    assert all(i["focus"] == "chest" for i in items)
    assert all(not i["is_custom"] for i in items)


def test_exercises_library(client: TestClient):
    res = client.get("/api/exercises", params={"focus": "chest"})
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["total"] >= 1
    assert data["items"][0]["sets_reps_display"]
    ex_id = data["items"][0]["id"]

    detail = client.get(f"/api/exercises/{ex_id}")
    assert detail.status_code == 200, detail.text
    body = detail.json()
    assert body["name"]
    assert isinstance(body["instructions"], list)
    assert len(body["instructions"]) >= 1


def test_focus_areas_and_music(client: TestClient):
    areas = client.get("/api/focus-areas")
    assert areas.status_code == 200
    assert any(a["id"] == "abs" for a in areas.json())

    music = client.get("/api/workout-music")
    assert music.status_code == 200
    tracks = music.json()
    assert len(tracks) >= 2
    assert tracks[0]["id"] == "bright_sunrise"


def test_custom_workout_flow(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    lib = client.get("/api/exercises", params={"limit": 3})
    assert lib.status_code == 200
    ids = [i["id"] for i in lib.json()["items"][:2]]
    assert len(ids) >= 2

    created = client.post(
        "/api/workouts/custom",
        json={"client_id": cid, "title": "New Training", "exercise_ids": ids},
        headers=hdrs,
    )
    assert created.status_code == 201, created.text
    data = created.json()
    assert data["title"] == "New Training"
    assert data["exercise_count"] == 2
    assert data["client_id"] == cid

    mine = client.get(
        "/api/workouts/custom/mine",
        params={"client_id": cid},
        headers=hdrs,
    )
    assert mine.status_code == 200, mine.text
    cards = mine.json()
    assert len(cards) >= 1
    assert cards[0]["is_custom"] is True
    assert cards[0]["title"] == "New Training"


def test_custom_mine_forbidden(client: TestClient):
    res = client.get(
        "/api/workouts/custom/mine",
        params={"client_id": _cid()},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_workout_prefs(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    got = client.get("/api/workout-prefs", params={"client_id": cid}, headers=hdrs)
    assert got.status_code == 200, got.text
    assert got.json()["music_id"] == "bright_sunrise"

    saved = client.put(
        "/api/workout-prefs",
        json={
            "client_id": cid,
            "voice_enabled": False,
            "voice_volume": 0.4,
            "music_id": "power_pulse",
            "music_volume": 0.2,
            "mute": True,
            "auto_counting_enabled": True,
            "rest_timer_seconds": 45,
            "countdown_seconds": 15,
        },
        headers=hdrs,
    )
    assert saved.status_code == 200, saved.text
    body = saved.json()
    assert body["music_id"] == "power_pulse"
    assert body["music_title"] == "Power Pulse"
    assert body["mute"] is True
    assert body["rest_timer_seconds"] == 45

    again = client.get("/api/workout-prefs", params={"client_id": cid}, headers=hdrs)
    assert again.json()["music_id"] == "power_pulse"


def test_session_start_complete_resume(client: TestClient):
    cid = _cid()
    hdrs = owner_headers(cid)
    home = client.get("/api/workouts/home")
    workout_id = home.json()["pick_for_you"][0]["id"]

    started = client.post(
        "/api/workout-sessions/start",
        json={"client_id": cid, "workout_id": workout_id},
        headers=hdrs,
    )
    assert started.status_code == 201, started.text
    session_id = started.json()["id"]
    assert started.json()["status"] == "active"

    resumed = client.post(
        "/api/workout-sessions/start",
        json={"client_id": cid, "workout_id": workout_id},
        headers=hdrs,
    )
    assert resumed.status_code == 200, resumed.text
    assert resumed.json()["id"] == session_id

    done = client.post(
        f"/api/workout-sessions/{session_id}/complete",
        json={
            "client_id": cid,
            "duration_seconds": 600,
            "calories_kcal": 120,
            "exercises_completed": 3,
        },
        headers=hdrs,
    )
    assert done.status_code == 200, done.text
    assert done.json()["status"] == "completed"
    assert done.json()["duration_seconds"] == 600

    conflict = client.post(
        f"/api/workout-sessions/{session_id}/complete",
        json={"client_id": cid},
        headers=hdrs,
    )
    assert conflict.status_code == 409
