"""SQLAlchemy engine and session management (PostgreSQL via Alembic; SQLite for tests)."""

from __future__ import annotations

import logging
from collections.abc import Generator
from pathlib import Path

from sqlalchemy import create_engine, event, text
from sqlalchemy.orm import Session, sessionmaker

from app.config import get_settings

logger = logging.getLogger(__name__)
settings = get_settings()

connect_args: dict = {}
engine_kwargs: dict = {
    "pool_pre_ping": True,
}

_db_url = settings.sqlalchemy_database_url

if settings.is_sqlite:
    db_path = _db_url.replace("sqlite:///", "")
    if db_path and db_path != ":memory:" and not db_path.startswith("/"):
        # relative file path
        Path(db_path).parent.mkdir(parents=True, exist_ok=True)
    connect_args = {"check_same_thread": False}
    engine_kwargs["connect_args"] = connect_args
else:
    engine_kwargs.update(
        {
            "pool_size": settings.db_pool_size,
            "max_overflow": settings.db_max_overflow,
            "pool_recycle": settings.db_pool_recycle_seconds,
        }
    )

engine = create_engine(_db_url, **engine_kwargs)

if settings.is_sqlite:

    @event.listens_for(engine, "connect")
    def _set_sqlite_pragma(dbapi_connection, connection_record):  # noqa: ARG001
        cursor = dbapi_connection.cursor()
        cursor.execute("PRAGMA foreign_keys=ON")
        cursor.execute("PRAGMA journal_mode=WAL")
        cursor.execute("PRAGMA synchronous=NORMAL")
        cursor.execute(f"PRAGMA busy_timeout={int(settings.db_sqlite_busy_timeout_ms)}")
        cursor.close()


SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)


def get_db() -> Generator[Session, None, None]:
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def run_alembic_upgrade() -> None:
    """Apply Alembic migrations to head (PostgreSQL / managed DBs)."""
    import os  # noqa: PLC0415

    from alembic import command  # noqa: PLC0415
    from alembic.config import Config  # noqa: PLC0415

    root = Path(__file__).resolve().parents[2]
    cfg = Config(str(root / "alembic.ini"))
    # ConfigParser treats % as interpolation — escape URL-encoded chars (e.g. @ → %40)
    cfg.set_main_option(
        "sqlalchemy.url",
        settings.sqlalchemy_database_url.replace("%", "%%"),
    )
    # Prevent alembic/env.py fileConfig from muting uvicorn/app loggers
    prev = os.environ.get("ALEMBIC_SKIP_LOG_CONFIG")
    os.environ["ALEMBIC_SKIP_LOG_CONFIG"] = "1"
    try:
        command.upgrade(cfg, "head")
    finally:
        if prev is None:
            os.environ.pop("ALEMBIC_SKIP_LOG_CONFIG", None)
        else:
            os.environ["ALEMBIC_SKIP_LOG_CONFIG"] = prev
    logger.info("Alembic migrations applied (head).")


def init_db() -> None:
    """Initialize schema: Alembic for Postgres; create_all for SQLite (tests/dev)."""
    from app.database.entities import Base  # noqa: PLC0415

    if settings.is_sqlite:
        Base.metadata.create_all(bind=engine)
        logger.info("SQLite schema ensured via create_all.")
        return

    try:
        run_alembic_upgrade()
    except Exception:
        logger.exception(
            "Alembic upgrade failed — falling back to create_all. "
            "Run: alembic upgrade head"
        )
        Base.metadata.create_all(bind=engine)


def ping_db() -> bool:
    """Return True if the database accepts a simple query."""
    try:
        with engine.connect() as conn:
            conn.execute(text("SELECT 1"))
        return True
    except Exception:
        logger.exception("Database ping failed")
        return False
