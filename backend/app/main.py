"""FastAPI application entry point."""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import Depends, FastAPI, Request, Response
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from fastapi.templating import Jinja2Templates
from slowapi import _rate_limit_exceeded_handler
from slowapi.errors import RateLimitExceeded
from slowapi.middleware import SlowAPIMiddleware
from sqlalchemy import text
from sqlalchemy.orm import Session

from app import __version__
from app.api.routes import (
    admin_catalog,
    ai_coach,
    assessments,
    food_scans,
    foods,
    meal_plans,
    nutrition,
    prediction,
    sleep,
    water,
    weight,
    workout_catalog,
    workouts,
)
from app.config import get_settings
from app.database.connection import SessionLocal, get_db, init_db
from app.database.entities import Food
from app.middleware.body_size import BodySizeLimitMiddleware
from app.middleware.request_id import (
    LOG_FORMAT,
    REQUEST_ID_HEADER,
    RequestIdMiddleware,
    install_log_record_factory,
)
from app.rate_limit import limiter
from app.schemas.prediction import HealthResponse
from app.services.food_classifier import get_classifier
from app.services.idempotency import IdempotencyConflictError

install_log_record_factory()
logging.basicConfig(
    level=logging.INFO,
    format=LOG_FORMAT,
)
logger = logging.getLogger(__name__)

settings = get_settings()
BASE_DIR = Path(__file__).resolve().parent


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings.upload_dir.mkdir(parents=True, exist_ok=True)
    Path(settings.model_dir).mkdir(parents=True, exist_ok=True)
    Path(settings.usda_data_dir).mkdir(parents=True, exist_ok=True)

    init_db()
    logger.info("Database initialized (%s).", "sqlite" if settings.is_sqlite else "postgres")

    # Seed catalogs once at startup (avoid COUNT-on-every-request tax)
    try:
        from app.database.connection import SessionLocal as _SessionLocal
        from app.services.meal_plan_service import ensure_builtin_recipes
        from app.services.workout_catalog_service import ensure_workout_catalog

        _seed_db = _SessionLocal()
        try:
            ensure_builtin_recipes(_seed_db)
            ensure_workout_catalog(_seed_db)
            logger.info("Builtin recipe + workout catalogs ensured.")
        finally:
            _seed_db.close()
    except Exception:  # noqa: BLE001
        logger.exception("Catalog seed at startup failed (will retry on first request).")

    if settings.require_write_auth and (
        not settings.api_key or settings.is_placeholder_secret(settings.api_key)
    ):
        logger.warning(
            "REQUIRE_WRITE_AUTH=true but API_KEY is missing/placeholder — "
            "mutating routes will return 503 until API_KEY is set."
        )
    admin = (settings.admin_api_key or "").strip()
    app_key = (settings.api_key or "").strip()
    if admin and not settings.is_placeholder_secret(admin):
        if app_key and admin == app_key:
            logger.error(
                "ADMIN_API_KEY must differ from API_KEY — admin ownership bypass is disabled."
            )
        else:
            logger.info("ADMIN_API_KEY configured (server-only ownership bypass).")
    else:
        logger.info(
            "ADMIN_API_KEY not set — private data requires matching X-Client-Id "
            "(shared API_KEY alone cannot IDOR)."
        )

    if settings.is_production and settings.cors_origin_list == ["*"]:
        logger.warning(
            "CORS_ORIGINS=* in production — set explicit origins for browser clients."
        )
    if settings.workers > 1:
        logger.warning(
            "WORKERS=%s — in-memory rate limits are per-process (effective limit × workers). "
            "Keep WORKERS=1 or put Redis/Nginx limits in front for production scale.",
            settings.workers,
        )

    classifier = get_classifier()
    loaded = classifier.load()
    if loaded:
        logger.info("Food classifier ready (CPU).")
    else:
        logger.warning("Food classifier NOT loaded: %s", classifier.error)

    # EXISTS check only — full COUNT(*) on ~2M USDA rows blocks startup for minutes
    foods_present = False
    try:
        db = SessionLocal()
        try:
            foods_present = db.query(Food.id).limit(1).first() is not None
        finally:
            db.close()
    except Exception as exc:  # noqa: BLE001
        logger.warning("Could not check foods table: %s", exc)

    if not foods_present:
        logger.warning(
            "Nutrition database is empty. Run: python scripts/import_nutrition_data.py --seed"
        )
    else:
        logger.info("Nutrition database has foods loaded.")

    app.state.startup_status = {
        "model_loaded": loaded,
        "model_error": classifier.error,
        "food_count": 1 if foods_present else 0,
    }
    yield
    from app.services.openai_client import close_client  # noqa: PLC0415

    await close_client()
    logger.info("Shutting down.")


