"""Rule-based plan analysis from a completed assessment (Figma step 10).

Deterministic, CPU-only, no external AI APIs. Suitable for high QPS.
"""

from __future__ import annotations

from app.config import Settings, get_settings
from app.schemas.assessment import (
    DIET_PREFERENCE_LABELS,
    FITNESS_GOAL_LABELS,
    AssessmentCreateRequest,
    DietPreference,
    FitnessGoal,
    Gender,
    MacroTargets,
    PlanAnalysis,
    SleepQuality,
    WeeklyDayPlan,
    WeightUnit,
)


def weight_to_kg(weight: float, unit: WeightUnit) -> float:
    if unit == WeightUnit.KG:
        return round(weight, 2)
    return round(weight * 0.45359237, 2)


def _activity_factor(commitment_days: int, experience: bool) -> float:
    # Maps weekly commitment (+ experience) to a TDEE multiplier
    base = {
        1: 1.2,
        2: 1.375,
        3: 1.375,
        4: 1.55,
        5: 1.55,
        6: 1.725,
        7: 1.725,
    }.get(commitment_days, 1.375)
    if experience and commitment_days >= 4:
        base = min(base + 0.05, 1.9)
    return base


def _bmr(weight_kg: float, height_cm: float, age: int, gender: Gender) -> float:
    # Mifflin–St Jeor
    if gender == Gender.MALE:
        return 10 * weight_kg + 6.25 * height_cm - 5 * age + 5
    return 10 * weight_kg + 6.25 * height_cm - 5 * age - 161


def _calorie_adjustment(goal: FitnessGoal) -> int:
    return {
        FitnessGoal.LOSE_WEIGHT: -400,
        FitnessGoal.GET_BULKS: 300,
        FitnessGoal.GAIN_ENDURANCE: 100,
        FitnessGoal.TRY_AI_COACH: 0,
        FitnessGoal.JUST_TRYING: 0,
    }[goal]


def _sleep_recovery_notes(sleep: SleepQuality) -> list[str]:
    return {
        SleepQuality.EXCELLENT: [
            "Sleep looks strong — keep 7–9 hours to support recovery.",
        ],
        SleepQuality.GREAT: [
            "Good sleep baseline. Protect a consistent bedtime around training days.",
        ],
        SleepQuality.NORMAL: [
            "Aim for at least 7 hours on training nights to improve recovery.",
        ],
        SleepQuality.BAD: [
            "Limited sleep — prefer moderate intensity and extra rest days.",
            "Avoid late high-caffeine sessions when possible.",
        ],
        SleepQuality.INSOMNIAC: [
            "Very low sleep reported — prioritize recovery over volume.",
            "Keep sessions shorter and skip max-effort days until sleep improves.",
            "This is not medical advice; consider speaking with a clinician if insomnia persists.",
        ],
    }[sleep]


def _nutrition_notes(diet: DietPreference, goal: FitnessGoal) -> list[str]:
    notes = {
        DietPreference.PLANT_BASED: [
            "Plant-based plan: emphasize legumes, tofu/tempeh, and protein-rich grains.",
        ],
        DietPreference.TRADITIONAL: [
            "Traditional/fruit-forward pattern: balance fruit with protein at each meal.",
        ],
        DietPreference.SPECIALIZED: [
            "Specialized diet (paleo/keto-style): keep protein high; adjust carbs to your protocol.",
        ],
        DietPreference.CARBO_DIET: [
            "Higher-carb preference: place most carbs around workouts for energy.",
        ],
    }[diet]
    if goal == FitnessGoal.LOSE_WEIGHT:
        notes.append("Slight calorie deficit — favor high-volume vegetables and lean protein.")
    elif goal == FitnessGoal.GET_BULKS:
        notes.append("Surplus calories — add an extra protein-rich meal or shake.")
    elif goal == FitnessGoal.GAIN_ENDURANCE:
        notes.append("Support endurance with carbs before longer sessions.")
    return notes


def _limitation_filters(limitations: list[str]) -> tuple[list[str], list[str]]:
    """Return (applied notes, exercise focus exclusions hints)."""
    notes: list[str] = []
    avoid: list[str] = []
    joined = " ".join(limitations).casefold()

    checks = [
        ("back", "Modify spinal loading; prefer supported rows and avoid heavy spinal flexion.", "heavy deadlifts / toe-touches"),
        ("knee", "Reduce high-impact jumping; prefer cycling, swimming, or step-ups as tolerated.", "box jumps / deep unassisted squats"),
        ("arthritis", "Favor controlled ROM and longer warm-ups; stop at pain (not just fatigue).", "ballistic plyometrics"),
        ("asthma", "Allow extended warm-up; keep intervals moderate and track breathing.", "all-out sprints without warm-up"),
        ("shoulder", "Limit overhead pressing volume; emphasize scapular stability.", "heavy overhead press"),
        ("obesity", "Start with low-impact cardio and joint-friendly strength work.", "high-impact running intervals"),
    ]
    for key, note, avoid_item in checks:
        if key in joined:
            notes.append(note)
            avoid.append(avoid_item)

    if limitations and not notes:
        notes.append(
            "Custom limitations noted — scale any movement that aggravates symptoms."
        )
    return notes, avoid


