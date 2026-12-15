"""Application configuration loaded from environment variables."""

from functools import lru_cache
from pathlib import Path
from typing import List

from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BASE_DIR = Path(__file__).resolve().parent.parent

_PLACEHOLDER_MARKERS = ("change-me", "changeme", "your-", "todo", "xxx")


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "AI Food Calorie Estimator"
    app_env: str = "development"
    debug: bool = True
    secret_key: str = "change-me-in-production"

    # Write auth (mutating endpoints)
    # API_KEY = shared app write key (may ship in mobile). Does NOT bypass ownership.
    api_key: str = ""
    # ADMIN_API_KEY = server-only; bypasses ownership for support/ops. Never ship in apps.
    admin_api_key: str = ""
    require_write_auth: bool = True
    # If true, matching X-Client-Id can access owned private data without ADMIN key
    allow_client_ownership: bool = True

    host: str = "0.0.0.0"
    port: int = 8000
    workers: int = 1

    # PostgreSQL connection pieces (preferred). Optional DATABASE_URL overrides for tests/sqlite.
    db_host: str = "localhost"
    db_port: int = 5432
    db_user: str = "postgres"
    db_password: str = ""
    db_name: str = "ai_fitness"
    db_driver: str = "postgresql+psycopg2"
    # If set (e.g. sqlite:// for pytest), used instead of building from DB_* keys
    database_url: str = ""

    model_name: str = "nateraw/food"
    model_dir: Path = BASE_DIR / "data" / "models" / "food-classifier"
    device: str = "cpu"
    top_k_predictions: int = 3
    max_image_size_mb: float = 10.0

    upload_dir: Path = BASE_DIR / "uploads"
    keep_uploads: bool = False

    cors_origins: str = "*"
    rate_limit: str = "30/minute"

    # Global HTTP body cap (defense in depth; also set reverse-proxy limits)
    max_request_body_mb: float = 220.0

    usda_api_key: str = ""
    usda_data_dir: Path = BASE_DIR / "data" / "nutrition"

    enable_history: bool = True

    # Assessment / plan generation
    assessment_rate_limit: str = "20/minute"
    assessment_max_limitations: int = 10
    assessment_limitation_max_length: int = 80
    assessment_min_age: int = 13
    assessment_max_age: int = 100
    assessment_min_weight_kg: float = 30.0
    assessment_max_weight_kg: float = 300.0
    assessment_default_height_cm_male: float = 175.0
    assessment_default_height_cm_female: float = 162.0
    assessment_protein_g_per_kg: float = 1.8
    assessment_fat_calorie_ratio: float = 0.28
    assessment_reject_duplicate_client: bool = False

    # Top-card workouts
    workout_rate_limit: str = "60/minute"
    workout_max_exercises: int = 50
    workout_max_title_length: int = 120
    workout_max_instruction_items: int = 30
    workout_max_text_item_length: int = 500
    workout_min_duration_seconds: int = 5
    workout_max_duration_seconds: int = 3600
    workout_default_rest_seconds: int = 30
    workout_default_countdown_seconds: int = 10
    workout_list_default_limit: int = 50
    workout_list_max_limit: int = 200
    workout_idempotency_ttl_hours: int = 24
    workout_exercise_list_default_limit: int = 40
    workout_exercise_list_max_limit: int = 100
    workout_max_custom_per_client: int = 100
    workout_max_session_hours: float = 6.0

    # Weight progress (private per client_id)
    weight_rate_limit: str = "60/minute"
    weight_list_default_limit: int = 30
    weight_list_max_limit: int = 100
    weight_progress_recent_limit: int = 5
    weight_chart_days: int = 90
    weight_chart_max_points: int = 90
    weight_max_logs_per_client: int = 2000
    weight_max_bulk_delete: int = 50
    weight_idempotency_ttl_hours: int = 24

    # Sleep tracker (private per client_id)
    sleep_rate_limit: str = "60/minute"
    sleep_list_default_limit: int = 30
    sleep_list_max_limit: int = 100
    sleep_overview_recent_limit: int = 5
    sleep_chart_days: int = 7
    sleep_max_logs_per_client: int = 2000
    sleep_max_duration_hours: float = 20.0
    sleep_min_duration_minutes: int = 5
    sleep_max_active_session_hours: float = 24.0
    sleep_idempotency_ttl_hours: int = 24
    sleep_default_bed_time: str = "22:00"
    sleep_default_alarm_time: str = "06:30"
    sleep_default_sound_id: str = "bright_sunrise"

    # Food scan (private meal logs; analyze uses local CPU classifier)
    food_scan_rate_limit: str = "30/minute"
    food_scan_analyze_rate_limit: str = "10/minute"
    food_scan_list_default_limit: int = 30
    food_scan_list_max_limit: int = 100
    food_scan_max_logs_per_client: int = 2000
    food_scan_max_bulk_delete: int = 50
    food_scan_max_items: int = 10
    food_scan_default_serving_g: float = 300.0
    food_scan_min_item_confidence: float = 0.05
    food_scan_idempotency_ttl_hours: int = 24
    food_scan_max_title_length: int = 200

    # Meal planner + recipes
    meal_plan_rate_limit: str = "60/minute"
    meal_plan_recipe_list_default_limit: int = 30
    meal_plan_recipe_list_max_limit: int = 100
    meal_plan_max_recipes_per_client: int = 500
    meal_plan_max_ingredients: int = 40
    meal_plan_max_steps: int = 40
    meal_plan_max_text_item_length: int = 300
    meal_plan_idempotency_ttl_hours: int = 24

    # Nutrition day goals (top card ring / macro bars)
    nutrition_rate_limit: str = "60/minute"
    nutrition_default_calories_goal_kcal: int = 2000
    nutrition_default_protein_goal_g: float = 150.0
    nutrition_default_carbs_goal_g: float = 200.0
    nutrition_default_fat_goal_g: float = 65.0

    # Water tracker (private per client_id)
    water_rate_limit: str = "60/minute"
    water_default_serving_ml: int = 250
    water_default_goal_ml: int = 2000
    water_max_intake_ml: int = 20000
    water_max_goal_ml: int = 10000
    water_min_serving_ml: int = 50
    water_max_serving_ml: int = 2000
    water_idempotency_ttl_hours: int = 24

    # AI Coach (OpenAI — fitness-only)
    openai_api_key: str = ""
    openai_model: str = "gpt-4o-mini"
    openai_base_url: str = "https://api.openai.com/v1"
    openai_timeout_seconds: float = 60.0
    openai_max_tokens: int = 800
    openai_temperature: float = 0.7
    ai_coach_rate_limit: str = "20/minute"
    ai_coach_chat_rate_limit: str = "10/minute"
    ai_coach_max_message_length: int = 2000
    ai_coach_max_history_messages: int = 20
    ai_coach_max_conversations_per_client: int = 100
    ai_coach_max_messages_per_client_day: int = 100
    ai_coach_list_default_limit: int = 30
    ai_coach_list_max_limit: int = 100
    ai_coach_idempotency_ttl_hours: int = 24

    # AWS S3 (from .env — never hardcode credentials)
    aws_access_key_id: str = ""
    aws_secret_access_key: str = ""
    aws_region: str = ""
    aws_bucket_name: str = ""
    aws_s3_public_base_url: str = ""
    aws_s3_key_prefix: str = "workouts"
    s3_max_thumbnail_mb: float = 5.0
    s3_max_video_mb: float = 100.0
    s3_allowed_image_extensions: str = ".jpg,.jpeg,.png,.webp"
    s3_allowed_video_extensions: str = ".mp4,.mov,.webm,.m4v"
    s3_allowed_image_mime_types: str = "image/jpeg,image/png,image/webp"
    s3_allowed_video_mime_types: str = "video/mp4,video/quicktime,video/webm,video/x-m4v"
    s3_upload_concurrency: int = 4
    s3_spool_max_memory_mb: float = 1.0
    s3_delete_orphans: bool = True

    # DB pool (PostgreSQL)
    db_pool_size: int = 10
    db_max_overflow: int = 20
    db_pool_recycle_seconds: int = 1800
    db_sqlite_busy_timeout_ms: int = 5000

    allowed_extensions: List[str] = Field(
        default_factory=lambda: [".jpg", ".jpeg", ".png", ".webp"]
    )
    allowed_mime_types: List[str] = Field(
        default_factory=lambda: [
            "image/jpeg",
            "image/png",
            "image/webp",
        ]
    )

    @field_validator("model_dir", "upload_dir", "usda_data_dir", mode="before")
    @classmethod
    def _to_path(cls, value: object) -> Path:
        return Path(value) if not isinstance(value, Path) else value

    @staticmethod
    def is_placeholder_secret(value: str) -> bool:
        lowered = value.strip().lower()
        if not lowered:
            return True
        return any(m in lowered for m in _PLACEHOLDER_MARKERS)

    @property
    def max_image_bytes(self) -> int:
        return int(self.max_image_size_mb * 1024 * 1024)

    @property
    def max_request_body_bytes(self) -> int:
        return int(self.max_request_body_mb * 1024 * 1024)

    @property
    def cors_origin_list(self) -> List[str]:
        if self.cors_origins.strip() == "*":
            return ["*"]
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]

    @property
    def cors_allow_credentials(self) -> bool:
        # Browsers reject Access-Control-Allow-Origin: * with credentials
        return self.cors_origin_list != ["*"]

    @property
    def sqlalchemy_database_url(self) -> str:
        """Build SQLAlchemy URL from DB_* keys, or use DATABASE_URL override."""
        from urllib.parse import quote_plus  # noqa: PLC0415

        override = (self.database_url or "").strip()
        if override:
            return override
        user = quote_plus(self.db_user or "")
        password = quote_plus(self.db_password or "")
        host = (self.db_host or "localhost").strip()
        name = (self.db_name or "ai_fitness").strip()
        driver = (self.db_driver or "postgresql+psycopg2").strip()
        return f"{driver}://{user}:{password}@{host}:{int(self.db_port)}/{name}"

    @property
    def is_sqlite(self) -> bool:
        return self.sqlalchemy_database_url.startswith("sqlite")

    @property
    def is_production(self) -> bool:
        return self.app_env.strip().lower() in {"prod", "production"}

    @property
    def s3_configured(self) -> bool:
        return bool(
            self.aws_access_key_id
            and self.aws_secret_access_key
            and self.aws_region
            and self.aws_bucket_name
            and not self.is_placeholder_secret(self.aws_access_key_id)
            and not self.is_placeholder_secret(self.aws_secret_access_key)
            and not self.is_placeholder_secret(self.aws_region)
            and not self.is_placeholder_secret(self.aws_bucket_name)
        )

    @property
    def s3_image_extensions(self) -> List[str]:
        return [
            e.strip().lower() if e.strip().startswith(".") else f".{e.strip().lower()}"
            for e in self.s3_allowed_image_extensions.split(",")
            if e.strip()
        ]

    @property
    def s3_video_extensions(self) -> List[str]:
        return [
            e.strip().lower() if e.strip().startswith(".") else f".{e.strip().lower()}"
            for e in self.s3_allowed_video_extensions.split(",")
            if e.strip()
        ]

    @property
    def s3_image_mime_types(self) -> List[str]:
        return [m.strip().lower() for m in self.s3_allowed_image_mime_types.split(",") if m.strip()]

    @property
    def s3_video_mime_types(self) -> List[str]:
        return [m.strip().lower() for m in self.s3_allowed_video_mime_types.split(",") if m.strip()]

    @property
    def s3_max_thumbnail_bytes(self) -> int:
        return int(self.s3_max_thumbnail_mb * 1024 * 1024)

    @property
    def s3_max_video_bytes(self) -> int:
        return int(self.s3_max_video_mb * 1024 * 1024)

    @property
    def s3_spool_max_memory_bytes(self) -> int:
        return int(self.s3_spool_max_memory_mb * 1024 * 1024)

    @property
    def s3_public_base(self) -> str:
        if self.aws_s3_public_base_url.strip():
            return self.aws_s3_public_base_url.strip().rstrip("/")
        return f"https://{self.aws_bucket_name}.s3.{self.aws_region}.amazonaws.com"


@lru_cache
def get_settings() -> Settings:
    return Settings()
