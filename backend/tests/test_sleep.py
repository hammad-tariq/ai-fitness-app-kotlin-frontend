"""Sleep tracker API tests (auth, manual log, track/wake/rate, privacy)."""

from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from tests.conftest import owner_headers


def _cid() -> str:
    return str(uuid.uuid4())


def test_overview_empty(client: TestClient):
    cid = _cid()
    res = client.get(
        "/api/sleep/overview",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["has_records"] is False
    assert data["recent_logs"] == []
    assert len(data["chart"]) == 7
    assert data["week_total"]["total_minutes"] == 0
    assert data["settings"]["bed_time"] == "22:00"
    assert data["active_session"] is None


def test_overview_forbidden(client: TestClient):
    res = client.get(
        "/api/sleep/overview",
        params={"client_id": _cid()},
        headers={"X-API-Key": "wrong", "X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 403


def test_sounds_public(client: TestClient):
    res = client.get("/api/sleep/sounds", headers={"X-API-Key": "wrong"})
    assert res.status_code == 200
    assert len(res.json()) >= 1
    assert res.json()[0]["id"]


def test_manual_log_and_overview(client: TestClient):
    cid = _cid()
    bed = datetime.now(timezone.utc) - timedelta(hours=8)
    wake = datetime.now(timezone.utc) - timedelta(hours=1)
    created = client.post(
        "/api/sleep/logs",
        json={
            "client_id": cid,
            "bed_at": bed.isoformat(),
            "wake_at": wake.isoformat(),
            "quality": "good",
        },
        headers=owner_headers(cid),
    )
    assert created.status_code == 201, created.text
    body = created.json()
    assert body["duration_minutes"] == 7 * 60
    assert body["source"] == "manual"
    assert body["quality"] == "good"
    assert "hour" in body["duration_display"]

    overview = client.get(
        "/api/sleep/overview",
        params={"client_id": cid},
        headers=owner_headers(cid),
    ).json()
    assert overview["has_records"] is True
    assert overview["sleep_score"] is not None
    assert len(overview["recent_logs"]) == 1
    assert overview["week_total"]["total_minutes"] == 7 * 60


def test_same_night_upsert(client: TestClient):
    cid = _cid()
    night = datetime.now(timezone.utc).replace(hour=22, minute=0, second=0, microsecond=0) - timedelta(
        days=1
    )
    wake1 = night + timedelta(hours=7)
    wake2 = night + timedelta(hours=8)
    first = client.post(
        "/api/sleep/logs",
        json={"client_id": cid, "bed_at": night.isoformat(), "wake_at": wake1.isoformat()},
        headers=owner_headers(cid),
    )
    second = client.post(
        "/api/sleep/logs",
        json={"client_id": cid, "bed_at": night.isoformat(), "wake_at": wake2.isoformat()},
        headers=owner_headers(cid),
    )
    assert first.status_code == 201
    assert second.status_code == 200
    assert first.json()["id"] == second.json()["id"]
    assert second.json()["duration_minutes"] == 8 * 60
    listed = client.get(
        "/api/sleep/logs",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert listed.json()["total"] == 1


def test_settings_upsert(client: TestClient):
    cid = _cid()
    res = client.put(
        "/api/sleep/settings",
        json={
            "client_id": cid,
            "bed_time": "22:30",
            "alarm_time": "06:15",
            "repeat": "every_week",
            "weekdays": [0, 2, 4],
            "sound_id": "morning_star",
        },
        headers=owner_headers(cid),
    )
    assert res.status_code == 200, res.text
    data = res.json()
    assert data["bed_time"] == "22:30"
    assert data["alarm_time"] == "06:15"
    assert data["repeat"] == "every_week"
    assert data["weekdays"] == [0, 2, 4]
    assert data["sound_title"] == "Morning Star"

    got = client.get(
        "/api/sleep/settings",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert got.json()["sound_id"] == "morning_star"


def test_invalid_sound(client: TestClient):
    cid = _cid()
    res = client.put(
        "/api/sleep/settings",
        json={
            "client_id": cid,
            "bed_time": "22:00",
            "alarm_time": "06:00",
            "sound_id": "not_a_real_sound",
        },
        headers=owner_headers(cid),
    )
    assert res.status_code == 422


def test_track_wake_rate_flow(client: TestClient):
    cid = _cid()
    started = datetime.now(timezone.utc) - timedelta(hours=6)
    start = client.post(
        "/api/sleep/sessions/start",
        json={"client_id": cid, "started_at": started.isoformat()},
        headers=owner_headers(cid),
    )
    assert start.status_code == 201, start.text
    sid = start.json()["id"]
    assert start.json()["status"] == "active"

    # Resume returns same session
    again = client.post(
        "/api/sleep/sessions/start",
        json={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert again.status_code == 200
    assert again.json()["id"] == sid

    active = client.get(
        "/api/sleep/sessions/active",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert active.status_code == 200
    assert active.json()["id"] == sid

    ended = started + timedelta(hours=6)
    wake = client.post(
        f"/api/sleep/sessions/{sid}/wake",
        json={"client_id": cid, "ended_at": ended.isoformat()},
        headers=owner_headers(cid),
    )
    assert wake.status_code == 200, wake.text
    assert wake.json()["status"] == "completed"
    assert wake.json()["duration_seconds"] == 6 * 3600
    assert wake.json()["log_id"] is not None

    rated = client.post(
        f"/api/sleep/sessions/{sid}/rate",
        json={"client_id": cid, "quality": "great"},
        headers=owner_headers(cid),
    )
    assert rated.status_code == 200, rated.text
    assert rated.json()["quality"] == "great"

    logs = client.get(
        "/api/sleep/logs",
        params={"client_id": cid},
        headers=owner_headers(cid),
    ).json()
    assert logs["total"] == 1
    assert logs["items"][0]["source"] == "tracked"
    assert logs["items"][0]["quality"] == "great"


def test_rate_before_wake_conflict(client: TestClient):
    cid = _cid()
    start = client.post(
        "/api/sleep/sessions/start",
        json={"client_id": cid},
        headers=owner_headers(cid),
    )
    sid = start.json()["id"]
    res = client.post(
        f"/api/sleep/sessions/{sid}/rate",
        json={"client_id": cid, "quality": "good"},
        headers=owner_headers(cid),
    )
    assert res.status_code == 409


def test_delete_log(client: TestClient):
    cid = _cid()
    bed = datetime.now(timezone.utc) - timedelta(hours=8)
    wake = datetime.now(timezone.utc) - timedelta(hours=1)
    created = client.post(
        "/api/sleep/logs",
        json={"client_id": cid, "bed_at": bed.isoformat(), "wake_at": wake.isoformat()},
        headers=owner_headers(cid),
    ).json()
    res = client.delete(
        f"/api/sleep/logs/{created['id']}",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert res.status_code == 204
    listed = client.get(
        "/api/sleep/logs",
        params={"client_id": cid},
        headers=owner_headers(cid),
    )
    assert listed.json()["total"] == 0


def test_isolation(client: TestClient):
    a, b = _cid(), _cid()
    bed = datetime.now(timezone.utc) - timedelta(hours=8)
    wake = datetime.now(timezone.utc) - timedelta(hours=1)
    client.post(
        "/api/sleep/logs",
        json={"client_id": a, "bed_at": bed.isoformat(), "wake_at": wake.isoformat()},
        headers=owner_headers(a),
    )
    client.post(
        "/api/sleep/logs",
        json={
            "client_id": b,
            "bed_at": bed.isoformat(),
            "wake_at": (wake + timedelta(minutes=30)).isoformat(),
        },
        headers=owner_headers(b),
    )
    assert (
        client.get(
            "/api/sleep/logs",
            params={"client_id": a},
            headers=owner_headers(a),
        ).json()["total"]
        == 1
    )
    assert (
        client.get(
            "/api/sleep/logs",
            params={"client_id": b},
            headers=owner_headers(b),
        ).json()["total"]
        == 1
    )


def test_reject_too_short(client: TestClient):
    cid = _cid()
    now = datetime.now(timezone.utc)
    res = client.post(
        "/api/sleep/logs",
        json={
            "client_id": cid,
            "bed_at": (now - timedelta(minutes=2)).isoformat(),
            "wake_at": now.isoformat(),
        },
        headers=owner_headers(cid),
    )
    assert res.status_code == 422


def test_create_requires_auth(client: TestClient):
    res = client.post(
        "/api/sleep/logs",
        json={
            "client_id": _cid(),
            "bed_at": datetime.now(timezone.utc).isoformat(),
            "wake_at": (datetime.now(timezone.utc) + timedelta(hours=7)).isoformat(),
        },
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401
