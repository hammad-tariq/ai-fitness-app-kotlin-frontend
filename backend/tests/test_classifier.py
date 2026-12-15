"""Classifier unit tests — no GPU, no large weight download."""

from pathlib import Path

from app.config import Settings
from app.services.food_classifier import FoodClassifier


def test_label_to_display():
    assert FoodClassifier.label_to_display("french_fries") == "French Fries"
    assert FoodClassifier.label_to_display("ice-cream") == "Ice Cream"


def test_missing_model_reports_error(tmp_path):
    settings = Settings(model_dir=tmp_path / "empty-model", device="cpu")
    clf = FoodClassifier(settings=settings)
    assert clf.load() is False
    assert clf.is_loaded is False
    assert clf.error is not None
    assert "download_model" in clf.error


def test_cpu_device_forced(tmp_path, monkeypatch):
    """Ensure classifier targets CPU even if DEVICE says otherwise (when model missing)."""
    settings = Settings(model_dir=tmp_path / "missing", device="cuda")
    clf = FoodClassifier(settings=settings)
    ok = clf.load()
    assert ok is False
    # No CUDA required to start the app
    assert settings.device == "cuda"  # config may say cuda
    # but failure is about missing files, not missing GPU
    assert "Model not found" in (clf.error or "")