app = FastAPI(
    title=settings.app_name,
    version=__version__,
    lifespan=lifespan,
)
app.state.limiter = limiter
app.add_exception_handler(RateLimitExceeded, _rate_limit_exceeded_handler)

# Order: last added = outermost. Body limit should reject early.
app.add_middleware(SlowAPIMiddleware)
app.add_middleware(BodySizeLimitMiddleware)
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origin_list,
    allow_credentials=settings.cors_allow_credentials,
    allow_methods=["*"],
    allow_headers=["*"],
    expose_headers=[REQUEST_ID_HEADER],
)
# Outermost: every response (incl. 413 / CORS preflight) carries X-Request-Id
app.add_middleware(RequestIdMiddleware)

app.include_router(prediction.router)
app.include_router(foods.router)
app.include_router(nutrition.router)
app.include_router(assessments.router)
app.include_router(workouts.router)
app.include_router(workout_catalog.router)
app.include_router(admin_catalog.router)
app.include_router(weight.router)
app.include_router(sleep.router)
app.include_router(food_scans.router)
app.include_router(meal_plans.router)
app.include_router(water.router)
app.include_router(ai_coach.router)

app.mount("/static", StaticFiles(directory=str(BASE_DIR / "static")), name="static")
templates = Jinja2Templates(directory=str(BASE_DIR / "templates"))


@app.get("/", response_class=HTMLResponse)
@limiter.limit(settings.rate_limit)
async def home(request: Request):
    status = getattr(app.state, "startup_status", {})
    return templates.TemplateResponse(
        request,
        "index.html",
        {
            "app_name": settings.app_name,
            "model_loaded": status.get("model_loaded", False),
            "model_error": status.get("model_error"),
            "food_count": status.get("food_count", 0),
            "max_mb": settings.max_image_size_mb,
        },
    )


@app.get("/admin", response_class=HTMLResponse)
@limiter.limit(settings.rate_limit)
async def admin_console(request: Request):
    """Admin UI for creating workouts via existing APIs (ADMIN_API_KEY in browser)."""
    return templates.TemplateResponse(
        request,
        "admin.html",
        {"app_name": settings.app_name},
    )


def _foods_present(db: Session) -> bool:
    """Fast presence check — avoid COUNT(*) on multi-million USDA rows."""
    return db.query(Food.id).limit(1).first() is not None


@app.get("/health", response_model=HealthResponse)
def health(db: Session = Depends(get_db)) -> HealthResponse:
    """Public liveness probe — returns only status (no model/DB inventory leakage).

    Internally still verifies DB + model + foods; details stay server-side in logs.
    Use GET /ready for strict readiness (503 when not ready).
    """
    classifier = get_classifier()
    db_ok = True
    foods_present = False
    try:
        db.execute(text("SELECT 1"))
        foods_present = _foods_present(db)
    except Exception:  # noqa: BLE001
        logger.exception("Health DB check failed")
        db_ok = False
    ok = db_ok and classifier.is_loaded and foods_present
    if not ok:
        logger.warning(
            "Health degraded (db_ok=%s model_loaded=%s foods_present=%s model_error=%s)",
            db_ok,
            classifier.is_loaded,
            foods_present,
            classifier.error,
        )
    return HealthResponse(status="ok" if ok else "degraded")


@app.get("/ready", response_model=HealthResponse)
def ready(response: Response, db: Session = Depends(get_db)) -> HealthResponse:
    """Public readiness probe — status only; 503 when not ready (no check details)."""
    classifier = get_classifier()
    db_ok = False
    foods_present = False
    try:
        db.execute(text("SELECT 1"))
        db_ok = True
        foods_present = _foods_present(db)
    except Exception:  # noqa: BLE001
        logger.exception("Readiness DB check failed")
    is_ready = db_ok and bool(classifier.is_loaded) and foods_present
    if not is_ready:
        response.status_code = 503
        logger.warning(
            "Readiness failed (database=%s model_loaded=%s foods_present=%s)",
            db_ok,
            bool(classifier.is_loaded),
            foods_present,
        )
    return HealthResponse(status="ready" if is_ready else "not_ready")


@app.exception_handler(IdempotencyConflictError)
async def idempotency_conflict_handler(request: Request, exc: IdempotencyConflictError):
    return JSONResponse(
        status_code=409,
        content={"detail": "Idempotency-Key is already in use by another client."},
        headers=_request_id_headers(request),
    )


def _request_id_headers(request: Request) -> dict[str, str]:
    rid = getattr(request.state, "request_id", None)
    return {REQUEST_ID_HEADER: rid} if rid else {}


@app.exception_handler(Exception)
async def unhandled_exception_handler(request: Request, exc: Exception):
    logger.exception("Unhandled error on %s", request.url.path)
    return JSONResponse(
        status_code=500,
        content={"detail": "Internal server error."},
        headers=_request_id_headers(request),
    )
