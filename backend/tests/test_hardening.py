"""Audit hardening tests: idempotency tenancy, auth, readiness, atomic water, sessions."""

from __future__ import annotations

import io
import threading
import uuid
from datetime import date, datetime, timezone

import pytest
from fastapi.testclient import TestClient
from PIL import Image
from pydantic import BaseModel
from sqlalchemy import create_engine
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import sessionmaker

from app.config import get_settings
from app.database.entities import (
    Base,
    Food,
    IdempotencyRecord,
    SleepSession,
    WorkoutSession,
)
from app.schemas.water import WaterAdjustRequest, WaterIntakeSetRequest
from app.services import idempotency as idem
from app.services.food_classifier import set_classifier
from app.services.water_service import adjust_intake, set_intake
from app.utils.timeutil import calendar_date_for
from tests.conftest import MockClassifier, owner_headers


class _Body(BaseModel):
    value: str


def _jpeg() -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", (64, 64), (10, 120, 40)).save(buf, format="JPEG")
    return buf.getvalue()


class _UnloadedClassifier(MockClassifier):
    @property
    def is_loaded(self) -> bool:
        return False

    @property
    def error(self) -> str | None:
        return "boom: secret path C:\\models"


class _CrashingClassifier(MockClassifier):
    def predict(self, image, top_k=None):
        raise RuntimeError("secret internal failure /etc/passwd")


# ---------------------------------------------------------------- idempotency


def test_idempotency_tenant_isolation(db_session):
    a, b = str(uuid.uuid4()), str(uuid.uuid4())
    kw = dict(scope="s", idem_key="same-key", ttl_hours=1)
    idem.store_cached_response(db_session, client_id=a, response=_Body(value="A"), **kw)
    idem.store_cached_response(db_session, client_id=b, response=_Body(value="B"), **kw)

    got_a = idem.get_cached_response(
        db_session, scope="s", idem_key="same-key", model=_Body, client_id=a
    )
    got_b = idem.get_cached_response(
        db_session, scope="s", idem_key="same-key", model=_Body, client_id=b
    )
    assert got_a.value == "A"
    assert got_b.value == "B"
    # A third tenant (and the anonymous tenant) never sees anyone's body
    assert (
        idem.get_cached_response(
            db_session, scope="s", idem_key="same-key", model=_Body, client_id=uuid.uuid4()
        )
        is None
    )
    assert (
        idem.get_cached_response(
            db_session, scope="s", idem_key="same-key", model=_Body, client_id=None
        )
        is None
    )


def test_idempotency_none_client_normalised_to_empty(db_session):
    idem.store_cached_response(
        db_session,
        scope="s",
        idem_key="k",
        client_id=None,
        response=_Body(value="anon"),
        ttl_hours=1,
    )
    row = db_session.query(IdempotencyRecord).one()
    assert row.client_id == ""
    assert (
        idem.get_cached_response(
            db_session, scope="s", idem_key="k", model=_Body, client_id=""
        ).value
        == "anon"
    )


def test_idempotency_foreign_tenant_collision_raises_conflict(db_session, monkeypatch):
    """Legacy (scope, idem_key) unique index: never overwrite/leak → conflict (409)."""
    owner, other = str(uuid.uuid4()), str(uuid.uuid4())
    idem.store_cached_response(
        db_session,
        scope="s",
        idem_key="k",
        client_id=owner,
        response=_Body(value="owner"),
        ttl_hours=1,
    )
    real_commit = db_session.commit
    calls = {"n": 0}

    def flaky_commit():
        calls["n"] += 1
        if calls["n"] == 1:
            raise IntegrityError("INSERT", {}, Exception("legacy unique"))
        return real_commit()

    monkeypatch.setattr(db_session, "commit", flaky_commit)
    with pytest.raises(idem.IdempotencyConflictError):
        idem.store_cached_response(
            db_session,
            scope="s",
            idem_key="k",
            client_id=other,
            response=_Body(value="other"),
            ttl_hours=1,
        )
    monkeypatch.undo()
    # Owner's body untouched
    assert (
        idem.get_cached_response(
            db_session, scope="s", idem_key="k", model=_Body, client_id=owner
        ).value
        == "owner"
    )


