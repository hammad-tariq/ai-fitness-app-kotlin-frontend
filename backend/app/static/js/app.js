(() => {
  "use strict";

  const state = {
    file: null,
    predictions: [],
    selectedFoodId: null,
    selectedFoodName: null,
    predictedLabel: null,
    confidence: null,
    servings: [],
  };

  const els = {
    dropzone: document.getElementById("dropzone"),
    dropzoneInner: document.getElementById("dropzone-inner"),
    fileInput: document.getElementById("file-input"),
    preview: document.getElementById("preview"),
    btnPredict: document.getElementById("btn-predict"),
    btnReset: document.getElementById("btn-reset"),
    loader: document.getElementById("loader"),
    errorMsg: document.getElementById("error-msg"),
    resultsSection: document.getElementById("results-section"),
    predictionList: document.getElementById("prediction-list"),
    foodSearch: document.getElementById("food-search"),
    btnSearch: document.getElementById("btn-search"),
    searchResults: document.getElementById("search-results"),
    selectedFood: document.getElementById("selected-food"),
    servingSelect: document.getElementById("serving-select"),
    servingGrams: document.getElementById("serving-grams"),
    servingCount: document.getElementById("serving-count"),
    btnCalculate: document.getElementById("btn-calculate"),
    nutritionBlock: document.getElementById("nutrition-block"),
    nutritionDisclaimer: document.getElementById("nutrition-disclaimer"),
    macroGrid: document.getElementById("macro-grid"),
    breakdown: document.getElementById("breakdown"),
  };

  function showError(msg) {
    els.errorMsg.textContent = msg;
    els.errorMsg.classList.remove("hidden");
  }

  function clearError() {
    els.errorMsg.textContent = "";
    els.errorMsg.classList.add("hidden");
  }

  function setFile(file) {
    if (!file) return;
    const okTypes = ["image/jpeg", "image/png", "image/webp"];
    if (!okTypes.includes(file.type) && !/\.(jpe?g|png|webp)$/i.test(file.name)) {
      showError("Unsupported file type. Use JPG, PNG, or WEBP.");
      return;
    }
    state.file = file;
    clearError();
    const url = URL.createObjectURL(file);
    els.preview.src = url;
    els.preview.classList.remove("hidden");
    els.dropzoneInner.classList.add("hidden");
    els.btnPredict.disabled = false;
    els.btnReset.disabled = false;
  }

  function resetAll() {
    state.file = null;
    state.predictions = [];
    state.selectedFoodId = null;
    state.selectedFoodName = null;
    state.predictedLabel = null;
    state.confidence = null;
    state.servings = [];
    els.fileInput.value = "";
    els.preview.src = "";
    els.preview.classList.add("hidden");
    els.dropzoneInner.classList.remove("hidden");
    els.btnPredict.disabled = true;
    els.btnReset.disabled = true;
    els.btnCalculate.disabled = true;
    els.resultsSection.classList.add("hidden");
    els.nutritionBlock.classList.add("hidden");
    els.predictionList.innerHTML = "";
    els.searchResults.innerHTML = "";
    els.selectedFood.textContent = "No food selected yet.";
    els.foodSearch.value = "";
    clearError();
  }

  els.dropzone.addEventListener("click", () => els.fileInput.click());
  els.dropzone.addEventListener("keydown", (e) => {
    if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      els.fileInput.click();
    }
  });
  els.fileInput.addEventListener("change", () => {
    if (els.fileInput.files?.[0]) setFile(els.fileInput.files[0]);
  });

  ["dragenter", "dragover"].forEach((evt) => {
    els.dropzone.addEventListener(evt, (e) => {
      e.preventDefault();
      els.dropzone.classList.add("dragover");
    });
  });
  ["dragleave", "drop"].forEach((evt) => {
    els.dropzone.addEventListener(evt, (e) => {
      e.preventDefault();
      els.dropzone.classList.remove("dragover");
    });
  });
  els.dropzone.addEventListener("drop", (e) => {
    const file = e.dataTransfer?.files?.[0];
    if (file) setFile(file);
  });

  els.btnReset.addEventListener("click", resetAll);

  async function predict() {
    if (!state.file) return;
    clearError();
    els.loader.classList.remove("hidden");
    els.btnPredict.disabled = true;
    els.nutritionBlock.classList.add("hidden");

    const form = new FormData();
    form.append("file", state.file);

    try {
      const res = await fetch("/api/predict", { method: "POST", body: form });
      const data = await res.json();
      if (!res.ok) {
        const detail = data.detail;
        const msg =
          typeof detail === "object"
            ? detail.message || JSON.stringify(detail)
            : detail || "Prediction failed.";
        throw new Error(msg);
      }
      state.predictions = data.predictions || [];
      renderPredictions();
      els.resultsSection.classList.remove("hidden");
      // Auto-select top match if linked to nutrition DB
      const top = state.predictions[0];
      if (top?.food_id) {
        await selectFood(top.food_id, top.food_name || top.display_name, {
          label: top.label,
          confidence: top.confidence,
        });
      }
    } catch (err) {
      showError(err.message || String(err));
    } finally {
      els.loader.classList.add("hidden");
      els.btnPredict.disabled = !state.file;
    }
  }

  els.btnPredict.addEventListener("click", predict);

  function renderPredictions() {
    els.predictionList.innerHTML = "";
    if (!state.predictions.length) {
      els.predictionList.innerHTML =
        "<li class='hint'>No predictions returned.</li>";
      return;
    }
    state.predictions.forEach((p, idx) => {
      const li = document.createElement("li");
      li.className = "prediction-item";
      li.innerHTML = `
        <span class="pred-name">${escapeHtml(p.display_name)}</span>
        <span class="confidence">${(p.confidence * 100).toFixed(1)}%</span>
        <span class="pred-meta">${
          p.matched
            ? `Matched: ${escapeHtml(p.food_name)}`
            : "No exact nutrition match — search to correct"
        }</span>
      `;
      li.addEventListener("click", async () => {
        document
          .querySelectorAll(".prediction-item")
          .forEach((el) => el.classList.remove("selected"));
        li.classList.add("selected");
        if (p.food_id) {
          await selectFood(p.food_id, p.food_name || p.display_name, {
            label: p.label,
            confidence: p.confidence,
          });
        } else {
          els.foodSearch.value = p.display_name;
          await searchFoods();
          state.predictedLabel = p.label;
          state.confidence = p.confidence;
        }
      });
      if (idx === 0) li.classList.add("selected");
      els.predictionList.appendChild(li);
    });
  }

  async function selectFood(foodId, name, meta = {}) {
    state.selectedFoodId = foodId;
    state.selectedFoodName = name;
    if (meta.label) state.predictedLabel = meta.label;
    if (meta.confidence != null) state.confidence = meta.confidence;
    els.selectedFood.textContent = `Selected: ${name}`;
    els.btnCalculate.disabled = false;

    try {
      const res = await fetch(`/api/foods/${foodId}`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.detail || "Could not load food.");
      state.servings = data.common_servings || [];
      fillServings(state.servings);
      if (data.is_approximate) {
        els.selectedFood.textContent += " (approximate / mixed dish)";
      }
    } catch (err) {
      showError(err.message);
    }
  }

  function fillServings(servings) {
    els.servingSelect.innerHTML = "";
    const list =
      servings && servings.length
        ? servings
        : [
            { label: "100 g", grams: 100 },
            { label: "Medium (200 g)", grams: 200 },
            { label: "Large (300 g)", grams: 300 },
          ];
    list.forEach((s) => {
      const opt = document.createElement("option");
      opt.value = String(s.grams);
      opt.textContent = s.label;
      els.servingSelect.appendChild(opt);
    });
    els.servingGrams.value = list[0]?.grams ?? 200;
  }

  els.servingSelect.addEventListener("change", () => {
    els.servingGrams.value = els.servingSelect.value;
    maybeRecalculate();
  });

  els.servingGrams.addEventListener("input", () => maybeRecalculate());
  els.servingCount.addEventListener("input", () => maybeRecalculate());

  let recalcTimer = null;
  function maybeRecalculate() {
    if (!state.selectedFoodId || els.nutritionBlock.classList.contains("hidden")) {
      return;
    }
    clearTimeout(recalcTimer);
    recalcTimer = setTimeout(calculateNutrition, 250);
  }

  async function searchFoods() {
    const q = els.foodSearch.value.trim();
    if (!q) return;
    clearError();
    try {
      const res = await fetch(`/api/foods/search?q=${encodeURIComponent(q)}`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.detail || "Search failed.");
      els.searchResults.innerHTML = "";
      if (!data.length) {
        els.searchResults.innerHTML =
          "<li class='hint'>No foods found. Try a different name.</li>";
        return;
      }
      data.forEach((f) => {
        const li = document.createElement("li");
        li.className = "search-item";
        const cal =
          f.calories_per_100g != null
            ? `${f.calories_per_100g} kcal/100g`
            : "calories unknown";
        li.innerHTML = `
          <span class="pred-name">${escapeHtml(f.name)}</span>
          <span class="pred-meta">${escapeHtml(cal)}${
            f.is_approximate ? " · approximate" : ""
          }</span>
        `;
        li.addEventListener("click", async () => {
          document
            .querySelectorAll(".search-item")
            .forEach((el) => el.classList.remove("selected"));
          li.classList.add("selected");
          await selectFood(f.id, f.name);
        });
        els.searchResults.appendChild(li);
      });
    } catch (err) {
      showError(err.message);
    }
  }

  els.btnSearch.addEventListener("click", searchFoods);
  els.foodSearch.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      searchFoods();
    }
  });

  async function calculateNutrition() {
    if (!state.selectedFoodId) return;
    clearError();
    const grams = Number(els.servingGrams.value);
    const count = Number(els.servingCount.value);
    if (!(grams > 0) || !(count > 0)) {
      showError("Enter a valid serving weight and count.");
      return;
    }

    try {
      const res = await fetch("/api/nutrition/calculate", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          food_id: state.selectedFoodId,
          serving_weight_grams: grams,
          serving_count: count,
          predicted_label: state.predictedLabel,
          confidence: state.confidence,
          save_history: true,
        }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.detail || "Calculation failed.");
      renderNutrition(data);
    } catch (err) {
      showError(err.message);
    }
  }

  els.btnCalculate.addEventListener("click", calculateNutrition);

  function renderNutrition(data) {
    els.nutritionBlock.classList.remove("hidden");
    els.nutritionDisclaimer.textContent = data.disclaimer || "";

    const macros = [
      { key: "calories_kcal", label: "Calories", unit: "kcal" },
      { key: "protein_g", label: "Protein", unit: "g" },
      { key: "carbohydrates_g", label: "Carbs", unit: "g" },
      { key: "fat_g", label: "Fat", unit: "g" },
      { key: "fiber_g", label: "Fiber", unit: "g" },
      { key: "sugar_g", label: "Sugar", unit: "g" },
    ];

    els.macroGrid.innerHTML = macros
      .map((m) => {
        const val = data[m.key];
        const missing = val == null;
        return `
          <div class="macro">
            <div class="label">${m.label}</div>
            <div class="value ${missing ? "missing" : ""}">
              ${missing ? "Unknown" : `${val} ${m.unit}`}
            </div>
          </div>
        `;
      })
      .join("");

    const b = data.breakdown || {};
    const notes = (b.notes || []).map((n) => `<li>${escapeHtml(n)}</li>`).join("");
    const formulas = (data.nutrients || [])
      .filter((n) => n.formula)
      .map((n) => `<li><code>${escapeHtml(n.formula)}</code></li>`)
      .join("");

    els.breakdown.innerHTML = `
      <p><strong>${escapeHtml(data.food_name)}</strong>
      · ${b.total_weight_grams} g total
      ${data.is_approximate ? " · approximate match" : ""}</p>
      <p>Method: ${escapeHtml(b.method || "per_100g_scaling")}</p>
      <p>${escapeHtml(b.formula || "")}</p>
      <p>Calculation breakdown:</p>
      <ul>${formulas || "<li>No nutrient formulas available.</li>"}</ul>
      ${notes ? `<p>Notes:</p><ul>${notes}</ul>` : ""}
    `;
  }

  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  fillServings([]);
})();
