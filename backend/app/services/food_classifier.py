"""Local CPU food image classifier using Hugging Face Transformers.

Default model: nateraw/food (ViT fine-tuned on Food-101).
License: check model card on Hugging Face before commercial use.
Weights are loaded from local disk after `scripts/download_model.py`.
"""

from __future__ import annotations

import logging
import threading
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from PIL import Image

from app.config import Settings, get_settings

logger = logging.getLogger(__name__)


@dataclass
class ClassificationResult:
    label: str
    display_name: str
    confidence: float


class FoodClassifier:
    """Thread-safe singleton-style classifier loaded once at startup."""

    def __init__(self, settings: Settings | None = None) -> None:
        self.settings = settings or get_settings()
        self._model: Any = None
        self._processor: Any = None
        self._id2label: dict[int, str] = {}
        self._loaded = False
        self._error: str | None = None
        self._lock = threading.Lock()

    @property
    def is_loaded(self) -> bool:
        return self._loaded

    @property
    def error(self) -> str | None:
        return self._error

    @property
    def model_path(self) -> Path:
        return Path(self.settings.model_dir)

    def load(self) -> bool:
        """Load model from local disk. Returns True on success."""
        with self._lock:
            if self._loaded:
                return True

            model_dir = self.model_path
            if not model_dir.exists() or not any(model_dir.iterdir()):
                self._error = (
                    f"Model not found at {model_dir}. "
                    "Run: python scripts/download_model.py"
                )
                logger.error(self._error)
                return False

            try:
                import torch
                from transformers import AutoImageProcessor, AutoModelForImageClassification

                # Force CPU — never require CUDA
                device = "cpu"
                if self.settings.device.lower() != "cpu":
                    logger.warning(
                        "DEVICE=%s requested but this app is configured for CPU-only; using cpu.",
                        self.settings.device,
                    )

                logger.info("Loading food classifier from %s (device=%s)", model_dir, device)
                self._processor = AutoImageProcessor.from_pretrained(
                    str(model_dir), local_files_only=True
                )
                self._model = AutoModelForImageClassification.from_pretrained(
                    str(model_dir), local_files_only=True
                )
                self._model.to(device)
                self._model.eval()

                config = self._model.config
                self._id2label = {
                    int(k): str(v) for k, v in getattr(config, "id2label", {}).items()
                }
                if not self._id2label:
                    self._error = "Model config missing id2label mapping."
                    logger.error(self._error)
                    return False

                self._torch = torch
                self._device = device
                self._loaded = True
                self._error = None
                logger.info(
                    "Food classifier loaded (%d labels).", len(self._id2label)
                )
                return True
            except Exception as exc:  # noqa: BLE001
                self._error = f"Failed to load model: {exc}"
                logger.exception("Model load failed")
                self._loaded = False
                return False

    @staticmethod
    def label_to_display(label: str) -> str:
        return label.replace("_", " ").replace("-", " ").title()

    def predict(self, image: Image.Image, top_k: int | None = None) -> list[ClassificationResult]:
        if not self._loaded or self._model is None or self._processor is None:
            raise RuntimeError(
                self._error
                or "Food classifier is not loaded. Run scripts/download_model.py first."
            )

        top_k = top_k or self.settings.top_k_predictions
        torch = self._torch

        # Ensure RGB
        if image.mode != "RGB":
            image = image.convert("RGB")

        inputs = self._processor(images=image, return_tensors="pt")
        inputs = {k: v.to(self._device) for k, v in inputs.items()}

        with torch.inference_mode():
            outputs = self._model(**inputs)
            logits = outputs.logits
            probs = torch.nn.functional.softmax(logits, dim=-1)[0]
            values, indices = torch.topk(probs, k=min(top_k, probs.shape[-1]))

        results: list[ClassificationResult] = []
        for score, idx in zip(values.tolist(), indices.tolist()):
            label = self._id2label.get(int(idx), str(idx))
            results.append(
                ClassificationResult(
                    label=label,
                    display_name=self.label_to_display(label),
                    confidence=float(score),
                )
            )
        return results


# Module-level instance reused across requests
_classifier: FoodClassifier | None = None
_classifier_lock = threading.Lock()


def get_classifier() -> FoodClassifier:
    global _classifier
    if _classifier is None:
        with _classifier_lock:
            if _classifier is None:
                _classifier = FoodClassifier()
    return _classifier


def set_classifier(classifier: FoodClassifier | None) -> None:
    """Used by tests to inject a mock classifier."""
    global _classifier
    _classifier = classifier
