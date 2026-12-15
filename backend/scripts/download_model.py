#!/usr/bin/env python3
"""Download a Food-101 image classifier for local CPU inference.

Default model: nateraw/food (ViT fine-tuned on Food-101)
  - Hugging Face model card: https://huggingface.co/nateraw/food
  - Review the model card license before commercial use.

This script downloads weights once to MODEL_DIR. The app loads from disk
with local_files_only=True and never calls Hugging Face inference APIs.

Usage:
  python scripts/download_model.py
  python scripts/download_model.py --model nateraw/food --out data/models/food-classifier
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

# Allow running from repo root
ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))


def main() -> int:
    from app.config import get_settings

    settings = get_settings()
    parser = argparse.ArgumentParser(description="Download local food classifier weights")
    parser.add_argument("--model", default=settings.model_name, help="Hugging Face model id")
    parser.add_argument(
        "--out",
        type=Path,
        default=settings.model_dir,
        help="Local directory to store model files",
    )
    args = parser.parse_args()

    out_dir: Path = args.out
    out_dir.mkdir(parents=True, exist_ok=True)

    print(f"Downloading model '{args.model}' -> {out_dir}")
    print("This may take several minutes depending on your connection.")
    print("Device target: CPU only (no GPU required).")

    try:
        from huggingface_hub import snapshot_download
        from transformers import AutoImageProcessor, AutoModelForImageClassification
    except ImportError:
        print("Missing dependencies. Install with: pip install -r requirements.txt")
        return 1

    # Download full snapshot for offline use
    snapshot_download(
        repo_id=args.model,
        local_dir=str(out_dir),
    )

    # Verify load on CPU
    print("Verifying local load on CPU...")
    processor = AutoImageProcessor.from_pretrained(str(out_dir), local_files_only=True)
    model = AutoModelForImageClassification.from_pretrained(
        str(out_dir), local_files_only=True
    )
    model.to("cpu")
    model.eval()
    n_labels = len(getattr(model.config, "id2label", {}) or {})
    print(f"OK: model ready ({n_labels} labels). Processor: {type(processor).__name__}")
    print(f"Stored at: {out_dir.resolve()}")
    print("License reminder: check the Hugging Face model card before commercial use.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
