#!/usr/bin/env python3
"""Import nutrition data into the local database.

Modes:
  --seed              Download FoodData Central zip from USDA (if needed), unzip, and import.
                      Reuses a local FoodData_Central_* folder / zip when present.
                      Falls back to seed_foods.json only if USDA/local CSVs are unavailable.
  --from-json PATH    Import a JSON file with the same schema as seed_foods.json
  --from-usda-csv DIR Import USDA FoodData Central CSVs (optional DIR; auto-detects if omitted)
  --force-download    Force re-download of the FoodData zip from USDA, unzip, then import
  --download-usda     Attempt download via USDA API (requires USDA_API_KEY)

USDA FoodData Central:
  - Public dataset: https://fdc.nal.usda.gov/download-datasets.html
  - Full CSV archive:
    https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_csv_2026-10-29.zip
  - US government works are generally public domain

JSON schema example:
{
  "source": {"name": "...", "description": "...", "url": "...", "license_note": "..."},
  "foods": [
    {
      "name": "Pizza",
      "classifier_label": "pizza",
      "category": "pizza",
      "is_approximate": true,
      "notes": "...",
      "external_id": "optional",
      "nutrients": [
        {"name": "calories", "amount_per_100g": 266, "unit": "kcal"},
        {"name": "protein", "amount_per_100g": 11, "unit": "g"}
      ]
    }
  ]
}
"""

from __future__ import annotations

import argparse
import csv
import json
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))

FOOD_BATCH = 2000
NUTRIENT_BATCH = 5000

# Official USDA FoodData Central full CSV archive (public, no API key)
FOODDATA_ZIP_NAME = "FoodData_Central_csv_2026-10-29.zip"
FOODDATA_ZIP_URL = (
    f"https://fdc.nal.usda.gov/fdc-datasets/{FOODDATA_ZIP_NAME}"
)
DOWNLOAD_CHUNK_BYTES = 1024 * 1024  # 1 MiB


def _normalize_search(name: str) -> str:
    return name.strip().lower()


def upsert_source(db, source_meta: dict):
    from app.database.entities import FoodSource

    name = source_meta.get("name") or "Imported source"
    source = db.query(FoodSource).filter(FoodSource.name == name).first()
    if source is None:
        source = FoodSource(
            name=name,
            description=source_meta.get("description"),
            url=source_meta.get("url"),
            license_note=source_meta.get("license_note"),
        )
        db.add(source)
        db.flush()
    else:
        source.description = source_meta.get("description") or source.description
        source.url = source_meta.get("url") or source.url
        source.license_note = source_meta.get("license_note") or source.license_note
    return source


def import_json(db, path: Path, replace: bool = False) -> int:
    from app.database.entities import Food, Nutrient

    payload = json.loads(path.read_text(encoding="utf-8"))
    source = upsert_source(db, payload.get("source") or {})
    foods = payload.get("foods") or []
    count = 0

    for item in foods:
        name = item["name"]
        external_id = item.get("external_id")
        food = None
        if external_id:
            food = (
                db.query(Food)
                .filter(Food.source_id == source.id, Food.external_id == external_id)
                .first()
            )
        if food is None and item.get("classifier_label"):
            food = (
                db.query(Food)
                .filter(Food.classifier_label == item["classifier_label"])
                .first()
            )

        if food is None:
            food = Food(
                name=name,
                search_name=_normalize_search(name),
                description=item.get("description"),
                category=item.get("category"),
                external_id=external_id,
                classifier_label=item.get("classifier_label"),
                source_id=source.id,
                is_approximate=bool(item.get("is_approximate", False)),
                notes=item.get("notes"),
            )
            db.add(food)
            db.flush()
        else:
            food.name = name
            food.search_name = _normalize_search(name)
            food.description = item.get("description")
            food.category = item.get("category")
            food.classifier_label = item.get("classifier_label") or food.classifier_label
            food.is_approximate = bool(item.get("is_approximate", food.is_approximate))
            food.notes = item.get("notes")
            food.source_id = source.id
            if replace:
                food.nutrients.clear()
                db.flush()

        existing = {n.nutrient_name.lower(): n for n in food.nutrients}
        for n in item.get("nutrients") or []:
            nname = n["name"]
            amount = n.get("amount_per_100g")
            unit = n.get("unit") or ("kcal" if nname.lower() == "calories" else "g")
            key = nname.lower()
            if key in existing:
                existing[key].amount_per_100g = amount
                existing[key].unit = unit
                existing[key].source_label = n.get("source_label")
            else:
                food.nutrients.append(
                    Nutrient(
                        nutrient_name=nname,
                        amount_per_100g=amount,
                        unit=unit,
                        source_label=n.get("source_label"),
                    )
                )
        count += 1

    db.commit()
    return count


