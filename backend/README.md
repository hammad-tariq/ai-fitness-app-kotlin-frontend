# AI Food Calorie Estimator

Local, **CPU-only** web app that estimates food calories from a meal photo using an open-source Food-101 image classifier and a **locally stored** nutrition database. No paid AI APIs. No NVIDIA GPU required.

Nutrition values are **estimates** scaled from per-100g reference data — not laboratory measurements. The image classifier does **not** measure food weight.

## Features

- Upload JPG / JPEG / PNG / WEBP meal photos
- Top-3 Food-101 predictions with confidence scores
- Confirm or correct food via local nutrition search
- Manual serving weight (grams) + common servings + serving count
- Calories, protein, carbs, fat, fiber, sugar with calculation breakdown
- Missing nutrients shown as **unknown** (not silently zero)
- Prediction history (optional)
- FastAPI + SQLite (PostgreSQL-ready URL)
- Docker / docker-compose for CPU VPS deployment

## Model choice

| Item | Detail |
|------|--------|
| Default model | [`nateraw/food`](https://huggingface.co/nateraw/food) — ViT fine-tuned on Food-101 |
| Why not `adam-bourne/food-classifier`? | Verify that repo’s license/files on Hugging Face before use; `nateraw/food` is a widely used Food-101 checkpoint with standard Transformers weights |
| Inference | Local disk only (`local_files_only=True`) — no Hugging Face Inference API |
| Device | Forced CPU |
| License | Review the model card before commercial use |

## Requirements

- Python 3.11+ (3.11 recommended; 3.12/3.13 may work with matching torch wheels)
- ~2–4 GB RAM for inference (ViT)
- ~400–800 MB disk for model weights
- ~50 MB for seed nutrition DB (more if importing full USDA CSVs)

## Project structure

```
app/
  main.py                 # FastAPI app, lifespan, health, UI
  config.py
  api/routes/             # predict, foods, nutrition
  services/               # classifier, nutrition, search, images
  database/               # SQLAlchemy entities + connection
  schemas/                # Pydantic models
  templates/              # Jinja2 UI
  static/                 # CSS / JS
scripts/
  download_model.py
  import_nutrition_data.py
data/nutrition/seed_foods.json
tests/
Dockerfile
docker-compose.yml
```

## Quick start (Windows)

```powershell
cd e:\AIM\ai_fitness

python -m venv .venv
.\.venv\Scripts\Activate.ps1

# CPU PyTorch first (recommended)
pip install torch torchvision --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt

copy .env.example .env

# Download classifier once (~300–500 MB)
python scripts/download_model.py

# Import Food-101-aligned seed nutrition data
python scripts/import_nutrition_data.py --seed

# Run API + UI (recommended)
python run.py

# Or with auto-reload during development:
python run.py --reload
```

Open http://127.0.0.1:8000

## Quick start (Linux CPU VPS)

```bash
sudo apt update && sudo apt install -y python3.11 python3.11-venv python3-pip
cd /opt/ai_fitness   # or your clone path
python3.11 -m venv .venv
source .venv/bin/activate
pip install torch torchvision --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt
cp .env.example .env
python scripts/download_model.py
python scripts/import_nutrition_data.py --seed
uvicorn app.main:app --host 0.0.0.0 --port 8000 --workers 1
```

Use **one worker** so the model is not loaded multiple times into RAM.

## Docker

```bash
# Place model + DB under ./data (or run download/import on the host first)
python scripts/download_model.py
python scripts/import_nutrition_data.py --seed

docker compose up --build
```

## USDA nutrition data

The MVP ships with `data/nutrition/seed_foods.json` (Food-101 labels + common foods, per 100 g).

### Option A — seed (no API key)

```bash
python scripts/import_nutrition_data.py --seed
```

### Option B — official USDA CSV (recommended for richer data)

1. Download FoodData Central CSV from https://fdc.nal.usda.gov/download-datasets.html  
2. Extract so you have `food.csv`, `nutrient.csv`, `food_nutrient.csv`  
3. Import:

```bash
python scripts/import_nutrition_data.py --from-usda-csv path/to/extracted/folder
```

No API key needed for CSV bulk download.

### Option C — small USDA API sample

1. Free key: https://fdc.nal.usda.gov/api-key-signup.html  
2. Set `USDA_API_KEY` in `.env`  
3. Run:

```bash
python scripts/import_nutrition_data.py --download-usda
```

USDA FoodData Central is a U.S. government work and is generally treated as public domain. Preserve source labels and units when importing.

## API

| Method | Path | Description |
|--------|------|-------------|
| GET | `/` | Web UI |
| GET | `/health` | Model + DB status |
| POST | `/api/assessments` | Submit full fitness assessment (steps 1–9) + analyzed plan |
| POST | `/api/workouts` | Create top-card workout (multipart: payload + thumbnail/video files → S3) |
| PUT | `/api/workouts/{id}` | Update workout (multipart + optional media) |
| GET | `/api/workouts` | List all (returns S3 public URLs) |
| GET | `/api/workouts/{id}` | Get one (returns S3 public URLs) |
| POST | `/api/workouts/media` | Upload a single thumbnail or video to S3 |
| POST | `/api/predict` | Upload image → top predictions |
| GET | `/api/foods/search?q=` | Search local foods |
| GET | `/api/foods/{id}` | Food + nutrients per 100 g |
| POST | `/api/nutrition/calculate` | Scale nutrients by serving grams |
| GET | `/api/nutrition/history` | Saved calculations |

### Assessment (single request)

Mobile collects all Figma screens locally, then POSTs once:

```json
{
  "client_id": "550e8400-e29b-41d4-a716-446655440000",
  "fitness_goal": "try_ai_coach",
  "gender": "female",
  "weight": 128,
  "weight_unit": "kg",
  "age": 18,
  "previous_fitness_experience": true,
  "physical_limitations": ["Back Pain", "Knee pain"],
  "diet_preference": "carbo_diet",
  "commitment_days": 5,
  "sleep_quality": "great"
}
```

`fitness_goal`: `lose_weight` | `try_ai_coach` | `get_bulks` | `gain_endurance` | `just_trying`  
`diet_preference`: `plant_based` | `traditional` | `specialized` | `carbo_diet`  
`sleep_quality`: `excellent` | `great` | `normal` | `bad` | `insomniac`

Example calculate body:

```json
{
  "food_id": 1,
  "serving_weight_grams": 250,
  "serving_count": 1
}
```

Formula: `amount = per_100g × grams / 100`

## Production (Nginx + Uvicorn)

Example Nginx reverse proxy:

```nginx
server {
    listen 80;
    server_name calories.example.com;
    client_max_body_size 12M;

    location / {
        proxy_pass http://127.0.0.1:8000;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 120s;
    }
}
```

Systemd service sketch:

```ini
[Service]
WorkingDirectory=/opt/ai_fitness
Environment=DEVICE=cpu
Environment=WORKERS=1
ExecStart=/opt/ai_fitness/.venv/bin/uvicorn app.main:app --host 127.0.0.1 --port 8000 --workers 1
Restart=always
```

## Tests

```bash
pytest -q
```

Tests mock the ML model — they do **not** download weights.

## Security notes

- Image type checked via magic bytes + Pillow decode
- Size limit (`MAX_IMAGE_SIZE_MB`)
- Randomized temp names; uploads deleted by default
- No hardcoded secrets — use `.env`
- CORS and basic rate limiting configurable
- Auth not required for v1; schema ready to extend

## Known limitations

- Classifier accuracy varies (lighting, packaging, mixed plates)
- No automatic gram estimation from photos (by design in v1)
- Seed nutrition is reference-style, not a full USDA dump
- Mixed dishes (biryani, curry, homemade meals) are marked approximate
- Single-process model load — keep `WORKERS=1` unless using a shared inference worker

## License reminder

- Application code: use as you wish in this repo context
- Model weights: follow the Hugging Face model card license
- USDA data: public government data; attribute source when redistributing
