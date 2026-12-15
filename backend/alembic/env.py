"""Alembic migration environment — builds URL from Settings DB_* keys."""

from __future__ import annotations

import os
from logging.config import fileConfig

from alembic import context
from sqlalchemy import engine_from_config, pool

from app.config import get_settings
from app.database.entities import Base

# Import all entity modules so metadata is complete
import app.database.entities  # noqa: F401

config = context.config

# When migrations run from the app (init_db), skip alembic.ini fileConfig —
# it sets root to WARNING and (by default) disable_existing_loggers=True, which
# silences uvicorn access/error logs and app.* loggers after startup.
# CLI `alembic upgrade` still configures logging; never wipe existing loggers.
if config.config_file_name is not None and os.environ.get("ALEMBIC_SKIP_LOG_CONFIG") != "1":
    fileConfig(config.config_file_name, disable_existing_loggers=False)

target_metadata = Base.metadata

settings = get_settings()
# ConfigParser treats % as interpolation — escape URL-encoded chars (e.g. @ → %40)
config.set_main_option(
    "sqlalchemy.url",
    settings.sqlalchemy_database_url.replace("%", "%%"),
)


def run_migrations_offline() -> None:
    url = config.get_main_option("sqlalchemy.url")
    context.configure(
        url=url,
        target_metadata=target_metadata,
        literal_binds=True,
        dialect_opts={"paramstyle": "named"},
        compare_type=True,
        compare_server_default=True,
    )

    with context.begin_transaction():
        context.run_migrations()


def run_migrations_online() -> None:
    connectable = engine_from_config(
        config.get_section(config.config_ini_section, {}),
        prefix="sqlalchemy.",
        poolclass=pool.NullPool,
    )

    with connectable.connect() as connection:
        context.configure(
            connection=connection,
            target_metadata=target_metadata,
            compare_type=True,
            compare_server_default=True,
        )

        with context.begin_transaction():
            context.run_migrations()


if context.is_offline_mode():
    run_migrations_offline()
else:
    run_migrations_online()
