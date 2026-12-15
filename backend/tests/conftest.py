"""Shared pytest fixtures — uses in-memory SQLite and a mocked classifier."""

from __future__ import annotations

import io
import sys
from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from PIL import Image
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

from app.config import get_settings  # noqa: E402
from app.database.entities import Base, Food, FoodSource, Nutrient  # noqa: E402
from app.services.food_classifier import (  # noqa: E402
    ClassificationResult,
    FoodClassifier,
    set_classifier,
)

TEST_API_KEY = "test-api-key-for-pytest"


class MockClassifier(FoodClassifier):
    def __init__(self) -> None:
        self.settings = None  # type: ignore
        self._loaded = True
        self._error = None
        self._model = object()
        self._processor = object()

    @property
    def is_loaded(self) -> bool:
        return True

    @property
    def error(self) -> str | None:
        return None

    @property
    def model_path(self):
        return Path("mock-model")

    def load(self) -> bool:
        self._loaded = True
        return True

    def predict(self, image, top_k=None):
        return [
            ClassificationResult("pizza", "Pizza", 0.91),
            ClassificationResult("hamburger", "Hamburger", 0.05),
            ClassificationResult("french_fries", "French Fries", 0.02),
        ]


@pytest.fixture()
def db_session():
    engine = create_engine(
        "sqlite://",
        connect_args={"check_same_thread": False},
        poolclass=StaticPool,
    )
    Base.metadata.create_all(bind=engine)
    Session = sessionmaker(bind=engine)
    session = Session()

    source = FoodSource(
        name="Test Source",
        description="Fixture data",
        license_note="test",
    )
    session.add(source)
    session.flush()

    pizza = Food(
        name="Pizza",
        search_name="pizza",
        category="pizza",
        classifier_label="pizza",
        external_id="test-pizza",
        source_id=source.id,
        is_approximate=True,
        notes="Test pizza",
    )
    pizza.nutrients = [
        Nutrient(nutrient_name="calories", amount_per_100g=200.0, unit="kcal"),
        Nutrient(nutrient_name="protein", amount_per_100g=10.0, unit="g"),
        Nutrient(nutrient_name="carbohydrates", amount_per_100g=30.0, unit="g"),
        Nutrient(nutrient_name="fat", amount_per_100g=8.0, unit="g"),
        Nutrient(nutrient_name="fiber", amount_per_100g=2.0, unit="g"),
    ]

    banana = Food(
        name="Banana, raw",
        search_name="banana, raw",
        category="fruit",
        classifier_label=None,
        external_id="test-banana",
        source_id=source.id,
        is_approximate=False,
    )
    banana.nutrients = [
        Nutrient(nutrient_name="calories", amount_per_100g=89.0, unit="kcal"),
        Nutrient(nutrient_name="protein", amount_per_100g=1.1, unit="g"),
        Nutrient(nutrient_name="carbohydrates", amount_per_100g=23.0, unit="g"),
        Nutrient(nutrient_name="fat", amount_per_100g=0.3, unit="g"),
        Nutrient(nutrient_name="fiber", amount_per_100g=2.6, unit="g"),
        Nutrient(nutrient_name="sugar", amount_per_100g=12.0, unit="g"),
    ]

    session.add_all([pizza, banana])
    session.commit()

    yield session
    session.close()


@pytest.fixture()
def auth_headers() -> dict[str, str]:
    return {"X-API-Key": TEST_API_KEY}


def owner_headers(client_id) -> dict[str, str]:
    """API key + matching X-Client-Id for private owned routes."""
    return {"X-API-Key": TEST_API_KEY, "X-Client-Id": str(client_id)}


@pytest.fixture()
def client(db_session, monkeypatch, tmp_path, auth_headers):
    import app.database.connection as conn
    import app.main as main_mod

    monkeypatch.setenv("API_KEY", TEST_API_KEY)
    monkeypatch.setenv("REQUIRE_WRITE_AUTH", "true")
    monkeypatch.setenv("ALLOW_CLIENT_OWNERSHIP", "true")
    monkeypatch.setenv("MODEL_DIR", str(tmp_path / "model"))
    monkeypatch.setenv("UPLOAD_DIR", str(tmp_path / "uploads"))
    monkeypatch.setenv("ENABLE_HISTORY", "true")
    monkeypatch.setenv("S3_DELETE_ORPHANS", "false")
    get_settings.cache_clear()

    def _override_get_db():
        try:
            yield db_session
        finally:
            pass

    set_classifier(MockClassifier())

    main_mod.app.dependency_overrides[conn.get_db] = _override_get_db
    main_mod.app.state.startup_status = {
        "model_loaded": True,
        "model_error": None,
        "food_count": 2,
    }

    with TestClient(main_mod.app) as c:
        c.headers.update(auth_headers)
        yield c

    main_mod.app.dependency_overrides.clear()
    set_classifier(None)
    get_settings.cache_clear()


@pytest.fixture()
def sample_jpeg_bytes() -> bytes:
    img = Image.new("RGB", (64, 64), color=(200, 80, 40))
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    return buf.getvalue()
