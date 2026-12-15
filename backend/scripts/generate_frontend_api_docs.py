#!/usr/bin/env python3
"""Generate a frontend-friendly Word API guide for AI Fitness."""

from __future__ import annotations

from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
from docx.shared import Inches, Pt, RGBColor

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "AI_Fitness_Frontend_API_Guide.docx"


def _set_cell_shading(cell, hex_color: str) -> None:
    shading = OxmlElement("w:shd")
    shading.set(qn("w:fill"), hex_color)
    shading.set(qn("w:val"), "clear")
    cell._tePr = cell._tc.get_or_add_tcPr()
    cell._tc.get_or_add_tcPr().append(shading)


def add_heading_styled(doc: Document, text: str, level: int = 1) -> None:
    h = doc.add_heading(text, level=level)
    for run in h.runs:
        run.font.color.rgb = RGBColor(0x1A, 0x36, 0x5D)


def add_para(doc: Document, text: str, *, bold: bool = False, italic: bool = False) -> None:
    p = doc.add_paragraph()
    run = p.add_run(text)
    run.bold = bold
    run.italic = italic
    run.font.size = Pt(11)
    run.font.name = "Calibri"


def add_bullet(doc: Document, text: str, *, bold_prefix: str | None = None) -> None:
    p = doc.add_paragraph(style="List Bullet")
    if bold_prefix:
        r = p.add_run(bold_prefix)
        r.bold = True
        r.font.size = Pt(11)
        r.font.name = "Calibri"
        r2 = p.add_run(text)
        r2.font.size = Pt(11)
        r2.font.name = "Calibri"
    else:
        r = p.add_run(text)
        r.font.size = Pt(11)
        r.font.name = "Calibri"


def add_table(doc: Document, headers: list[str], rows: list[list[str]]) -> None:
    table = doc.add_table(rows=1 + len(rows), cols=len(headers))
    table.style = "Table Grid"
    hdr = table.rows[0].cells
    for i, h in enumerate(headers):
        hdr[i].text = h
        for p in hdr[i].paragraphs:
            for run in p.runs:
                run.bold = True
                run.font.size = Pt(10)
                run.font.name = "Calibri"
        _set_cell_shading(hdr[i], "1A365D")
        for p in hdr[i].paragraphs:
            for run in p.runs:
                run.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
    for r_idx, row in enumerate(rows):
        cells = table.rows[r_idx + 1].cells
        for c_idx, val in enumerate(row):
            cells[c_idx].text = val
            for p in cells[c_idx].paragraphs:
                for run in p.runs:
                    run.font.size = Pt(9)
                    run.font.name = "Calibri"
            if r_idx % 2 == 1:
                _set_cell_shading(cells[c_idx], "F7FAFC")
    doc.add_paragraph()


def add_endpoint(
    doc: Document,
    *,
    method: str,
    path: str,
    title: str,
    what: str,
    when: str,
    auth: str,
    send: list[str],
    receive: str,
    errors: list[str] | None = None,
    tips: list[str] | None = None,
) -> None:
    add_heading_styled(doc, f"{method}  {path}", level=3)
    add_para(doc, title, bold=True)
    add_bullet(doc, what, bold_prefix="What it does: ")
    add_bullet(doc, when, bold_prefix="When to call: ")
    add_bullet(doc, auth, bold_prefix="Auth needed: ")
    add_para(doc, "What to send", bold=True)
    for s in send:
        add_bullet(doc, s)
    add_para(doc, "What you get back", bold=True)
    add_bullet(doc, receive)
    if errors:
        add_para(doc, "Common errors", bold=True)
        for e in errors:
            add_bullet(doc, e)
    if tips:
        add_para(doc, "Frontend tips", bold=True)
        for t in tips:
            add_bullet(doc, t)
    doc.add_paragraph()