def test_idempotency_http_cross_tenant_isolation(client: TestClient):
    a, b = str(uuid.uuid4()), str(uuid.uuid4())

    def post(cid):
        return client.post(
            "/api/weight/logs",
            json={"client_id": cid, "weight": 70.0, "unit": "kg"},
            headers={**owner_headers(cid), "Idempotency-Key": "shared-key"},
        )

    ra, rb = post(a), post(b)
    assert ra.status_code == 201, ra.text
    assert rb.status_code == 201, rb.text
    assert ra.json()["client_id"] == a
    assert rb.json()["client_id"] == b  # never A's cached body
    assert post(a).json()["id"] == ra.json()["id"]  # same-tenant retry is cached


def test_idempotency_conflict_maps_to_409(client: TestClient, monkeypatch):
    import app.api.routes.weight as weight_routes

    def boom(*a, **k):
        raise idem.IdempotencyConflictError("x")

    monkeypatch.setattr(weight_routes, "store_cached_response", boom)
    cid = str(uuid.uuid4())
    res = client.post(
        "/api/weight/logs",
        json={"client_id": cid, "weight": 70.0, "unit": "kg"},
        headers={**owner_headers(cid), "Idempotency-Key": "k-409"},
    )
    assert res.status_code == 409
    assert "another client" in res.json()["detail"]


# ------------------------------------------------------- predict / analyze auth


def test_predict_requires_auth(client: TestClient):
    res = client.post(
        "/api/predict",
        files={"file": ("m.jpg", _jpeg(), "image/jpeg")},
        headers={"X-API-Key": "wrong"},
    )
    assert res.status_code == 401


def test_predict_generic_500_no_exception_text(client: TestClient):
    set_classifier(_CrashingClassifier())
    res = client.post("/api/predict", files={"file": ("m.jpg", _jpeg(), "image/jpeg")})
    assert res.status_code == 500
    assert "secret" not in res.text
    assert res.json()["detail"] == "Prediction failed."


def test_predict_503_does_not_leak_classifier_error(client: TestClient):
    set_classifier(_UnloadedClassifier())
    res = client.post("/api/predict", files={"file": ("m.jpg", _jpeg(), "image/jpeg")})
    assert res.status_code == 503
    assert "secret" not in res.text


def test_analyze_requires_client_id_header(client: TestClient):
    res = client.post(
        "/api/food-scans/analyze", files={"file": ("f.jpg", _jpeg(), "image/jpeg")}
    )
    assert res.status_code == 401


def test_analyze_503_when_classifier_not_loaded(client: TestClient):
    set_classifier(_UnloadedClassifier())
    res = client.post(
        "/api/food-scans/analyze",
        files={"file": ("f.jpg", _jpeg(), "image/jpeg")},
        headers={"X-Client-Id": str(uuid.uuid4())},
    )
    assert res.status_code == 503
    assert "secret" not in res.text


def test_media_upload_requires_client_id(client: TestClient):
    res = client.post(
        "/api/workouts/media",
        files={"thumbnail": ("t.jpg", _jpeg(), "image/jpeg")},
    )
    assert res.status_code == 401


# --------------------------------------------------------- health / ready / rid


def test_ready_ok(client: TestClient):
    res = client.get("/ready")
    assert res.status_code == 200, res.text
    assert res.json() == {"status": "ready"}
    assert "checks" not in res.json()
    assert "food_count" not in res.json()


def test_ready_503_when_classifier_not_loaded(client: TestClient):
    set_classifier(_UnloadedClassifier())
    res = client.get("/ready")
    assert res.status_code == 503
    assert res.json() == {"status": "not_ready"}


def test_ready_503_when_no_foods(client: TestClient, db_session):
    db_session.query(Food).delete()
    db_session.commit()
    res = client.get("/ready")
    assert res.status_code == 503
    assert res.json() == {"status": "not_ready"}
    assert "food_count" not in res.json()


def test_ready_503_when_db_ping_fails(client: TestClient, db_session, monkeypatch):
    def broken(*a, **k):
        raise RuntimeError("db down")

    monkeypatch.setattr(db_session, "execute", broken)
    res = client.get("/ready")
    assert res.status_code == 503
    assert res.json() == {"status": "not_ready"}


def test_request_id_header(client: TestClient):
    r1 = client.get("/health")
    r2 = client.get("/health")
    rid = r1.headers["X-Request-Id"]
    assert len(rid) == 32 and rid != r2.headers["X-Request-Id"]
    # Client-supplied ids are ignored (log-injection safe)
    r3 = client.get("/health", headers={"X-Request-Id": "evil\nid"})
    assert r3.headers["X-Request-Id"] != "evil\nid"


# ---------------------------------------------------------------- water atomic


