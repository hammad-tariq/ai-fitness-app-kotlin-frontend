#!/usr/bin/env python3
"""Start the AI Food Calorie Estimator.

Usage:
  python run.py
  python run.py --reload
  python run.py --host 127.0.0.1 --port 8000
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))


def _preflight() -> None:
    from app.config import get_settings
    from app.database.connection import SessionLocal, init_db
    from app.database.entities import Food

    settings = get_settings()
    init_db()

    model_dir = Path(settings.model_dir)
    model_ok = model_dir.exists() and any(model_dir.iterdir())
    if not model_ok:
        print(
            f"[setup] Model not found at {model_dir}\n"
            "        Run: python scripts/download_model.py"
        )
    else:
        print(f"[ok] Model directory: {model_dir}")

    db = SessionLocal()
    try:
        food_count = db.query(Food).count()
    finally:
        db.close()

    if food_count == 0:
        print(
            "[setup] Nutrition database is empty.\n"
            "        Run: python scripts/import_nutrition_data.py --seed"
        )
    else:
        print(f"[ok] Nutrition database: {food_count} foods")

    print(f"[ok] Device: CPU (GPU not required)")
    print()


def main() -> int:
    from app.config import get_settings

    settings = get_settings()
    parser = argparse.ArgumentParser(description="Run AI Food Calorie Estimator")
    parser.add_argument("--host", default=settings.host, help="Bind host")
    parser.add_argument("--port", type=int, default=settings.port, help="Bind port")
    parser.add_argument(
        "--reload",
        action="store_true",
        help="Auto-reload on code changes (development)",
    )
    parser.add_argument(
        "--skip-preflight",
        action="store_true",
        help="Skip model/database startup checks",
    )
    args = parser.parse_args()

    if not args.skip_preflight:
        _preflight()

    import uvicorn

    url = f"http://127.0.0.1:{args.port}" if args.host in ("0.0.0.0", "::") else f"http://{args.host}:{args.port}"
    print(f"Starting {settings.app_name}")
    print(f"Open: {url}")
    print("Press Ctrl+C to stop.\n")

    # workers=1 keeps a single copy of the model in memory
    uvicorn.run(
        "app.main:app",
        host=args.host,
        port=args.port,
        reload=args.reload,
        workers=1 if not args.reload else None,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