def build() -> Path:
    doc = Document()

    # Margins
    for section in doc.sections:
        section.top_margin = Inches(0.8)
        section.bottom_margin = Inches(0.8)
        section.left_margin = Inches(0.9)
        section.right_margin = Inches(0.9)

    title = doc.add_heading("AI Fitness — Frontend API Guide", level=0)
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    for run in title.runs:
        run.font.color.rgb = RGBColor(0x1A, 0x36, 0x5D)

    sub = doc.add_paragraph()
    sub.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = sub.add_run(
        "Simple guide for mobile / frontend engineers\n"
        "How to call every API — what to send, what you get, and when to use it"
    )
    r.italic = True
    r.font.size = Pt(12)

    meta = doc.add_paragraph()
    meta.alignment = WD_ALIGN_PARAGRAPH.CENTER
    m = meta.add_run("Base URL: your server host (example: https://api.yourdomain.com)\nInteractive docs: GET /docs (Swagger UI)")
    m.font.size = Pt(10)

    # ---------- INTRO ----------
    add_heading_styled(doc, "1. Quick start for frontend", level=1)
    add_para(
        doc,
        "This backend powers the fitness app: food search, calorie estimates, weight, "
        "sleep, water, meal plans, workouts, and AI Coach. Almost every private feature "
        "needs two things from the app: the shared app API key, and a stable device/user id.",
    )

    add_heading_styled(doc, "1.1 Headers you will use every day", level=2)
    add_table(
        doc,
        ["Header", "Do I need it?", "What is it?"],
        [
            [
                "X-API-Key",
                "For writes & expensive APIs",
                "Same value as API_KEY from backend .env. Put this in the app config (not Admin key).",
            ],
            [
                "Authorization",
                "Optional alternative",
                "Bearer <API_KEY> — same as X-API-Key. Use ONE of them, not both required.",
            ],
            [
                "X-Client-Id",
                "For private user data",
                "A UUID you generate once per install/user and store locally. Must match client_id in body/query.",
            ],
            [
                "Idempotency-Key",
                "Recommended on creates",
                "Any unique string per tap (UUID). Prevents double-create if the user retries.",
            ],
            [
                "X-Timezone",
                "Nice to have",
                "e.g. Asia/Karachi — so “today” for weight/water matches the user’s calendar day.",
            ],
            [
                "Content-Type",
                "JSON or multipart",
                "application/json for normal APIs; multipart/form-data for images & workout media.",
            ],
        ],
    )

    add_heading_styled(doc, "1.2 Auth in plain English", level=2)
    add_bullet(doc, "Public APIs (food search, workout catalog, health) — no key.", bold_prefix="")
    add_bullet(
        doc,
        "Private reads (my weight, my sleep, my meal plan) — send X-Client-Id that matches the user’s client_id.",
    )
    add_bullet(
        doc,
        "Writes / uploads / AI / predict — send X-API-Key (or Bearer) + matching X-Client-Id.",
    )
    add_bullet(
        doc,
        "Never put ADMIN_API_KEY in the mobile app. That key is server-only.",
        bold_prefix="Important: ",
    )
    add_para(
        doc,
        "Tip: On first launch, generate one UUID, save it (SecureStorage / Keychain), and reuse it forever as client_id + X-Client-Id.",
        italic=True,
    )

    add_heading_styled(doc, "1.3 HTTP status codes (cheat sheet)", level=2)
    add_table(
        doc,
        ["Code", "Meaning for UI"],
        [
            ["200", "OK — show data"],
            ["201", "Created — show success / refresh list"],
            ["204", "Deleted — remove item from UI, no JSON body"],
            ["401", "Missing/wrong API key or X-Client-Id — re-check headers"],
            ["404", "Not found — show empty state or “item gone”"],
            ["409", "Conflict — e.g. duplicate assessment, sleep session conflict"],
            ["413", "File too large"],
            ["422", "Validation error — show field message from detail"],
            ["429", "Too many requests / quota — ask user to wait"],
            ["500", "Server error — generic retry message"],
            ["503", "Model/service unavailable — “try again later”"],
        ],
    )

    add_heading_styled(doc, "1.4 Feature map (where to look)", level=2)
    add_table(
        doc,
        ["App screen / feature", "API group"],
        [
            ["Splash / load balancer checks", "System: /health, /ready"],
            ["Search food / food detail", "Foods"],
            ["Snap meal / classify image", "Prediction + Food scans"],
            ["Onboarding assessment", "Assessments"],
            ["Nutrition goals card", "Nutrition prefs"],
            ["Weight tracker", "Weight"],
            ["Water tracker", "Water"],
            ["Sleep tracker / alarm", "Sleep"],
            ["Meal planner & recipes", "Meal plans & Recipes"],
            ["Workout home / discover / custom", "Workouts + Catalog"],
            ["AI Coach chat", "AI Coach"],
        ],
    )

    # ---------- SYSTEM ----------
    add_heading_styled(doc, "2. System", level=1)
    add_para(doc, "Use these for monitoring and “is the app backend up?” — not for user screens.")

    add_endpoint(
        doc,
        method="GET",
        path="/health",
        title="Liveness check",
        what="Tells you if the process is healthy. Response is intentionally minimal (no secrets).",
        when="Load balancer / uptime monitors. Optional: show a “server busy” banner if degraded.",
        auth="None (public).",
        send=["No body. No auth headers."],
        receive='JSON: { "status": "ok" } or { "status": "degraded" }',
        tips=["Do not parse food_count or model paths — they are not returned anymore."],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/ready",
        title="Readiness check",
        what="True readiness: DB + model + foods must be ready.",
        when="Before heavy features on first open (optional).",
        auth="None (public).",
        send=["No body."],
        receive='200 { "status": "ready" } OR 503 { "status": "not_ready" }',
    )
    add_endpoint(
        doc,
        method="GET",
        path="/",
        title="HTML home page",
        what="Simple web UI page (not for mobile).",
        when="Browser only.",
        auth="None.",
        send=["N/A"],
        receive="HTML page",
    )

    # ---------- FOODS ----------
    add_heading_styled(doc, "3. Foods (nutrition catalog)", level=1)
    add_para(
        doc,
        "Public USDA food database. Perfect for search-as-you-type and food detail screens. No login needed.",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/foods/search",
        title="Search foods",
        what="Finds foods by name/category. Returns slim cards (id, name, calories per 100g).",
        when="User types in a search box.",
        auth="None (public). Rate limited.",
        send=[
            "Query: q (required, 1–128 chars) — search text",
            "Query: limit (optional, 1–50, default 20)",
        ],
        receive="Array of { id, name, category, classifier_label, is_approximate, calories_per_100g }",
        tips=[
            "Debounce input (300ms) to avoid rate limits.",
            "Use returned id for GET /api/foods/{id} or nutrition calculate.",
        ],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/foods/{food_id}",
        title="Food detail",
        what="Full nutrition breakdown for one food.",
        when="User opens a food from search results.",
        auth="None (public). Rate limited.",
        send=["Path: food_id (integer)"],
        receive="Food detail object with nutrients list / macros.",
        errors=["404 — food not found"],
    )

    # ---------- PREDICT ----------
    add_heading_styled(doc, "4. Image prediction (quick classify)", level=1)
    add_endpoint(
        doc,
        method="POST",
        path="/api/predict",
        title="Predict food from photo",
        what="Runs the on-device-style classifier on the server and returns top guesses, optionally matched to DB foods.",
        when="User takes/selects a meal photo for quick labels (lighter than full food-scan analyze flow).",
        auth="X-API-Key (or Bearer). Rate limited. X-Client-Id recommended for rate quota.",
        send=[
            "multipart/form-data field: file (JPG/PNG/WEBP)",
            "Headers: X-API-Key, optional X-Client-Id",
        ],
        receive="predictions[] with label, display_name, confidence, food_id, food_name, matched + disclaimer",
        errors=["401 missing key", "503 model unavailable", "413 file too large", "500 prediction failed"],
        tips=["Show top 3 suggestions; let user confirm before calculating nutrition."],
    )

    # ---------- NUTRITION ----------
    add_heading_styled(doc, "5. Nutrition calculate & goals", level=1)
    add_endpoint(
        doc,
        method="POST",
        path="/api/nutrition/calculate",
        title="Calculate macros for a serving",
        what="Converts per-100g nutrients into calories/protein/etc for grams or servings.",
        when="User picks a food and enters portion size.",
        auth="Rate limited (no ownership required for calculate).",
        send=["JSON body with food_id (or food identity) + grams / serving fields — follow Swagger schema NutritionCalculateRequest"],
        receive="Calculated macros + optional serving helpers",
        errors=["404 food not found"],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/nutrition/history",
        title="Global nutrition history (admin only)",
        what="Lists global prediction history — NOT a per-user mobile feed.",
        when="Do not use in the consumer app. Ops/admin tools only.",
        auth="ADMIN_API_KEY only",
        send=["Header with admin key"],
        receive="List of history items",
        tips=["Mobile apps should ignore this endpoint."],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/nutrition/prefs",
        title="Get daily calorie / macro goals",
        what="Resolves goals from saved prefs → assessment → defaults.",
        when="Nutrition top card / daily goals screen.",
        auth="X-Client-Id must match query client_id (API key if required for your env).",
        send=["Query: client_id (UUID)", "Header: X-Client-Id (same UUID)"],
        receive="NutritionPrefsOut — calories + macros goals",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/nutrition/prefs",
        title="Save daily goals",
        what="User edits calorie/macro targets.",
        when="Save on Nutrition goals form.",
        auth="X-API-Key + matching X-Client-Id",
        send=["JSON NutritionPrefsUpdateRequest including client_id"],
        receive="Updated prefs object",
    )

    # ---------- ASSESSMENTS ----------
    add_heading_styled(doc, "6. Onboarding assessment", level=1)
    add_endpoint(
        doc,
        method="POST",
        path="/api/assessments",
        title="Submit full fitness assessment (one shot)",
        what="Saves all Figma assessment answers (steps 1–9) and returns the analyzed plan (step 10).",
        when="Only after the user finishes the whole questionnaire locally — do NOT call per screen.",
        auth="X-API-Key + X-Client-Id matching payload.client_id",
        send=["JSON AssessmentCreateRequest (all answers + client_id)"],
        receive="201 AssessmentResponse with saved answers + plan analysis",
        errors=["409 — assessment already exists for this client_id", "422 validation"],
        tips=["Collect answers in local state; one POST at the end."],
    )

    # ---------- WEIGHT ----------
    add_heading_styled(doc, "7. Weight tracker", level=1)
    add_para(doc, "All weight APIs are private. Prefix: /api/weight")

    add_endpoint(
        doc,
        method="GET",
        path="/api/weight/progress",
        title="Weight progress card",
        what="Current weight, target, chart points, recent logs — one call for the home card.",
        when="Open Weight screen / pull-to-refresh.",
        auth="X-Client-Id == query client_id",
        send=["Query: client_id"],
        receive="WeightProgressResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/weight/logs",
        title="List weight logs",
        what="Paginated history, newest first.",
        when="“See all logs” / infinite scroll.",
        auth="Owner headers",
        send=["Query: client_id, optional limit, offset"],
        receive="WeightLogListResponse",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/weight/logs",
        title="Add or update today’s weight",
        what="Creates today’s log or updates if already logged today (timezone aware).",
        when="User taps Save on weigh-in.",
        auth="X-API-Key + X-Client-Id",
        send=[
            "JSON WeightLogCreateRequest (client_id, weight, …)",
            "Optional Idempotency-Key",
            "Optional X-Timezone",
        ],
        receive="201 if created, 200 if updated — WeightLogOut (check created flag)",
        errors=["429 quota exceeded", "422 invalid weight"],
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/weight/logs",
        title="Bulk delete weight logs",
        what="Deletes selected log ids owned by the client.",
        when="Select / select-all delete UI.",
        auth="Write + owner",
        send=["JSON { client_id, ids: number[] }"],
        receive="WeightLogBulkDeleteResponse (deleted count)",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/weight/target",
        title="Set target weight",
        what="Creates or updates the user’s goal weight.",
        when="Edit target screen.",
        auth="Write + owner",
        send=["JSON WeightTargetUpdateRequest"],
        receive="WeightTargetOut",
    )

    # ---------- WATER ----------
    add_heading_styled(doc, "8. Water tracker", level=1)
    add_para(doc, "Private water card APIs. Prefix: /api/water")

    add_endpoint(
        doc,
        method="GET",
        path="/api/water/day",
        title="Water day card",
        what="Intake, goal, glasses for a calendar day.",
        when="Nutrition Water card / Water screen.",
        auth="Owner",
        send=[
            "Query: client_id",
            "Query: date (optional, YYYY-MM-DD) — defaults to today in X-Timezone",
            "Header: X-Timezone recommended",
        ],
        receive="WaterDayOut",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/water/prefs",
        title="Get water preferences",
        what="Serving size (ml), daily goal, notification flags.",
        when="Open Edit Water settings.",
        auth="Owner",
        send=["Query: client_id"],
        receive="WaterPrefsOut (defaults if never saved)",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/water/prefs",
        title="Save water preferences",
        what="Update serving / goal / notifications.",
        when="Save on Edit Water.",
        auth="Write + owner",
        send=["JSON WaterPrefsUpdateRequest"],
        receive="WaterPrefsOut",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/water/adjust",
        title="+ / − water buttons",
        what="Increments or decrements intake by N servings.",
        when="User taps plus/minus on the water card.",
        auth="Write + owner",
        send=[
            "JSON WaterAdjustRequest (client_id, delta servings, optional date)",
            "Strongly recommended: Idempotency-Key (stops double taps)",
        ],
        receive="Updated WaterDayOut",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/water/intake",
        title="Set exact ml for the day",
        what="Custom Water Intake — absolute milliliters.",
        when="User types a custom amount.",
        auth="Write + owner",
        send=["JSON WaterIntakeSetRequest"],
        receive="WaterDayOut",
    )

    # ---------- SLEEP ----------
    add_heading_styled(doc, "9. Sleep tracker", level=1)
    add_para(doc, "Private sleep APIs (sounds catalog is public). Prefix: /api/sleep")

    add_endpoint(
        doc,
        method="GET",
        path="/api/sleep/overview",
        title="Sleep home",
        what="Analytics, timer settings snapshot, recent logs — one call for the sleep home UI.",
        when="Open Sleep tab.",
        auth="Owner",
        send=["Query: client_id"],
        receive="SleepOverviewResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/sleep/sounds",
        title="Alarm sound catalog",
        what="List of sound options for Set Alarm UI.",
        when="Open alarm sound picker.",
        auth="None (public, rate limited)",
        send=["No auth"],
        receive="SleepSoundOut[]",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/sleep/settings",
        title="Get bed / alarm settings",
        what="Stored timer preferences (device still fires alarms locally).",
        when="Open Set Alarm / settings.",
        auth="Owner",
        send=["Query: client_id"],
        receive="SleepSettingsOut",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/sleep/settings",
        title="Save bed / alarm settings",
        what="Persists preferred bed/wake/alarm config on server.",
        when="User saves alarm settings.",
        auth="Write + owner",
        send=["JSON SleepSettingsUpdateRequest"],
        receive="SleepSettingsOut",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/sleep/logs",
        title="List sleep logs",
        what="Paginated history.",
        when="History list screen.",
        auth="Owner",
        send=["Query: client_id, limit?, offset?"],
        receive="SleepLogListResponse",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/sleep/logs",
        title="Manual sleep entry",
        what="Upserts a log for the same sleep_date.",
        when="User enters sleep manually.",
        auth="Write + owner",
        send=["JSON SleepLogCreateRequest", "Optional Idempotency-Key"],
        receive="201/200 SleepLogOut",
        errors=["429 quota"],
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/sleep/logs/{log_id}",
        title="Delete one sleep log",
        what="Removes a single log owned by the client.",
        when="Swipe-to-delete.",
        auth="Write + owner",
        send=["Path log_id", "Query client_id"],
        receive="204 empty body",
        errors=["404 not found"],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/sleep/sessions/active",
        title="Resume Track Sleep",
        what="Returns the active in-progress session, or null.",
        when="App resume / open Track Sleep.",
        auth="Owner",
        send=["Query: client_id"],
        receive="SleepSessionOut or null",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/sleep/sessions/start",
        title="Start Track Sleep",
        what="Starts tracking. If already active, returns the existing session.",
        when="User taps Start Sleep.",
        auth="Write + owner",
        send=["JSON SleepSessionStartRequest"],
        receive="201 new, or 200 if already active",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/sleep/sessions/{session_id}/wake",
        title="Wake Up",
        what="Ends tracking and creates a sleep log.",
        when="User taps Wake Up.",
        auth="Write + owner",
        send=["Path session_id", "JSON SleepSessionWakeRequest"],
        receive="SleepSessionOut",
        errors=["404", "409 conflict"],
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/sleep/sessions/{session_id}/rate",
        title="How was your sleep?",
        what="Stores quality rating (Great / Good / Okay / Not Good / Bad).",
        when="After wake rating sheet.",
        auth="Write + owner",
        send=["Path session_id", "JSON SleepSessionRateRequest"],
        receive="SleepSessionOut",
    )

    # ---------- FOOD SCANS ----------
    add_heading_styled(doc, "10. Food scans (meal photo → log)", level=1)
    add_para(doc, "Two-step UX: analyze (draft) → user confirms → save log. Prefix: /api/food-scans")

    add_endpoint(
        doc,
        method="POST",
        path="/api/food-scans/analyze",
        title="Analyze food photo (does NOT save)",
        what="Returns a meal draft (items + macros estimate) for the confirm screen.",
        when="After user captures/selects a meal image.",
        auth="X-API-Key + X-Client-Id REQUIRED",
        send=["multipart file field", "Headers: X-API-Key, X-Client-Id"],
        receive="FoodScanAnalyzeResponse (draft)",
        errors=["401 missing X-Client-Id", "503 model down", "422 analyze failed"],
        tips=["Show editable draft; only call /logs when user confirms."],
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/food-scans/logs",
        title="Save food scan to history",
        what="Persists the confirmed meal.",
        when="User taps Add / Save on confirm screen.",
        auth="Write + owner",
        send=["JSON FoodScanLogCreateRequest", "Idempotency-Key recommended"],
        receive="201 FoodScanLogDetailOut",
        errors=["429 quota"],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/food-scans/logs",
        title="Food scan history (slim cards)",
        what="List for history UI. Empty list = show “No Records Found”.",
        when="Open Food Scan history.",
        auth="Owner",
        send=["Query: client_id, limit?, offset?"],
        receive="FoodScanLogListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/food-scans/logs/{log_id}",
        title="Food scan detail",
        what="Full macros + line items.",
        when="Tap a history card.",
        auth="Owner",
        send=["Path log_id", "Query client_id"],
        receive="FoodScanLogDetailOut",
        errors=["404"],
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/food-scans/logs",
        title="Bulk delete scans",
        what="Deletes selected history rows.",
        when="Select / select-all delete.",
        auth="Write + owner",
        send=["JSON { client_id, ids }"],
        receive="FoodScanBulkDeleteResponse",
    )

    # ---------- MEAL PLANS ----------
    add_heading_styled(doc, "11. Meal plans & recipes", level=1)

    add_endpoint(
        doc,
        method="GET",
        path="/api/meal-plans/day",
        title="Day meal planner",
        what="Nutrition card totals + breakfast/lunch/snack/dinner slots for one date.",
        when="Open Meal Plan for a day.",
        auth="Owner",
        send=["Query: client_id", "Query: date (YYYY-MM-DD)"],
        receive="MealPlanDayResponse",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/meal-plans/entries",
        title="Add meal into a slot",
        what="Adds recipe or custom meal into a day slot (upserts that slot).",
        when="User picks a recipe / custom meal for Breakfast etc.",
        auth="Write + owner",
        send=["JSON MealPlanEntryCreateRequest", "Idempotency-Key optional"],
        receive="201 MealPlanSlotOut",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/meal-plans/entries/from-scan",
        title="Add food-scan draft to plan",
        what="“Add to meal” from a food scan draft into a plan slot.",
        when="From scan confirm → meal planner.",
        auth="Write + owner",
        send=["JSON MealPlanEntryFromScanRequest"],
        receive="201 MealPlanSlotOut",
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/meal-plans/entries/{entry_id}",
        title="Remove meal from slot",
        what="Clears that plan entry.",
        when="User removes a meal from the day.",
        auth="Write + owner",
        send=["Path entry_id", "Query client_id (see Swagger)"],
        receive="204",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/recipes",
        title="Recipe catalog",
        what="Builtin recipes + the user’s recipes.",
        when="Choose a Recipe screen.",
        auth="Owner (to include “yours”)",
        send=["Query: client_id (+ any filters from Swagger)"],
        receive="RecipeListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/recipes/mine",
        title="Your Meals only",
        what="User-created recipes.",
        when="Your Meals tab.",
        auth="Owner",
        send=["Query: client_id"],
        receive="RecipeListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/recipes/{recipe_id}",
        title="Recipe detail",
        what="Ingredients, macros, instructions.",
        when="Open recipe.",
        auth="Owner for private recipes; builtins readable when allowed",
        send=["Path recipe_id", "Query client_id when private"],
        receive="RecipeDetailOut",
        errors=["404", "403 forbidden"],
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/recipes",
        title="Create Your Own Meal",
        what="Creates a custom recipe owned by the client.",
        when="Save custom meal form.",
        auth="Write + owner",
        send=["JSON RecipeCreateRequest", "Idempotency-Key recommended"],
        receive="201 RecipeDetailOut",
        errors=["429 quota"],
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/recipes/{recipe_id}",
        title="Delete Your Meal",
        what="Deletes a custom recipe (not builtins).",
        when="Delete on Your Meals.",
        auth="Write + owner",
        send=["Path recipe_id", "Query client_id"],
        receive="204",
    )

    # ---------- WORKOUTS ----------
    add_heading_styled(doc, "12. Workouts", level=1)
    add_para(doc, "Prefix for top-card & custom workouts: /api/workouts")

    add_endpoint(
        doc,
        method="POST",
        path="/api/workouts/media",
        title="Upload thumbnail / video to S3",
        what="Uploads media and returns public URLs (never raw S3 keys).",
        when="Before/while creating a workout that needs media.",
        auth="X-API-Key + X-Client-Id required",
        send=["multipart fields: thumbnail and/or video"],
        receive="MediaUploadResponse with public URLs",
        tips=["Validate file type/size on client first; server also validates."],
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/workouts",
        title="Create top-card workout",
        what="Creates a featured/top-card workout with optional media (multipart).",
        when="Admin/creator flow for top cards (or app create flow if enabled).",
        auth="Write + owner",
        send=["multipart: JSON payload field + optional media files — see Swagger"],
        receive="201 WorkoutResponse",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/workouts/{workout_id}",
        title="Update top-card workout",
        what="Updates fields and optionally replaces media.",
        when="Edit workout.",
        auth="Write + owner of that workout",
        send=["Path workout_id", "multipart payload"],
        receive="WorkoutResponse",
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/workouts/{workout_id}",
        title="Delete workout",
        what="Deletes workout and its S3 media.",
        when="Delete action.",
        auth="Write + owner",
        send=["Path workout_id", "ownership headers / client_id as required by Swagger"],
        receive="204",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workouts/home",
        title="Workout home feed",
        what="Focus chips, pick-for-you, warmups sections.",
        when="Open Workouts tab.",
        auth="Public catalog sections (rate limited)",
        send=["Usually no client_id required for catalog home"],
        receive="WorkoutHomeResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workouts/discover",
        title="Discover / browse workouts",
        what="Filter catalog by category, focus, or search.",
        when="Browse / search workouts.",
        auth="Public",
        send=["Query: category?, focus?, q?, limit?"],
        receive="WorkoutCardOut[]",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/workouts/custom",
        title="Create Your Own workout",
        what="Builds a custom workout from exercise library ids.",
        when="Create custom workout flow.",
        auth="Write + owner",
        send=["JSON CustomWorkoutCreateRequest"],
        receive="201 WorkoutResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workouts/custom/mine",
        title="My custom workouts",
        what="Lists custom workouts for the user.",
        when="My Workouts list.",
        auth="Owner",
        send=["Query: client_id, limit?"],
        receive="WorkoutCardOut[]",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workouts",
        title="List top-card workouts (slim)",
        what="Slim cards for lists. Use GET by id for full detail.",
        when="Top cards carousel/list.",
        auth="Optional client_id filter + ownership rules for private rows",
        send=["Query: client_id?, limit?, offset?"],
        receive="WorkoutListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workouts/{workout_id}",
        title="Workout detail",
        what="Full workout including media URLs and exercises.",
        when="Open workout detail / player setup.",
        auth="Public for catalog; owner required for private custom",
        send=["Path workout_id", "client headers when private"],
        receive="WorkoutResponse",
    )

    # ---------- CATALOG / SESSIONS ----------
    add_heading_styled(doc, "13. Exercise library, prefs & sessions", level=1)

    add_endpoint(
        doc,
        method="GET",
        path="/api/focus-areas",
        title="Focus area chips",
        what="Chest, Abs, Back, Arms, Legs (etc.) for filters.",
        when="Workout home chips.",
        auth="Public",
        send=["None"],
        receive="FocusAreaOut[]",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/exercises",
        title="Exercise library",
        what="Search/filter exercises to build custom workouts.",
        when="Add exercise picker.",
        auth="Public",
        send=["Query: focus?, q?, limit?, offset?"],
        receive="ExerciseListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/exercises/{exercise_id}",
        title="Exercise instruction detail",
        what="How-to content for one exercise.",
        when="Tap exercise info.",
        auth="Public",
        send=["Path exercise_id"],
        receive="ExerciseDetailOut",
        errors=["404"],
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workout-music",
        title="Workout music tracks",
        what="Background music options for workout settings.",
        when="Music picker.",
        auth="Public",
        send=["None"],
        receive="WorkoutMusicOut[]",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/workout-prefs",
        title="Get workout player prefs",
        what="Saved player preferences for the user.",
        when="Open workout settings.",
        auth="Owner",
        send=["Query: client_id"],
        receive="WorkoutPrefsOut",
    )
    add_endpoint(
        doc,
        method="PUT",
        path="/api/workout-prefs",
        title="Save workout player prefs",
        what="Persists music / player options.",
        when="Save settings.",
        auth="Write + owner",
        send=["JSON WorkoutPrefsUpdateRequest"],
        receive="WorkoutPrefsOut",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/workout-sessions/start",
        title="Start Exercise session",
        what="Begins a timed/tracked workout session.",
        when="User taps Start Exercise.",
        auth="Write + owner",
        send=["JSON WorkoutSessionStartRequest"],
        receive="201 WorkoutSessionOut",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/workout-sessions/{session_id}/complete",
        title="Complete workout session",
        what="Marks session finished and stores summary fields.",
        when="User finishes workout.",
        auth="Write + owner",
        send=["Path session_id", "JSON WorkoutSessionCompleteRequest"],
        receive="WorkoutSessionOut",
    )

    # ---------- AI COACH ----------
    add_heading_styled(doc, "14. AI Coach", level=1)
    add_para(doc, "Prefix: /api/ai-coach — fitness-only chat powered by OpenAI on the server.")

    add_endpoint(
        doc,
        method="GET",
        path="/api/ai-coach/home",
        title="AI Coach landing",
        what="Greeting + suggested workout plan prompts.",
        when="Open AI Coach tab (before chatting).",
        auth="Public (rate limited)",
        send=["None"],
        receive="CoachHomeResponse",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/ai-coach/chat",
        title="Send chat message",
        what="Creates a new conversation or continues an existing one. Returns assistant reply.",
        when="User sends a message.",
        auth="Write + owner (expensive — stricter rate limits)",
        send=["JSON CoachChatRequest (client_id, message, optional conversation_id)"],
        receive="201 CoachChatResponse (conversation + messages)",
        tips=["Show typing indicator; request can take several seconds.", "Reuse conversation_id for thread continuity."],
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/ai-coach/messages/{message_id}/regenerate",
        title="Regenerate assistant reply",
        what="Asks the model again for the same user turn.",
        when="User taps Regenerate.",
        auth="Write + owner",
        send=["Path message_id", "JSON CoachRegenerateRequest"],
        receive="CoachMessageOut",
    )
    add_endpoint(
        doc,
        method="POST",
        path="/api/ai-coach/messages/{message_id}/feedback",
        title="Thumbs up / down",
        what="Stores feedback on an assistant message.",
        when="User rates a reply.",
        auth="Write + owner",
        send=["Path message_id", "JSON CoachFeedbackRequest"],
        receive="CoachMessageOut",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/ai-coach/conversations",
        title="Recent chats list",
        what="Conversation list for Recent Chat screen.",
        when="Open chat history.",
        auth="Owner",
        send=["Query: client_id, limit?, offset?"],
        receive="CoachConversationListResponse",
    )
    add_endpoint(
        doc,
        method="GET",
        path="/api/ai-coach/conversations/{conversation_id}",
        title="Conversation detail / preview",
        what="Full thread + share_text for sharing.",
        when="Open a past chat.",
        auth="Owner",
        send=["Path conversation_id", "Query client_id"],
        receive="CoachConversationDetailOut",
    )
    add_endpoint(
        doc,
        method="DELETE",
        path="/api/ai-coach/conversations/{conversation_id}",
        title="Delete conversation",
        what="Removes a Recent Chat thread.",
        when="Swipe delete.",
        auth="Write + owner",
        send=["Path conversation_id", "Query client_id"],
        receive="204",
    )

    # ---------- PRACTICAL ----------
    add_heading_styled(doc, "15. Frontend checklist", level=1)
    add_bullet(doc, "Generate & persist one client UUID per install.")
    add_bullet(doc, "Attach X-API-Key on writes / predict / analyze / AI chat.")
    add_bullet(doc, "Always send X-Client-Id equal to body/query client_id for private data.")
    add_bullet(doc, "Use Idempotency-Key on create buttons (weight, water +/-, scans, recipes, chat).")
    add_bullet(doc, "Send X-Timezone for weight/water “today”.")
    add_bullet(doc, "Debounce search; handle 429 with a friendly wait message.")
    add_bullet(doc, "For images: compress on device; respect max upload size.")
    add_bullet(doc, "Prefer Swagger at /docs while integrating — schemas are the source of truth for JSON fields.")

    add_heading_styled(doc, "16. Example request (private write)", level=1)
    add_para(doc, "Headers example:", bold=True)
    add_para(
        doc,
        "X-API-Key: <your-app-api-key>\n"
        "X-Client-Id: 550e8400-e29b-41d4-a716-446655440000\n"
        "Idempotency-Key: 9f1c2b3a-....\n"
        "X-Timezone: Asia/Karachi\n"
        "Content-Type: application/json",
    )
    add_para(
        doc,
        "Remember: X-API-Key and Authorization Bearer are alternatives for the same app key. "
        "X-Client-Id is not a secret from .env — it is your app-generated user/device id.",
        italic=True,
    )

    footer = doc.add_paragraph()
    footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
    fr = footer.add_run(
        "\n— End of guide —\n"
        "If a field name differs slightly, trust live Swagger (/docs) for exact JSON property names."
    )
    fr.font.size = Pt(9)
    fr.italic = True

    OUT.parent.mkdir(parents=True, exist_ok=True)
    doc.save(OUT)
    return OUT


if __name__ == "__main__":
    path = build()
    print(f"Wrote {path}")
