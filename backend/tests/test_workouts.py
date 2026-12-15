"""Top-card workout API tests (auth, multipart, slim list, delete, idempotency)."""

from __future__ import annotations

import io
import json
import uuid
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient
from PIL import Image

from app.services.s3_storage import UploadedMedia
from tests.conftest import TEST_API_KEY, owner_headers


def _exercise(**overrides):
    base = {
        "name": "Barbell Bench Press",
        "duration_seconds": 30,
        "instructions": [
            "Lie flat on the bench with feet planted.",
            "Lower the bar slowly to mid-chest.",
            "Press upward until arms are extended.",
        ],
        "focus_areas": ["Pectorals", "Triceps", "Anterior deltoids"],
        "common_mistakes": [
            "Flaring the elbows too wide",
            "Lifting the hips off the bench",
        ],
        "breathing_tips": [
            "Inhale as you lower the barbell",
            "Exhale as you press up",
        ],
    }
    base.update(overrides)
    return base


def _workout(**overrides):
    base = {
        "client_id": str(uuid.uuid4()),
        "title": "Chest Workout",
        "duration_minutes": 25,
        "calories_kcal": 412,
        "category": "strength",
        "settings": {
            "mute": False,
            "background_music": {
                "title": "Bright Sunrise",
                "duration_seconds": 138,
                "volume": 0.75,
            },
            "auto_counting_enabled": False,
            "rest_timer_seconds": 30,
            "countdown_seconds": 10,
        },
        "exercises": [
            _exercise(),
            _exercise(name="Incline Dumbbell Press", duration_seconds=45),
        ],
    }
    base.update(overrides)
    return base


def _png_bytes() -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", (32, 32), color=(20, 80, 200)).save(buf, format="PNG")
    return buf.getvalue()


def _create(
    client: TestClient,
    payload: dict,
    files: dict | None = None,
    headers: dict | None = None,
):
    data = {"payload": json.dumps(payload)}
    upload_files = files or {}
    hdrs = dict(headers or {})
    if "client_id" in payload and "X-Client-Id" not in hdrs:
        hdrs["X-Client-Id"] = str(payload["client_id"])
    return client.post(
        "/api/workouts",
        data=data,
        files=upload_files,
        headers=hdrs or None,
    )