def test_water_adjust_concurrent_no_lost_updates(tmp_path):
    engine = create_engine(
        f"sqlite:///{tmp_path / 'water.db'}",
        connect_args={"check_same_thread": False, "timeout": 30},
    )
    Base.metadata.create_all(bind=engine)
    Session = sessionmaker(bind=engine)
    cid = uuid.uuid4()
    day = date(2026, 10, 26)
    settings = get_settings()

    with Session() as s:
        set_intake(
            s, WaterIntakeSetRequest(client_id=cid, log_date=day, intake_ml=0), settings=settings
        )

    n = 20
    errors: list[BaseException] = []

    def worker():
        try:
            with Session() as s:
                adjust_intake(
                    s,
                    WaterAdjustRequest(client_id=cid, log_date=day, delta_servings=1),
                    settings=settings,
                )
        except BaseException as exc:  # noqa: BLE001
            errors.append(exc)

    threads = [threading.Thread(target=worker) for _ in range(n)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    assert not errors, errors

    with Session() as s:
        out = adjust_intake(
            s,
            WaterAdjustRequest(client_id=cid, log_date=day, delta_servings=0),
            settings=settings,
        )
    assert out.intake_ml == n * out.serving_ml


def test_water_adjust_clamps(db_session):
    cid = uuid.uuid4()
    day = date(2026, 10, 27)
    settings = get_settings()
    low = adjust_intake(
        db_session,
        WaterAdjustRequest(client_id=cid, log_date=day, delta_servings=-5),
        settings=settings,
    )
    assert low.intake_ml == 0
    high = adjust_intake(
        db_session,
        WaterAdjustRequest(client_id=cid, log_date=day, delta_servings=50),
        settings=settings,
    )
    assert high.intake_ml <= settings.water_max_intake_ml


# ------------------------------------------------------------ one active session


def test_one_active_sleep_session_unique_index(db_session):
    cid = str(uuid.uuid4())
    db_session.add(SleepSession(client_id=cid, status="active"))
    db_session.commit()
    db_session.add(SleepSession(client_id=cid, status="active"))
    with pytest.raises(IntegrityError):
        db_session.commit()
    db_session.rollback()
    # completed sessions are not constrained; other clients are independent
    db_session.add(SleepSession(client_id=cid, status="completed"))
    db_session.add(SleepSession(client_id=str(uuid.uuid4()), status="active"))
    db_session.commit()


def test_sleep_start_returns_existing_on_integrity_error(client: TestClient, db_session):
    cid = str(uuid.uuid4())
    first = client.post(
        "/api/sleep/sessions/start", json={"client_id": cid}, headers=owner_headers(cid)
    )
    assert first.status_code == 201
    second = client.post(
        "/api/sleep/sessions/start", json={"client_id": cid}, headers=owner_headers(cid)
    )
    assert second.json()["id"] == first.json()["id"]
    assert db_session.query(SleepSession).filter_by(client_id=cid).count() == 1


def test_one_active_workout_session_unique_index(client: TestClient, db_session):
    cid = str(uuid.uuid4())
    workout_id = client.get("/api/workouts/home").json()["pick_for_you"][0]["id"]
    db_session.add(WorkoutSession(client_id=cid, workout_id=workout_id, status="active"))
    db_session.commit()
    db_session.add(WorkoutSession(client_id=cid, workout_id=workout_id, status="active"))
    with pytest.raises(IntegrityError):
        db_session.commit()
    db_session.rollback()


# ------------------------------------------------------------------ timezone


def test_calendar_date_for_utc_default_and_tz():
    dt = datetime(2026, 11, 11, 23, 30, tzinfo=timezone.utc)
    assert calendar_date_for(dt) == date(2026, 11, 11)
    assert calendar_date_for(dt, "Not/AZone") == date(2026, 11, 11)  # falls back to UTC
    assert calendar_date_for(dt, "Asia/Karachi") == date(2026, 11, 12)  # UTC+5
    # naive == UTC
    assert calendar_date_for(datetime(2026, 1, 1, 12, 0)) == date(2026, 1, 1)


def test_water_day_defaults_to_today_in_timezone(client: TestClient):
    cid = str(uuid.uuid4())
    res = client.get(
        "/api/water/day",
        params={"client_id": cid},
        headers={**owner_headers(cid), "X-Timezone": "Asia/Karachi"},
    )
    assert res.status_code == 200, res.text
    assert res.json()["log_date"] == calendar_date_for(None, "Asia/Karachi").isoformat()
