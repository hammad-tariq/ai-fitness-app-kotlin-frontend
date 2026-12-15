"""Image prediction endpoints."""

from __future__ import annotations

import asyncio
import logging
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Depends, File, Header, HTTPException, Request, UploadFile
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.database.connection import get_db
from app.schemas.prediction import PredictionItem, PredictResponse
from app.security.api_key import require_write_auth
from app.security.rate_limit import enforce_rate_limit
from app.services.food_classifier import get_classifier
from app.services.food_search import get_food_by_classifier_label
from app.services.image_utils import validate_and_load_image

logger = logging.getLogger(__name__)
router = APIRouter(tags=["prediction"])

# CPU inference is heavy: cap concurrent predictions per worker process so a burst
# cannot exhaust CPU/RAM. (Per-process only — use a reverse proxy / queue for multi-host.)
_PREDICT_CONCURRENCY = 2
_predict_sem: asyncio.Semaphore | None = None


def _get_predict_semaphore() -> asyncio.Semaphore:
    global _predict_sem  # noqa: PLW0603
    if _predict_sem is None:
        _predict_sem = asyncio.Semaphore(_PREDICT_CONCURRENCY)
    return _predict_sem


@router.post("/api/predict", response_model=PredictResponse)
async def predict_food(
    request: Request,
    file: UploadFile = File(...),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
    authorization: Annotated[str | None, Header()] = None,
    x_client_id: Annotated[UUID | None, Header(alias="X-Client-Id")] = None,
) -> PredictResponse:
    enforce_rate_limit(
        request,
        settings,
        scope="predict",
        client_id=str(x_client_id) if x_client_id else None,
    )
    # Expensive CPU inference — same write-key gate as other mutating/expensive routes
    require_write_auth(
        x_api_key=x_api_key, authorization=authorization, settings=settings
    )
    classifier = get_classifier()
    if not classifier.is_loaded:
        logger.warning("Predict unavailable: %s", classifier.error)
        raise HTTPException(
            status_code=503,
            detail={
                "error": "model_unavailable",
                "message": "Food classifier is not available.",
            },
        )

    image = await validate_and_load_image(file, settings)

    try:
        async with _get_predict_semaphore():
            # Blocking torch inference must not run on the event loop
            results = await asyncio.to_thread(
                classifier.predict, image, top_k=settings.top_k_predictions
            )
    except Exception as exc:  # noqa: BLE001
        logger.exception("Prediction failed")
        raise HTTPException(
            status_code=500,
            detail="Prediction failed.",
        ) from exc

    predictions: list[PredictionItem] = []
    for r in results:
        food = get_food_by_classifier_label(db, r.label)
        predictions.append(
            PredictionItem(
                label=r.label,
                display_name=r.display_name,
                confidence=round(r.confidence, 4),
                food_id=food.id if food else None,
                food_name=food.name if food else None,
                matched=food is not None,
            )
        )

    return PredictResponse(
        predictions=predictions,
        model_available=True,
        model_name=settings.model_name,
    )