def _find(directory: Path, names: list[str]) -> Path | None:
    for name in names:
        p = directory / name
        if p.exists():
            return p
        matches = list(directory.rglob(name))
        if matches:
            return matches[0]
    return None


def find_fooddata_csv_dir(explicit: Path | None = None) -> Path | None:
    """Locate a FoodData Central CSV export under the project (or an explicit path)."""
    candidates: list[Path] = []
    if explicit is not None:
        candidates.append(explicit)
    candidates.extend(sorted(ROOT.glob("FoodData_Central*")))
    candidates.extend(sorted((ROOT / "data").glob("FoodData_Central*")))
    candidates.extend(sorted((ROOT / "data" / "nutrition").glob("FoodData_Central*")))

    seen: set[Path] = set()
    for cand in candidates:
        try:
            resolved = cand.resolve()
        except OSError:
            continue
        if resolved in seen or not cand.exists():
            continue
        seen.add(resolved)
        if cand.is_file() and cand.name.lower() == "food.csv":
            return cand.parent
        if cand.is_dir() and _find(cand, ["food.csv"]):
            return cand
    return None


def _fooddata_cache_dir(settings) -> Path:
    base = Path(settings.usda_data_dir)
    base.mkdir(parents=True, exist_ok=True)
    return base


def _fooddata_zip_path(settings) -> Path:
    return _fooddata_cache_dir(settings) / FOODDATA_ZIP_NAME


def _fooddata_extract_dir(settings) -> Path:
    return _fooddata_cache_dir(settings) / Path(FOODDATA_ZIP_NAME).stem


def download_fooddata_zip_from_usda(
    settings,
    *,
    force: bool = False,
    url: str | None = None,
) -> Path:
    """Download the full FoodData Central CSV zip directly from USDA (public URL)."""
    import httpx

    dest = _fooddata_zip_path(settings)
    download_url = (url or FOODDATA_ZIP_URL).strip()

    if dest.exists() and dest.stat().st_size > 0 and not force:
        print(f"Using existing zip: {dest}")
        return dest

    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_suffix(dest.suffix + ".partial")
    if tmp.exists():
        tmp.unlink()

    print(f"Downloading {download_url}")
    print(f"  -> {dest}")
    transferred = 0
    last_mb = -50
    timeout = httpx.Timeout(connect=60.0, read=300.0, write=60.0, pool=60.0)
    with httpx.stream(
        "GET",
        download_url,
        follow_redirects=True,
        timeout=timeout,
    ) as resp:
        resp.raise_for_status()
        total_header = resp.headers.get("Content-Length")
        total_mb = (int(total_header) / (1024 * 1024)) if total_header else None
        with tmp.open("wb") as out:
            for chunk in resp.iter_bytes(DOWNLOAD_CHUNK_BYTES):
                if not chunk:
                    continue
                out.write(chunk)
                transferred += len(chunk)
                mb = transferred / (1024 * 1024)
                if int(mb) >= last_mb + 50:
                    last_mb = int(mb)
                    if total_mb:
                        print(f"  downloaded {mb:,.0f} / {total_mb:,.0f} MB...")
                    else:
                        print(f"  downloaded {mb:,.0f} MB...")

    tmp.replace(dest)
    size_mb = dest.stat().st_size / (1024 * 1024)
    print(f"Download complete ({size_mb:,.1f} MB): {dest}")
    return dest


def unzip_fooddata_zip(zip_path: Path, extract_dir: Path, *, force: bool = False) -> Path:
    """Unzip FoodData Central archive; reuse extract dir when CSVs already present."""
    existing = find_fooddata_csv_dir(extract_dir)
    if existing is not None and not force:
        print(f"Using existing extracted CSVs: {existing}")
        return existing

    if not zip_path.exists():
        raise FileNotFoundError(f"Zip not found: {zip_path}")

    extract_dir.mkdir(parents=True, exist_ok=True)
    print(f"Unzipping {zip_path.name} -> {extract_dir}")
    with zipfile.ZipFile(zip_path, "r") as zf:
        zf.extractall(extract_dir)

    found = find_fooddata_csv_dir(extract_dir)
    if found is None:
        raise FileNotFoundError(
            f"Unzipped {zip_path} but food.csv was not found under {extract_dir}"
        )
    print(f"Extracted CSVs at: {found}")
    return found