def test_create_requires_auth(client: TestClient):
    res = client.post(
        "/api/workouts",
        data={"payload": json.dumps(_workout())},
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401


def test_create_workout(client: TestClient):
    res = _create(client, _workout())
    assert res.status_code == 201, res.text
    data = res.json()
    assert data["title"] == "Chest Workout"
    assert data["duration_minutes"] == 25
    assert data["calories_kcal"] == 412
    assert data["exercise_count"] == 2
    assert data["exercises"][0]["duration_display"] == "00:30"
    assert data["exercises"][0]["focus_areas"] == [
        "Pectorals",
        "Triceps",
        "Anterior deltoids",
    ]
    assert data["exercises"][0]["video_url"] is None
    assert data["settings"]["background_music"]["title"] == "Bright Sunrise"
    assert data["settings"]["rest_timer_seconds"] == 30
    assert data["settings"]["countdown_seconds"] == 10


def test_create_with_s3_media(client: TestClient):
    async def _fake_upload(file, *, kind, folder=None, settings=None):
        name = file.filename or "x"
        return UploadedMedia(
            url=f"https://cdn.example/{kind}/{name}",
            key=f"workouts/{kind}/{name}",
            content_type="image/png" if kind == "thumbnail" else "video/mp4",
            size_bytes=100,
        )

    with patch("app.api.routes.workouts.upload_file", new=AsyncMock(side_effect=_fake_upload)):
        res = _create(
            client,
            _workout(),
            files={
                "thumbnail": ("card.png", _png_bytes(), "image/png"),
                "video": ("intro.mp4", b"\x00\x00\x00\x18ftypmp42", "video/mp4"),
                "exercise_0_thumbnail": ("ex0.png", _png_bytes(), "image/png"),
                "exercise_0_video": ("ex0.mp4", b"\x00\x00\x00\x18ftypmp42", "video/mp4"),
            },
        )
    assert res.status_code == 201, res.text
    data = res.json()
    assert data["thumbnail_url"] == "https://cdn.example/thumbnail/card.png"
    assert data["video_url"] == "https://cdn.example/video/intro.mp4"
    assert data["exercises"][0]["thumbnail_url"] == "https://cdn.example/thumbnail/ex0.png"
    assert data["exercises"][0]["video_url"] == "https://cdn.example/video/ex0.mp4"


def test_create_idempotency(client: TestClient):
    payload = _workout(title="Idempotent")
    headers = {
        **owner_headers(payload["client_id"]),
        "Idempotency-Key": "same-key-123",
    }
    first = _create(client, payload, headers=headers)
    assert first.status_code == 201, first.text
    second = _create(client, payload, headers=headers)
    assert second.status_code == 201
    assert first.json()["id"] == second.json()["id"]


def test_list_workouts_slim(client: TestClient):
    cid = str(uuid.uuid4())
    _create(client, _workout(client_id=cid, title="A"))
    _create(client, _workout(client_id=cid, title="B"))
    # Owned workouts are private — list with matching client_id + X-Client-Id
    res = client.get(
        "/api/workouts",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200
    data = res.json()
    assert data["total"] >= 2
    assert len(data["items"]) >= 2
    # Slim list: no nested exercises / settings
    assert "exercises" not in data["items"][0]
    assert "settings" not in data["items"][0]
    assert "exercise_count" in data["items"][0]
    assert "thumbnail_url" in data["items"][0]


def test_list_filter_by_client_id(client: TestClient):
    cid = str(uuid.uuid4())
    _create(client, _workout(client_id=cid, title="Mine"))
    _create(client, _workout(title="Other"))
    res = client.get(
        "/api/workouts",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200
    data = res.json()
    assert data["total"] == 1
    assert data["items"][0]["title"] == "Mine"


def test_get_one_workout(client: TestClient):
    created = _create(client, _workout()).json()
    res = client.get(
        f"/api/workouts/{created['id']}",
        headers=owner_headers(created["client_id"]),
    )
    assert res.status_code == 200
    body = res.json()
    assert body["id"] == created["id"]
    assert "exercises" in body
    assert "settings" in body


def test_get_missing_workout(client: TestClient):
    res = client.get("/api/workouts/999999")
    assert res.status_code == 404


def test_update_workout(client: TestClient):
    created = _create(client, _workout()).json()
    wid = created["id"]
    res = client.put(
        f"/api/workouts/{wid}",
        data={
            "payload": json.dumps(
                {
                    "title": "Updated Chest",
                    "calories_kcal": 500,
                    "settings": {
                        "mute": True,
                        "background_music": {
                            "title": "Bright Sunrise",
                            "duration_seconds": 138,
                            "volume": 0.5,
                        },
                        "auto_counting_enabled": True,
                        "rest_timer_seconds": 45,
                        "countdown_seconds": 15,
                    },
                    "exercises": [
                        _exercise(name="Push Ups", duration_seconds=60),
                    ],
                }
            )
        },
        headers=owner_headers(created["client_id"]),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["title"] == "Updated Chest"
    assert data["calories_kcal"] == 500
    assert data["exercise_count"] == 1
    assert data["exercises"][0]["name"] == "Push Ups"
    assert data["exercises"][0]["duration_display"] == "01:00"
    assert data["settings"]["mute"] is True
    assert data["settings"]["rest_timer_seconds"] == 45
    assert data["settings"]["countdown_seconds"] == 15


def test_update_by_owner_client_id(client: TestClient):
    cid = str(uuid.uuid4())
    created = _create(client, _workout(client_id=cid)).json()
    # Wrong shared API key — ownership via matching X-Client-Id still allowed on update
    res = client.put(
        f"/api/workouts/{created['id']}",
        data={"payload": json.dumps({"title": "Owned Update"})},
        headers={"X-API-Key": "not-the-key", "X-Client-Id": cid},
    )
    assert res.status_code == 200, res.text
    assert res.json()["title"] == "Owned Update"
    assert TEST_API_KEY  # fixture constant still defined


def test_update_forbidden_wrong_owner(client: TestClient):
    created = _create(client, _workout()).json()
    res = client.put(
        f"/api/workouts/{created['id']}",
        data={"payload": json.dumps({"title": "Nope"})},
        headers={"X-API-Key": "not-the-key", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_update_missing(client: TestClient):
    res = client.put(
        "/api/workouts/999999",
        data={"payload": json.dumps({"title": "Nope"})},
    )
    assert res.status_code == 404


def test_delete_workout(client: TestClient):
    created = _create(client, _workout()).json()
    hdrs = owner_headers(created["client_id"])
    res = client.delete(f"/api/workouts/{created['id']}", headers=hdrs)
    assert res.status_code == 204
    assert (
        client.get(f"/api/workouts/{created['id']}", headers=hdrs).status_code == 404
    )


def test_create_requires_exercises(client: TestClient):
    body = _workout()
    body["exercises"] = []
    res = _create(client, body)
    assert res.status_code == 422


def test_create_requires_client_id(client: TestClient):
    body = _workout()
    del body["client_id"]
    res = _create(client, body)
    assert res.status_code == 422


def test_create_invalid_duration(client: TestClient):
    body = _workout(exercises=[_exercise(duration_seconds=1)])
    res = _create(client, body)
    assert res.status_code == 422


def test_update_empty_body(client: TestClient):
    created = _create(client, _workout()).json()
    res = client.put(
        f"/api/workouts/{created['id']}",
        data={"payload": "{}"},
        headers=owner_headers(created["client_id"]),
    )
    assert res.status_code == 422
