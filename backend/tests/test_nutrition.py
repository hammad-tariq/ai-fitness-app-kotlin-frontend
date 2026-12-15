"""Unit tests for nutrition scaling and missing values."""

from app.services.nutrition_service import scale_nutrient
from app.services.portion_estimation import estimate_portion_from_image


def test_scale_nutrient_basic():
    assert scale_nutrient(200.0, 250.0) == 500.0


def test_scale_nutrient_missing_is_none():
    assert scale_nutrient(None, 250.0) is None


def test_scale_nutrient_zero_is_zero():
    assert scale_nutrient(0.0, 100.0) == 0.0


def test_portion_module_does_not_invent_weight():
    result = estimate_portion_from_image()
    assert result.estimated_grams is None
    assert "manual" in result.disclaimer.lower() or "experimental" in result.disclaimer.lower()
