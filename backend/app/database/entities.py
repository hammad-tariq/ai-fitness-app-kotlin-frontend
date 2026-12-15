"""SQLAlchemy ORM entities."""

from datetime import datetime, timezone

from sqlalchemy import (
    Boolean,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    JSON,
    String,
    Text,
    UniqueConstraint,
    text,
)
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class Base(DeclarativeBase):
    pass


class FoodSource(Base):
    __tablename__ = "food_sources"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(128), unique=True, nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    url: Mapped[str | None] = mapped_column(String(512), nullable=True)
    license_note: Mapped[str | None] = mapped_column(Text, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow)

    foods: Mapped[list["Food"]] = relationship(back_populates="source")


class Food(Base):
    __tablename__ = "foods"
    __table_args__ = (
        Index("ix_foods_name", "name"),
        Index("ix_foods_search_name", "search_name"),
        UniqueConstraint("source_id", "external_id", name="uq_food_source_external"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(256), nullable=False)
    search_name: Mapped[str] = mapped_column(String(256), nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    category: Mapped[str | None] = mapped_column(String(128), nullable=True)
    external_id: Mapped[str | None] = mapped_column(String(64), nullable=True)
    # Food-101 / classifier label alias (e.g. "pizza", "chicken_curry")
    classifier_label: Mapped[str | None] = mapped_column(String(128), nullable=True, index=True)
    source_id: Mapped[int | None] = mapped_column(ForeignKey("food_sources.id"), nullable=True)
    is_approximate: Mapped[bool] = mapped_column(Boolean, default=False)
    notes: Mapped[str | None] = mapped_column(Text, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow)

    source: Mapped[FoodSource | None] = relationship(back_populates="foods")
    nutrients: Mapped[list["Nutrient"]] = relationship(
        back_populates="food", cascade="all, delete-orphan"
    )


class Nutrient(Base):
    """Nutrition values stored per 100 grams where possible."""

    __tablename__ = "nutrients"
    __table_args__ = (
        UniqueConstraint("food_id", "nutrient_name", name="uq_food_nutrient"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    food_id: Mapped[int] = mapped_column(ForeignKey("foods.id"), nullable=False, index=True)
    nutrient_name: Mapped[str] = mapped_column(String(64), nullable=False)
    # amount per 100g; NULL means missing/unknown (not zero)
    amount_per_100g: Mapped[float | None] = mapped_column(Float, nullable=True)
    unit: Mapped[str] = mapped_column(String(16), nullable=False, default="g")
    source_label: Mapped[str | None] = mapped_column(String(128), nullable=True)

    food: Mapped[Food] = relationship(back_populates="nutrients")


class PredictionHistory(Base):
    __tablename__ = "prediction_history"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    predicted_label: Mapped[str | None] = mapped_column(String(128), nullable=True)
    confirmed_food_id: Mapped[int | None] = mapped_column(ForeignKey("foods.id"), nullable=True)
    confidence: Mapped[float | None] = mapped_column(Float, nullable=True)
    serving_grams: Mapped[float | None] = mapped_column(Float, nullable=True)
    calories: Mapped[float | None] = mapped_column(Float, nullable=True)
    protein_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    carbs_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fat_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fiber_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    sugar_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    top_predictions_json: Mapped[str | None] = mapped_column(Text, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow)


class Assessment(Base):
    """One-shot fitness assessment (Figma steps 1–9) + generated plan snapshot.

    Identified by client-generated UUID (anonymous). No login required.
    JSON columns work on SQLite and PostgreSQL via SQLAlchemy JSON.
    """

    __tablename__ = "assessments"
    __table_args__ = (
        Index("ix_assessments_client_id", "client_id"),
        Index("ix_assessments_client_created", "client_id", "created_at"),
        Index("ix_assessments_created_at", "created_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    # Store UUID as string for SQLite/Postgres portability
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)

    fitness_goal: Mapped[str] = mapped_column(String(32), nullable=False)
    gender: Mapped[str] = mapped_column(String(16), nullable=False)
    weight: Mapped[float] = mapped_column(Float, nullable=False)
    weight_unit: Mapped[str] = mapped_column(String(8), nullable=False, default="kg")
    weight_kg: Mapped[float] = mapped_column(Float, nullable=False)
    age: Mapped[int] = mapped_column(Integer, nullable=False)

    previous_fitness_experience: Mapped[bool] = mapped_column(Boolean, nullable=False)
    physical_limitations: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    diet_preference: Mapped[str] = mapped_column(String(32), nullable=False)
    commitment_days: Mapped[int] = mapped_column(Integer, nullable=False)
    sleep_quality: Mapped[str] = mapped_column(String(16), nullable=False)

    # Cached plan analysis (step 10) — avoids recomputing on read
    plan_json: Mapped[dict] = mapped_column(JSON, nullable=False)

    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )


class Exercise(Base):
    """Shared exercise library (search / create-your-own / instruction screen)."""

    __tablename__ = "exercises"
    __table_args__ = (
        Index("ix_exercises_focus", "focus"),
        Index("ix_exercises_name", "name"),
        Index("ix_exercises_is_builtin", "is_builtin"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String(160), nullable=False)
    focus: Mapped[str] = mapped_column(String(32), nullable=False, default="full_body")
    default_sets: Mapped[int] = mapped_column(Integer, nullable=False, default=3)
    default_reps: Mapped[int] = mapped_column(Integer, nullable=False, default=12)
    duration_seconds: Mapped[int] = mapped_column(Integer, nullable=False, default=30)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    video_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    muscle_diagram_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    equipment: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    instructions: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    focus_areas: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    common_mistakes: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    breathing_tips: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    is_builtin: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )


class Workout(Base):
    """Top-card / catalog / custom workout (Figma discovery + detail)."""

    __tablename__ = "workouts"
    __table_args__ = (
        Index("ix_workouts_client_id", "client_id"),
        Index("ix_workouts_created_at", "created_at"),
        Index("ix_workouts_title", "title"),
        Index("ix_workouts_category", "category"),
        Index("ix_workouts_focus", "focus"),
        Index("ix_workouts_is_featured", "is_featured"),
        Index("ix_workouts_is_warmup", "is_warmup"),
        Index("ix_workouts_is_custom", "is_custom"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str | None] = mapped_column(String(36), nullable=True)
    title: Mapped[str] = mapped_column(String(120), nullable=False)
    duration_minutes: Mapped[int] = mapped_column(Integer, nullable=False)
    calories_kcal: Mapped[int] = mapped_column(Integer, nullable=False)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    video_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    category: Mapped[str | None] = mapped_column(String(64), nullable=True)
    focus: Mapped[str | None] = mapped_column(String(32), nullable=True)
    level: Mapped[str | None] = mapped_column(String(32), nullable=True)
    is_warmup: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_custom: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    is_featured: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)

    # Workout Setting (Music, Coach & Timer) — stored as JSON for SQLite/Postgres
    settings_json: Mapped[dict] = mapped_column(JSON, nullable=False, default=dict)

    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )

    exercises: Mapped[list["WorkoutExercise"]] = relationship(
        back_populates="workout",
        cascade="all, delete-orphan",
        order_by="WorkoutExercise.sort_order",
        lazy="selectin",
    )


class WorkoutExercise(Base):
    """Exercise row inside a workout (list + info panel)."""

    __tablename__ = "workout_exercises"
    __table_args__ = (
        Index("ix_workout_exercises_workout_id", "workout_id"),
        Index("ix_workout_exercises_exercise_id", "exercise_id"),
        UniqueConstraint("workout_id", "sort_order", name="uq_workout_exercise_order"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    workout_id: Mapped[int] = mapped_column(
        ForeignKey("workouts.id", ondelete="CASCADE"), nullable=False
    )
    exercise_id: Mapped[int | None] = mapped_column(
        ForeignKey("exercises.id", ondelete="SET NULL"), nullable=True
    )
    sort_order: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    name: Mapped[str] = mapped_column(String(160), nullable=False)
    duration_seconds: Mapped[int] = mapped_column(Integer, nullable=False, default=30)
    sets: Mapped[int | None] = mapped_column(Integer, nullable=True)
    reps: Mapped[int | None] = mapped_column(Integer, nullable=True)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    video_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)

    instructions: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    focus_areas: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    common_mistakes: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    breathing_tips: Mapped[list] = mapped_column(JSON, nullable=False, default=list)

    workout: Mapped[Workout] = relationship(back_populates="exercises")


class WorkoutPrefs(Base):
    """Per-client workout player preferences (music / timers / voice)."""

    __tablename__ = "workout_prefs"
    __table_args__ = (UniqueConstraint("client_id", name="uq_workout_prefs_client"),)

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    voice_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    voice_volume: Mapped[float] = mapped_column(Float, nullable=False, default=0.8)
    music_id: Mapped[str] = mapped_column(String(64), nullable=False, default="bright_sunrise")
    music_volume: Mapped[float] = mapped_column(Float, nullable=False, default=0.5)
    mute: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    auto_counting_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    rest_timer_seconds: Mapped[int] = mapped_column(Integer, nullable=False, default=30)
    countdown_seconds: Mapped[int] = mapped_column(Integer, nullable=False, default=10)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class WorkoutSession(Base):
    """Started / completed workout session for stats."""

    __tablename__ = "workout_sessions"
    __table_args__ = (
        Index("ix_workout_sessions_client_id", "client_id"),
        Index("ix_workout_sessions_client_status", "client_id", "status"),
        Index("ix_workout_sessions_workout_id", "workout_id"),
        # At most ONE active session per (client, workout) — partial unique index
        Index(
            "uq_workout_sessions_one_active",
            "client_id",
            "workout_id",
            unique=True,
            postgresql_where=text("status = 'active'"),
            sqlite_where=text("status = 'active'"),
        ),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    workout_id: Mapped[int] = mapped_column(
        ForeignKey("workouts.id", ondelete="CASCADE"), nullable=False
    )
    status: Mapped[str] = mapped_column(String(16), nullable=False, default="active")
    started_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    ended_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    duration_seconds: Mapped[int | None] = mapped_column(Integer, nullable=True)
    calories_kcal: Mapped[int | None] = mapped_column(Integer, nullable=True)
    exercises_completed: Mapped[int | None] = mapped_column(Integer, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )


class WeightLog(Base):
    """Daily body-weight log (Figma Weight Progress / Recent Weight Logs)."""

    __tablename__ = "weight_logs"
    __table_args__ = (
        UniqueConstraint("client_id", "log_date", name="uq_weight_log_client_date"),
        Index("ix_weight_logs_client_id", "client_id"),
        Index("ix_weight_logs_client_logged", "client_id", "logged_at"),
        Index("ix_weight_logs_logged_at", "logged_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    # Calendar day as ISO YYYY-MM-DD (portable unique key for SQLite + Postgres)
    log_date: Mapped[str] = mapped_column(String(10), nullable=False)
    weight: Mapped[float] = mapped_column(Float, nullable=False)
    weight_unit: Mapped[str] = mapped_column(String(8), nullable=False, default="kg")
    weight_kg: Mapped[float] = mapped_column(Float, nullable=False)
    logged_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class WeightGoal(Base):
    """Per-client target weight (Figma: Current / Target cards)."""

    __tablename__ = "weight_goals"
    __table_args__ = (
        UniqueConstraint("client_id", name="uq_weight_goal_client"),
        Index("ix_weight_goals_client_id", "client_id"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    target_weight: Mapped[float] = mapped_column(Float, nullable=False)
    target_unit: Mapped[str] = mapped_column(String(8), nullable=False, default="kg")
    target_weight_kg: Mapped[float] = mapped_column(Float, nullable=False)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class FoodScanLog(Base):
    """Saved food-scan meal log (Figma Scan Your Food history)."""

    __tablename__ = "food_scan_logs"
    __table_args__ = (
        Index("ix_food_scan_logs_client_id", "client_id"),
        Index("ix_food_scan_logs_client_logged", "client_id", "logged_at"),
        Index("ix_food_scan_logs_logged_at", "logged_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    title: Mapped[str] = mapped_column(String(200), nullable=False)
    tag: Mapped[str | None] = mapped_column(String(200), nullable=True)
    meal_type: Mapped[str] = mapped_column(String(16), nullable=False, default="snack")
    servings: Mapped[float] = mapped_column(Float, nullable=False, default=1.0)
    total_grams: Mapped[float] = mapped_column(Float, nullable=False, default=0.0)
    total_kcal: Mapped[float] = mapped_column(Float, nullable=False, default=0.0)
    protein_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    carbs_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fat_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fiber_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    sugar_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    # [{name, food_id?, label?, confidence?, grams, kcal, protein_g?, ...}]
    items_json: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    predicted_label: Mapped[str | None] = mapped_column(String(128), nullable=True)
    confidence: Mapped[float | None] = mapped_column(Float, nullable=True)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    logged_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class Recipe(Base):
    """Builtin or user-owned meal recipe (Figma Choose a Recipe / Your Meals)."""

    __tablename__ = "recipes"
    __table_args__ = (
        Index("ix_recipes_client_id", "client_id"),
        Index("ix_recipes_meal_type", "meal_type"),
        Index("ix_recipes_is_builtin", "is_builtin"),
        Index("ix_recipes_title", "title"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    # NULL client_id + is_builtin=true → shared catalog
    client_id: Mapped[str | None] = mapped_column(String(36), nullable=True)
    is_builtin: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    title: Mapped[str] = mapped_column(String(200), nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    meal_type: Mapped[str] = mapped_column(String(16), nullable=False, default="dinner")
    prep_minutes: Mapped[int | None] = mapped_column(Integer, nullable=True)
    servings: Mapped[float] = mapped_column(Float, nullable=False, default=1.0)
    calories_kcal: Mapped[float] = mapped_column(Float, nullable=False, default=0.0)
    protein_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    carbs_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fat_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fiber_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    ingredients: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    steps: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class MealPlanEntry(Base):
    """One meal slot on a client's plan date (Breakfast/Lunch/Snack/Dinner)."""

    __tablename__ = "meal_plan_entries"
    __table_args__ = (
        UniqueConstraint(
            "client_id", "plan_date", "meal_type", name="uq_meal_plan_slot"
        ),
        Index("ix_meal_plan_entries_client_id", "client_id"),
        Index("ix_meal_plan_entries_client_date", "client_id", "plan_date"),
        Index("ix_meal_plan_entries_recipe_id", "recipe_id"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    plan_date: Mapped[str] = mapped_column(String(10), nullable=False)  # YYYY-MM-DD
    meal_type: Mapped[str] = mapped_column(String(16), nullable=False)
    recipe_id: Mapped[int | None] = mapped_column(
        ForeignKey("recipes.id", ondelete="SET NULL"), nullable=True
    )
    # Snapshot so plan stays intact if recipe is deleted later
    title: Mapped[str] = mapped_column(String(200), nullable=False)
    calories_kcal: Mapped[float] = mapped_column(Float, nullable=False, default=0.0)
    protein_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    carbs_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fat_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    fiber_g: Mapped[float | None] = mapped_column(Float, nullable=True)
    ingredient_count: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    thumbnail_url: Mapped[str | None] = mapped_column(String(1024), nullable=True)
    source: Mapped[str] = mapped_column(String(16), nullable=False, default="recipe")
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class CoachConversation(Base):
    """AI Coach chat thread (Figma Recent Chat history)."""

    __tablename__ = "coach_conversations"
    __table_args__ = (
        Index("ix_coach_conversations_client_id", "client_id"),
        Index("ix_coach_conversations_client_updated", "client_id", "updated_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    title: Mapped[str] = mapped_column(String(200), nullable=False, default="New chat")
    preview: Mapped[str | None] = mapped_column(String(500), nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )

    messages: Mapped[list["CoachMessage"]] = relationship(
        back_populates="conversation",
        cascade="all, delete-orphan",
        order_by="CoachMessage.id",
        lazy="selectin",
    )


class CoachMessage(Base):
    """One user or assistant turn inside an AI Coach conversation."""

    __tablename__ = "coach_messages"
    __table_args__ = (
        Index("ix_coach_messages_conversation_id", "conversation_id"),
        Index("ix_coach_messages_created_at", "created_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    conversation_id: Mapped[int] = mapped_column(
        ForeignKey("coach_conversations.id", ondelete="CASCADE"), nullable=False
    )
    role: Mapped[str] = mapped_column(String(16), nullable=False)  # user | assistant
    content: Mapped[str] = mapped_column(Text, nullable=False)
    # thumbs: null | up | down
    feedback: Mapped[str | None] = mapped_column(String(8), nullable=True)
    refused: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    model: Mapped[str | None] = mapped_column(String(64), nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )

    conversation: Mapped[CoachConversation] = relationship(back_populates="messages")


class WaterLog(Base):
    """Daily water intake total (Figma Water card — one row per client per day)."""

    __tablename__ = "water_logs"
    __table_args__ = (
        UniqueConstraint("client_id", "log_date", name="uq_water_log_client_date"),
        Index("ix_water_logs_client_id", "client_id"),
        Index("ix_water_logs_client_date", "client_id", "log_date"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    log_date: Mapped[str] = mapped_column(String(10), nullable=False)  # YYYY-MM-DD
    intake_ml: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )


class WaterPrefs(Base):
    """Per-client water serving size, daily goal, and notification toggle."""

    __tablename__ = "water_prefs"
    __table_args__ = (
        UniqueConstraint("client_id", name="uq_water_prefs_client"),
        Index("ix_water_prefs_client_id", "client_id"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    serving_ml: Mapped[int] = mapped_column(Integer, nullable=False, default=250)
    goal_ml: Mapped[int] = mapped_column(Integer, nullable=False, default=2000)
    notifications_enabled: Mapped[bool] = mapped_column(
        Boolean, nullable=False, default=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class NutritionPrefs(Base):
    """Per-client daily calorie / macro goals for the Nutrition top card."""

    __tablename__ = "nutrition_prefs"
    __table_args__ = (
        UniqueConstraint("client_id", name="uq_nutrition_prefs_client"),
        Index("ix_nutrition_prefs_client_id", "client_id"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    calories_goal_kcal: Mapped[int] = mapped_column(Integer, nullable=False, default=2000)
    protein_goal_g: Mapped[float] = mapped_column(Float, nullable=False, default=150.0)
    carbs_goal_g: Mapped[float] = mapped_column(Float, nullable=False, default=200.0)
    fat_goal_g: Mapped[float] = mapped_column(Float, nullable=False, default=65.0)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class SleepLog(Base):
    """Completed sleep night (manual entry or tracked session)."""

    __tablename__ = "sleep_logs"
    __table_args__ = (
        UniqueConstraint("client_id", "sleep_date", name="uq_sleep_log_client_date"),
        Index("ix_sleep_logs_client_id", "client_id"),
        Index("ix_sleep_logs_client_sleep_date", "client_id", "sleep_date"),
        Index("ix_sleep_logs_bed_at", "bed_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    # Night started (ISO YYYY-MM-DD) — one completed log per client per night
    sleep_date: Mapped[str] = mapped_column(String(10), nullable=False)
    bed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    wake_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    duration_minutes: Mapped[int] = mapped_column(Integer, nullable=False)
    source: Mapped[str] = mapped_column(String(16), nullable=False, default="manual")
    quality: Mapped[str | None] = mapped_column(String(16), nullable=True)
    session_id: Mapped[int | None] = mapped_column(Integer, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class SleepSettings(Base):
    """Per-client bed/alarm timer prefs (device still fires the alarm locally)."""

    __tablename__ = "sleep_settings"
    __table_args__ = (
        UniqueConstraint("client_id", name="uq_sleep_settings_client"),
        Index("ix_sleep_settings_client_id", "client_id"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    # Local wall-clock HH:MM (24h) — phone applies timezone
    bed_time: Mapped[str] = mapped_column(String(5), nullable=False, default="22:00")
    alarm_time: Mapped[str] = mapped_column(String(5), nullable=False, default="06:30")
    repeat_mode: Mapped[str] = mapped_column(String(16), nullable=False, default="every_day")
    weekdays: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    sound_id: Mapped[str] = mapped_column(String(64), nullable=False, default="bright_sunrise")
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class SleepSession(Base):
    """In-progress Track Sleep session (resume after app kill)."""

    __tablename__ = "sleep_sessions"
    __table_args__ = (
        Index("ix_sleep_sessions_client_id", "client_id"),
        Index("ix_sleep_sessions_client_status", "client_id", "status"),
        Index("ix_sleep_sessions_started_at", "started_at"),
        # At most ONE active sleep session per client — partial unique index
        Index(
            "uq_sleep_sessions_one_active",
            "client_id",
            unique=True,
            postgresql_where=text("status = 'active'"),
            sqlite_where=text("status = 'active'"),
        ),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    client_id: Mapped[str] = mapped_column(String(36), nullable=False)
    status: Mapped[str] = mapped_column(String(16), nullable=False, default="active")
    started_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    ended_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    duration_seconds: Mapped[int | None] = mapped_column(Integer, nullable=True)
    quality: Mapped[str | None] = mapped_column(String(16), nullable=True)
    log_id: Mapped[int | None] = mapped_column(Integer, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )


class IdempotencyRecord(Base):
    """Cache successful create responses for Idempotency-Key retries (SQLite/Postgres)."""

    __tablename__ = "idempotency_records"
    __table_args__ = (
        UniqueConstraint(
            "scope", "client_id", "idem_key", name="uq_idempotency_scope_client_key"
        ),
        Index("ix_idempotency_expires_at", "expires_at"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    scope: Mapped[str] = mapped_column(String(64), nullable=False)
    idem_key: Mapped[str] = mapped_column(String(128), nullable=False)
    # "" = anonymous tenant (never NULL so the unique constraint is enforced everywhere)
    client_id: Mapped[str] = mapped_column(
        String(36), nullable=False, default="", server_default=""
    )
    status_code: Mapped[int] = mapped_column(Integer, nullable=False, default=201)
    response_json: Mapped[dict] = mapped_column(JSON, nullable=False)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, nullable=False
    )
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)