def ensure_fooddata_csvs(
    settings,
    *,
    force_download: bool = False,
    url: str | None = None,
) -> Path:
    """Resolve FoodData CSVs: local folder, local zip, or download from USDA then unzip."""
    if not force_download:
        local = find_fooddata_csv_dir()
        if local is not None:
            print(f"Using local FoodData CSVs: {local}")
            return local

        extract_dir = _fooddata_extract_dir(settings)
        local = find_fooddata_csv_dir(extract_dir)
        if local is not None:
            print(f"Using cached FoodData CSVs: {local}")
            return local

        zip_path = _fooddata_zip_path(settings)
        if zip_path.exists() and zip_path.stat().st_size > 0:
            return unzip_fooddata_zip(zip_path, extract_dir)

    zip_path = download_fooddata_zip_from_usda(
        settings, force=force_download, url=url
    )
    return unzip_fooddata_zip(
        zip_path, _fooddata_extract_dir(settings), force=force_download
    )


def import_usda_csv(db, directory: Path | None = None) -> int:
    """Import USDA FoodData Central CSV export (full dataset).

    Expects files (names may vary by release; nested folders are OK):
      - food.csv with columns: fdc_id, description, ...
      - food_nutrient.csv with columns: fdc_id, nutrient_id, amount
      - nutrient.csv with columns: id, name, unit_name

    Nutrient amounts in FDC are typically per 100g for foundation/SR legacy foods.
    Imports every food that has at least one mapped macro nutrient (no row cap).
    """
    from app.database.entities import Food, Nutrient

    directory = find_fooddata_csv_dir(directory)
    if directory is None:
        raise FileNotFoundError(
            "Could not find FoodData Central CSVs. Place a FoodData_Central_* folder "
            "under the project root (with food.csv / nutrient.csv / food_nutrient.csv), "
            "or pass --from-usda-csv DIR. Download from "
            "https://fdc.nal.usda.gov/download-datasets.html"
        )

    food_csv = _find(directory, ["food.csv"])
    nutrient_csv = _find(directory, ["nutrient.csv"])
    food_nutrient_csv = _find(directory, ["food_nutrient.csv"])
    if not food_csv or not nutrient_csv or not food_nutrient_csv:
        raise FileNotFoundError(
            f"Expected food.csv, nutrient.csv, and food_nutrient.csv under {directory}. "
            "Download from https://fdc.nal.usda.gov/download-datasets.html"
        )

    print(f"Using USDA CSV directory: {directory}")
    print(f"  food.csv           -> {food_csv}")
    print(f"  nutrient.csv       -> {nutrient_csv}")
    print(f"  food_nutrient.csv  -> {food_nutrient_csv}")

    source = upsert_source(
        db,
        {
            "name": "USDA FoodData Central",
            "description": "Imported from USDA FDC CSV export",
            "url": "https://fdc.nal.usda.gov/",
            "license_note": "US government work; generally public domain",
        },
    )
    db.commit()

    nutrients_meta: dict[str, tuple[str, str]] = {}
    with nutrient_csv.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        for row in reader:
            nid = row.get("id") or row.get("nutrient_id")
            name = (row.get("name") or "").lower().strip()
            unit = row.get("unit_name") or "g"
            if nid:
                nutrients_meta[str(nid)] = (name, unit)

    # Map FDC nutrient names to our canonical keys
    name_map = {
        "energy": "calories",
        "energy (atwater general factors)": "calories",
        "energy (atwater specific factors)": "calories",
        "protein": "protein",
        "carbohydrate, by difference": "carbohydrates",
        "total lipid (fat)": "fat",
        "fiber, total dietary": "fiber",
        "sugars, total including nlea": "sugar",
        "sugars, total": "sugar",
        "total sugars": "sugar",
        "sodium, na": "sodium",
    }
    wanted_ids = {
        nid: name_map[nname]
        for nid, (nname, _) in nutrients_meta.items()
        if nname in name_map
    }
    print(f"Mapped {len(wanted_ids)} FDC nutrient ids to canonical macros.")

    # Load food metadata (full catalog; nested FoodData export is typically ~2M rows)
    print("Loading food.csv...")
    food_meta: dict[str, dict[str, str | None]] = {}
    with food_csv.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        for i, row in enumerate(reader, start=1):
            fdc_id = str(row.get("fdc_id") or "").strip()
            desc = (row.get("description") or row.get("lowercase_description") or "").strip()
            if not fdc_id or not desc:
                continue
            category = row.get("food_category_id") or row.get("food_category")
            if category is not None:
                category = str(category).strip() or None
            food_meta[fdc_id] = {
                "name": desc,
                "category": category,
                "data_type": (row.get("data_type") or "").strip() or None,
            }
            if i % 250_000 == 0:
                print(f"  food.csv rows read: {i:,} ({len(food_meta):,} usable)")
    print(f"  food.csv loaded: {len(food_meta):,} foods")

    # Stream nutrients; keep only foods that have at least one mapped macro
    print("Scanning food_nutrient.csv (this may take a while)...")
    nutrients_by_fdc: dict[str, dict[str, tuple[float | None, str]]] = {}
    rows_seen = 0
    with food_nutrient_csv.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        for row in reader:
            rows_seen += 1
            if rows_seen % 2_000_000 == 0:
                print(
                    f"  food_nutrient.csv rows: {rows_seen:,} "
                    f"({len(nutrients_by_fdc):,} foods with macros)"
                )
            fdc_id = str(row.get("fdc_id") or "").strip()
            if fdc_id not in food_meta:
                continue
            nid = str(row.get("nutrient_id") or "").strip()
            if nid not in wanted_ids:
                continue
            try:
                amount = float(row.get("amount")) if row.get("amount") not in (None, "") else None
            except ValueError:
                amount = None
            canon = wanted_ids[nid]
            unit = nutrients_meta.get(nid, ("", "g"))[1] or "g"
            if canon == "calories":
                if unit.lower() == "kj" and amount is not None:
                    amount = round(amount / 4.184, 2)
                unit = "kcal"

            bucket = nutrients_by_fdc.setdefault(fdc_id, {})
            # Keep the first non-null value for each canonical nutrient (avoids
            # overwriting Atwater kcal with another energy variant).
            if canon in bucket and bucket[canon][0] is not None:
                continue
            bucket[canon] = (amount, unit)

    print(
        f"  food_nutrient.csv done: {rows_seen:,} rows, "
        f"{len(nutrients_by_fdc):,} foods with mapped nutrients"
    )

    # Existing USDA foods for upsert
    print("Loading existing USDA food ids...")
    existing: dict[str, int] = {
        ext: fid
        for ext, fid in (
            db.query(Food.external_id, Food.id)
            .filter(Food.source_id == source.id, Food.external_id.isnot(None))
            .all()
        )
        if ext
    }
    print(f"  existing USDA foods in DB: {len(existing):,}")

    # Insert / update foods
    print("Writing foods...")
    fdc_to_dbid: dict[str, int] = dict(existing)
    pending_new: list[dict] = []
    pending_updates: list[dict] = []
    inserted = 0
    updated = 0

    def _flush_new_foods() -> None:
        nonlocal pending_new, inserted
        if not pending_new:
            return
        db.bulk_insert_mappings(Food, pending_new)
        db.commit()
        ext_ids = [row["external_id"] for row in pending_new]
        for ext, fid in (
            db.query(Food.external_id, Food.id)
            .filter(Food.source_id == source.id, Food.external_id.in_(ext_ids))
            .all()
        ):
            if ext:
                fdc_to_dbid[ext] = fid
        inserted += len(pending_new)
        print(f"  inserted {inserted:,} new foods...")
        pending_new = []

    def _flush_updates() -> None:
        nonlocal pending_updates, updated
        if not pending_updates:
            return
        db.bulk_update_mappings(Food, pending_updates)
        db.commit()
        updated += len(pending_updates)
        print(f"  updated {updated:,} existing foods...")
        pending_updates = []

    for fdc_id, nutrients in nutrients_by_fdc.items():
        meta = food_meta.get(fdc_id)
        if not meta:
            continue
        name = str(meta["name"])[:256]
        search_name = _normalize_search(name)[:256]
        category = meta.get("category")
        if category is not None:
            category = str(category)[:128]

        if fdc_id in fdc_to_dbid:
            pending_updates.append(
                {
                    "id": fdc_to_dbid[fdc_id],
                    "name": name,
                    "search_name": search_name,
                    "category": category,
                }
            )
            if len(pending_updates) >= FOOD_BATCH:
                _flush_updates()
        else:
            pending_new.append(
                {
                    "name": name,
                    "search_name": search_name,
                    "category": category,
                    "external_id": fdc_id,
                    "source_id": source.id,
                    "is_approximate": False,
                }
            )
            if len(pending_new) >= FOOD_BATCH:
                _flush_new_foods()

    _flush_new_foods()
    _flush_updates()
    db.commit()
    print(f"  foods ready: {len(fdc_to_dbid):,} (new={inserted:,}, updated={updated:,})")

    # Replace nutrients for imported foods (unique on food_id + nutrient_name)
    print("Writing nutrients...")
    food_ids = list({fdc_to_dbid[f] for f in nutrients_by_fdc if f in fdc_to_dbid})
    # Delete in chunks to avoid huge IN lists
    for i in range(0, len(food_ids), FOOD_BATCH):
        chunk = food_ids[i : i + FOOD_BATCH]
        db.query(Nutrient).filter(Nutrient.food_id.in_(chunk)).delete(synchronize_session=False)
        if (i // FOOD_BATCH) % 25 == 0 and i:
            db.commit()
            print(f"  cleared old nutrients through food {i:,}/{len(food_ids):,}...")
    db.commit()

    pending_nutrients: list[dict] = []
    nutrient_rows = 0

    def _flush_nutrients() -> None:
        nonlocal pending_nutrients, nutrient_rows
        if not pending_nutrients:
            return
        db.bulk_insert_mappings(Nutrient, pending_nutrients)
        db.commit()
        nutrient_rows += len(pending_nutrients)
        print(f"  inserted {nutrient_rows:,} nutrient rows...")
        pending_nutrients = []

    for fdc_id, nutrients in nutrients_by_fdc.items():
        food_id = fdc_to_dbid.get(fdc_id)
        if food_id is None:
            continue
        for nname, (amount, unit) in nutrients.items():
            pending_nutrients.append(
                {
                    "food_id": food_id,
                    "nutrient_name": nname,
                    "amount_per_100g": amount,
                    "unit": unit,
                    "source_label": "USDA FDC",
                }
            )
            if len(pending_nutrients) >= NUTRIENT_BATCH:
                _flush_nutrients()

    _flush_nutrients()
    db.commit()

    imported = len(nutrients_by_fdc)
    print(f"Imported {imported:,} foods with nutrients from USDA CSV.")
    return imported


def download_usda_sample(api_key: str, out_dir: Path) -> Path:
    """Download a small sample via USDA API into JSON for import.

    Full bulk download is preferred via the CSV zip from the USDA site.
    API key required: https://fdc.nal.usda.gov/api-key-signup.html
    """
    import httpx

    if not api_key:
        raise ValueError(
            "USDA_API_KEY is required for --download-usda. "
            "Sign up free at https://fdc.nal.usda.gov/api-key-signup.html "
            "or download CSVs manually and use --from-usda-csv."
        )

    out_dir.mkdir(parents=True, exist_ok=True)
    queries = ["pizza", "hamburger", "fried rice", "banana", "chicken breast"]
    foods = []
    with httpx.Client(timeout=60.0) as client:
        for q in queries:
            resp = client.get(
                "https://api.nal.usda.gov/fdc/v1/foods/search",
                params={"api_key": api_key, "query": q, "pageSize": 5},
            )
            resp.raise_for_status()
            for item in resp.json().get("foods", []):
                nutrients = []
                for n in item.get("foodNutrients", []):
                    name = (n.get("nutrientName") or "").lower()
                    amount = n.get("value")
                    unit = n.get("unitName") or "g"
                    mapped = None
                    if "energy" in name:
                        mapped, unit = "calories", "kcal"
                    elif name == "protein":
                        mapped = "protein"
                    elif "carbohydrate" in name:
                        mapped = "carbohydrates"
                    elif "total lipid" in name or name == "fat":
                        mapped = "fat"
                    elif "fiber" in name:
                        mapped = "fiber"
                    elif "sugar" in name:
                        mapped = "sugar"
                    if mapped:
                        nutrients.append(
                            {
                                "name": mapped,
                                "amount_per_100g": amount,
                                "unit": unit.lower() if mapped != "calories" else "kcal",
                                "source_label": "USDA FDC API",
                            }
                        )
                foods.append(
                    {
                        "name": item.get("description") or q,
                        "external_id": str(item.get("fdcId")),
                        "category": item.get("foodCategory"),
                        "is_approximate": False,
                        "nutrients": nutrients,
                    }
                )

    out = {
        "source": {
            "name": "USDA FoodData Central (API sample)",
            "url": "https://fdc.nal.usda.gov/",
            "license_note": "US government work; generally public domain",
        },
        "foods": foods,
    }
    path = out_dir / "usda_api_sample.json"
    path.write_text(json.dumps(out, indent=2), encoding="utf-8")
    print(f"Wrote sample JSON: {path}")
    return path


def main() -> int:
    from app.config import get_settings
    from app.database.connection import SessionLocal, init_db

    settings = get_settings()
    parser = argparse.ArgumentParser(description="Import nutrition data")
    parser.add_argument(
        "--seed",
        action="store_true",
        help=(
            "Download FoodData zip from USDA if needed, unzip, and import "
            "(fallback: seed_foods.json)"
        ),
    )
    parser.add_argument("--from-json", type=Path, help="Import custom JSON file")
    parser.add_argument(
        "--from-usda-csv",
        nargs="?",
        const=True,
        default=None,
        help="Import USDA CSV directory (omit path to auto-detect FoodData_Central_*)",
    )
    parser.add_argument(
        "--force-download",
        action="store_true",
        help=f"Force re-download of {FOODDATA_ZIP_NAME} from USDA, unzip, and import",
    )
    parser.add_argument(
        "--fooddata-url",
        default=None,
        help=f"Override USDA zip URL (default: {FOODDATA_ZIP_URL})",
    )
    parser.add_argument("--download-usda", action="store_true", help="Download USDA API sample")
    parser.add_argument("--replace-nutrients", action="store_true")
    args = parser.parse_args()

    if not any(
        [
            args.seed,
            args.from_json,
            args.from_usda_csv,
            args.force_download,
            args.download_usda,
        ]
    ):
        parser.print_help()
        print("\nQuick start: python scripts/import_nutrition_data.py --seed")
        return 1

    init_db()
    db = SessionLocal()
    try:
        if args.download_usda:
            path = download_usda_sample(settings.usda_api_key, settings.usda_data_dir)
            n = import_json(db, path, replace=args.replace_nutrients)
            print(f"Imported {n} foods from USDA API sample.")

        if args.force_download or args.seed:
            try:
                usda_dir = ensure_fooddata_csvs(
                    settings,
                    force_download=bool(args.force_download),
                    url=args.fooddata_url,
                )
                n = import_usda_csv(db, usda_dir)
                print(f"Seeded {n:,} foods from USDA CSV dir: {usda_dir}")
            except Exception as exc:
                if args.force_download and not args.seed:
                    raise
                print(
                    f"USDA CSV seed via download/local failed ({exc}); "
                    "falling back to seed JSON."
                )
                seed = Path(settings.usda_data_dir) / "seed_foods.json"
                if not seed.exists():
                    seed = ROOT / "data" / "nutrition" / "seed_foods.json"
                n = import_json(db, seed, replace=args.replace_nutrients)
                print(f"Imported {n} foods from seed: {seed}")

        if args.from_json:
            n = import_json(db, args.from_json, replace=args.replace_nutrients)
            print(f"Imported {n} foods from {args.from_json}")

        if args.from_usda_csv is not None:
            csv_dir: Path | None
            if args.from_usda_csv is True:
                csv_dir = None
            else:
                csv_dir = Path(args.from_usda_csv)
            n = import_usda_csv(db, csv_dir)
            print(f"Imported {n:,} foods from USDA CSV.")

        from app.database.entities import Food

        total = db.query(Food).count()
        print(f"Database now has {total:,} foods.")
        print(
            f"DB: {settings.db_user}@{settings.db_host}:{settings.db_port}/{settings.db_name}"
        )
    finally:
        db.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