def _split_and_schedule(
    days: int,
    goal: FitnessGoal,
    experience: bool,
    sleep: SleepQuality,
) -> tuple[str, str, int, list[WeeklyDayPlan], list[str]]:
    difficulty = "beginner" if not experience else "intermediate"
    if sleep in (SleepQuality.BAD, SleepQuality.INSOMNIAC):
        difficulty = "beginner"

    session_minutes = 35 if not experience else 45
    if sleep == SleepQuality.INSOMNIAC:
        session_minutes = min(session_minutes, 30)

    if days <= 3:
        split = "Full Body"
        focuses = ["Full body strength", "Full body + cardio", "Full body mobility"]
    elif days == 4:
        split = "Upper / Lower"
        focuses = ["Upper body", "Lower body", "Upper body", "Lower body + core"]
    elif days == 5:
        split = "Push / Pull / Legs"
        focuses = ["Push", "Pull", "Legs", "Push + core", "Pull + conditioning"]
    else:
        split = "PPL + Active Recovery"
        focuses = [
            "Push",
            "Pull",
            "Legs",
            "Push",
            "Pull",
            "Legs or conditioning",
            "Active recovery / walk",
        ][:days]

    if goal == FitnessGoal.GAIN_ENDURANCE:
        focuses = [f"{f} + endurance block" for f in focuses]
        split = f"{split} + Cardio"
        session_minutes += 10
    elif goal == FitnessGoal.LOSE_WEIGHT:
        focuses = [f"{f} (fat-loss density)" for f in focuses]
    elif goal == FitnessGoal.GET_BULKS:
        focuses = [f"{f} (hypertrophy)" for f in focuses]
        session_minutes += 5

    intensity = "moderate"
    if experience and sleep in (SleepQuality.EXCELLENT, SleepQuality.GREAT):
        intensity = "moderate-high"
    if sleep in (SleepQuality.BAD, SleepQuality.INSOMNIAC):
        intensity = "low-moderate"

    schedule = [
        WeeklyDayPlan(
            day=i + 1,
            focus=focuses[i] if i < len(focuses) else "Active recovery",
            intensity=intensity,
            notes="Rest or light walk if sore" if "recovery" in focuses[i].casefold() else None,
        )
        for i in range(days)
    ]

    exercise_focus = {
        FitnessGoal.LOSE_WEIGHT: [
            "Compound lifts",
            "Metabolic finishers",
            "Low-impact cardio",
        ],
        FitnessGoal.GET_BULKS: [
            "Progressive overload compounds",
            "Isolation accessories",
            "Adequate rest between sets",
        ],
        FitnessGoal.GAIN_ENDURANCE: [
            "Zone 2 cardio",
            "Circuit strength",
            "Mobility",
        ],
        FitnessGoal.TRY_AI_COACH: [
            "Balanced strength",
            "Habit building",
            "Form practice",
        ],
        FitnessGoal.JUST_TRYING: [
            "Foundational movement patterns",
            "Light cardio",
            "Consistency over intensity",
        ],
    }[goal]

    return split, difficulty, session_minutes, schedule, exercise_focus


def analyze_plan(
    payload: AssessmentCreateRequest,
    settings: Settings | None = None,
) -> PlanAnalysis:
    settings = settings or get_settings()
    weight_kg = weight_to_kg(payload.weight, payload.weight_unit)
    height_cm = (
        settings.assessment_default_height_cm_male
        if payload.gender == Gender.MALE
        else settings.assessment_default_height_cm_female
    )

    bmr = _bmr(weight_kg, height_cm, payload.age, payload.gender)
    tdee = bmr * _activity_factor(
        payload.commitment_days, payload.previous_fitness_experience
    )
    calories = int(round(tdee + _calorie_adjustment(payload.fitness_goal)))
    calories = max(1200, calories) if payload.gender == Gender.FEMALE else max(1500, calories)

    protein = round(weight_kg * settings.assessment_protein_g_per_kg, 1)
    fat_kcal = calories * settings.assessment_fat_calorie_ratio
    fat = round(fat_kcal / 9.0, 1)
    carb_kcal = max(calories - (protein * 4) - fat_kcal, 0)
    carbs = round(carb_kcal / 4.0, 1)

    split, difficulty, minutes, schedule, exercise_focus = _split_and_schedule(
        payload.commitment_days,
        payload.fitness_goal,
        payload.previous_fitness_experience,
        payload.sleep_quality,
    )
    lim_notes, avoid = _limitation_filters(payload.physical_limitations)
    if avoid:
        exercise_focus = exercise_focus + [f"Avoid / modify: {a}" for a in avoid]

    goal_label = FITNESS_GOAL_LABELS[payload.fitness_goal]
    plan_name = {
        FitnessGoal.LOSE_WEIGHT: "Fat-Loss Starter Plan",
        FitnessGoal.GET_BULKS: "Muscle-Building Starter Plan",
        FitnessGoal.GAIN_ENDURANCE: "Endurance Builder Plan",
        FitnessGoal.TRY_AI_COACH: "AI Coach Balanced Plan",
        FitnessGoal.JUST_TRYING: "Explore Fitness Plan",
    }[payload.fitness_goal]

    summary = (
        f"Based on your goal “{goal_label}”, {payload.commitment_days}x/week commitment, "
        f"{'experienced' if payload.previous_fitness_experience else 'beginner'} level, "
        f"and {DIET_PREFERENCE_LABELS[payload.diet_preference]} preference, "
        f"we built a {difficulty} {split.lower()} plan (~{minutes} min/session)."
    )

    return PlanAnalysis(
        plan_name=plan_name,
        summary=summary,
        difficulty=difficulty,
        weekly_days=payload.commitment_days,
        workout_split=split,
        estimated_session_minutes=minutes,
        calorie_target_kcal=calories,
        macros=MacroTargets(
            calories_kcal=calories,
            protein_g=protein,
            carbohydrates_g=carbs,
            fat_g=fat,
        ),
        weekly_schedule=schedule,
        exercise_focus=exercise_focus,
        nutrition_notes=_nutrition_notes(payload.diet_preference, payload.fitness_goal),
        recovery_notes=_sleep_recovery_notes(payload.sleep_quality) + lim_notes,
        limitations_applied=list(payload.physical_limitations),
    )
