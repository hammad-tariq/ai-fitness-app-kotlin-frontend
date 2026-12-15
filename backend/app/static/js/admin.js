(() => {
  const STORAGE_KEY = "ai_fitness_admin_key";
  const PUBLISHER_KEY = "ai_fitness_admin_publisher_id";

  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

  function uuid() {
    if (crypto.randomUUID) return crypto.randomUUID();
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      const v = c === "x" ? r : (r & 0x3) | 0x8;
      return v.toString(16);
    });
  }

  function getAdminKey() {
    return sessionStorage.getItem(STORAGE_KEY) || "";
  }
  function setAdminKey(key) {
    sessionStorage.setItem(STORAGE_KEY, key);
  }
  function clearAdminKey() {
    sessionStorage.removeItem(STORAGE_KEY);
  }

  function getPublisherId() {
    let id = localStorage.getItem(PUBLISHER_KEY);
    if (!id) {
      id = uuid();
      localStorage.setItem(PUBLISHER_KEY, id);
    }
    return id;
  }

  function showStatus(el, type, message) {
    if (!el) return;
    el.className = `status ${type}`;
    el.textContent = message;
    el.classList.remove("hidden");
  }

  function escapeHtml(s) {
    return String(s)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function mediaCell({ thumb, videoUrl, exerciseId }) {
    const hasVideo = Boolean(videoUrl) || Boolean(exerciseId);
    if (!thumb && !hasVideo) {
      return `<td class="media-empty">—</td>`;
    }
    const attrs = [];
    if (videoUrl) attrs.push(`data-video-url="${escapeHtml(videoUrl)}"`);
    if (exerciseId) attrs.push(`data-video-ex="${exerciseId}"`);
    const cls = `thumb-btn${hasVideo ? " has-video" : ""}${thumb ? "" : " thumb-placeholder"}`;
    const title = hasVideo ? "Play video" : "No video";
    const inner = thumb
      ? `<img src="${escapeHtml(thumb)}" alt="" loading="lazy" decoding="async" />`
      : "▶";
    return `<td><button type="button" class="${cls}" ${attrs.join(
      " "
    )} title="${title}" ${hasVideo ? "" : "disabled"}>${inner}</button></td>`;
  }

  function closeVideoModal() {
    const modal = $("#video-modal");
    const player = $("#video-player");
    if (!modal || !player) return;
    player.pause();
    player.removeAttribute("src");
    player.load();
    modal.classList.add("hidden");
    modal.setAttribute("aria-hidden", "true");
    $("#video-modal-empty").classList.add("hidden");
    player.classList.remove("hidden");
  }

  async function openVideoModal({ url, exerciseId }) {
    const modal = $("#video-modal");
    const player = $("#video-player");
    const empty = $("#video-modal-empty");
    if (!modal || !player) return;

    player.pause();
    player.removeAttribute("src");
    player.load();
    empty.classList.add("hidden");
    player.classList.remove("hidden");

    let videoUrl = url || "";
    if (!videoUrl && exerciseId) {
      const { res, data } = await api(`/api/exercises/${exerciseId}`);
      if (res.ok && data && data.video_url) {
        videoUrl = data.video_url;
      }
    }

    modal.classList.remove("hidden");
    modal.setAttribute("aria-hidden", "false");

    if (!videoUrl) {
      player.classList.add("hidden");
      empty.classList.remove("hidden");
      return;
    }

    // Set src only on click — no preload until then
    player.preload = "none";
    player.src = videoUrl;
    try {
      await player.play();
    } catch {
      // Autoplay may be blocked; controls still available
    }
  }

  async function api(path, { method = "GET", headers = {}, body } = {}) {
    const key = getAdminKey();
    const res = await fetch(path, {
      method,
      headers: {
        ...(key ? { "X-API-Key": key } : {}),
        ...headers,
      },
      body,
    });
    let data = null;
    const ct = res.headers.get("content-type") || "";
    if (ct.includes("application/json")) {
      data = await res.json().catch(() => null);
    } else if (res.status !== 204) {
      data = await res.text().catch(() => null);
    }
    return { res, data };
  }

  function xhrForm(url, form, { headers = {}, onProgress } = {}) {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      xhr.open("POST", url);
      Object.entries(headers).forEach(([k, v]) => xhr.setRequestHeader(k, v));
      if (xhr.upload && onProgress) {
        xhr.upload.onprogress = onProgress;
      }
      xhr.onload = () => {
        let parsed = null;
        try {
          parsed = JSON.parse(xhr.responseText);
        } catch {
          parsed = xhr.responseText;
        }
        resolve({
          ok: xhr.status >= 200 && xhr.status < 300,
          status: xhr.status,
          data: parsed,
        });
      };
      xhr.onerror = () => reject(new Error("Network error while uploading."));
      xhr.send(form);
    });
  }

  async function verifyAdminKey(key) {
    const res = await fetch("/api/nutrition/history?limit=1", {
      headers: { "X-API-Key": key },
    });
    if (res.status === 401 || res.status === 403) {
      return { ok: false, message: "Invalid ADMIN_API_KEY." };
    }
    return { ok: true };
  }

  function navigate(page) {
    $$(".nav-btn").forEach((b) =>
      b.classList.toggle("active", b.dataset.page === page)
    );
    $$(".page-panel").forEach((p) => {
      p.classList.toggle("hidden", p.id !== `page-${page}`);
    });
    if (page === "workouts-list") refreshWorkouts();
    if (page === "workouts-create") loadExercisePicker();
    if (page === "exercises-list") refreshExercises();
  }

  function setAuthedUI(authed) {
    $("#login-view").classList.toggle("hidden", authed);
    $("#app-view").classList.toggle("hidden", !authed);
    if (authed) {
      $("#publisher-id").textContent = getPublisherId();
      navigate("home");
    }
  }

  // ---------- Exercises ----------

  async function loadExercisePicker() {
    const box = $("#exercise-picker");
    if (!box) return;
    box.innerHTML = "<p class='field-hint'>Loading…</p>";
    const { res, data } = await api("/api/exercises?limit=200");
    if (!res.ok) {
      box.innerHTML = `<p class="field-hint">${escapeHtml(
        (data && data.detail) || "Could not load exercises."
      )}</p>`;
      return;
    }
    const items = (data && data.items) || [];
    if (!items.length) {
      box.innerHTML =
        "<p class='field-hint'>No exercises yet. Create some under Exercises → Create exercise.</p>";
      return;
    }
    box.innerHTML = items
      .map(
        (ex) => `
      <label class="picker-item">
        <input type="checkbox" name="pick_ex" value="${ex.id}" />
        <span>
          <strong>${escapeHtml(ex.name)}</strong>
          <div class="meta">#${ex.id} · ${escapeHtml(ex.focus_label || ex.focus)} · ${
          ex.sets_reps_display || ""
        } · ${ex.duration_seconds}s</div>
        </span>
      </label>`
      )
      .join("");
  }

  async function refreshExercises() {
    const tbody = $("#exercise-list-body");
    const status = $("#exercise-list-status");
    if (!tbody) return;
    tbody.innerHTML = "";
    showStatus(status, "info", "Loading exercises…");
    const { res, data } = await api("/api/exercises?limit=200");
    if (!res.ok) {
      showStatus(status, "err", (data && data.detail) || "Failed to load.");
      return;
    }
    const items = (data && data.items) || [];
    if (!items.length) {
      showStatus(status, "info", "Library is empty.");
      return;
    }
    status.classList.add("hidden");
    tbody.innerHTML = items
      .map(
        (ex) => `
      <tr>
        ${mediaCell({
          thumb: ex.thumbnail_url,
          videoUrl: ex.video_url,
        })}
        <td class="mono">${ex.id}</td>
        <td><strong>${escapeHtml(ex.name)}</strong></td>
        <td>${escapeHtml(ex.focus_label || ex.focus || "")}</td>
        <td>${escapeHtml(ex.sets_reps_display || "")}</td>
        <td class="actions">
          <button type="button" class="btn btn-danger btn-sm" data-del-ex="${ex.id}">Delete</button>
        </td>
      </tr>`
      )
      .join("");
  }

  async function createExercise(ev) {
    ev.preventDefault();
    const status = $("#exercise-status");
    const btn = $("#btn-create-exercise");
    const progress = $("#exercise-progress");
    const bar = progress.querySelector("span");
    try {
      btn.disabled = true;
      progress.classList.remove("hidden");
      bar.style.width = "20%";
      showStatus(status, "info", "Saving exercise…");

      const form = new FormData();
      form.append("name", $("#e-name").value.trim());
      form.append("focus", $("#e-focus").value);
      form.append("default_sets", $("#e-sets").value || "3");
      form.append("default_reps", $("#e-reps").value || "12");
      form.append("duration_seconds", $("#e-duration").value || "30");
      form.append("equipment", $("#e-equipment").value);
      form.append("instructions", $("#e-instructions").value);
      form.append("focus_areas", $("#e-focus-areas").value);
      form.append("common_mistakes", $("#e-mistakes").value);
      form.append("breathing_tips", $("#e-breathing").value);
      const thumb = $("#e-thumbnail").files[0];
      const video = $("#e-video").files[0];
      if (thumb) form.append("thumbnail", thumb, thumb.name);
      if (video) form.append("video", video, video.name);

      const result = await xhrForm("/api/admin/exercises", form, {
        headers: { "X-API-Key": getAdminKey() },
        onProgress: (e) => {
          if (e.lengthComputable) {
            bar.style.width = `${20 + Math.round((e.loaded / e.total) * 70)}%`;
          }
        },
      });
      bar.style.width = "100%";
      if (!result.ok) {
        const detail = result.data && result.data.detail;
        throw new Error(
          typeof detail === "string" ? detail : JSON.stringify(detail || result.data)
        );
      }
      showStatus(status, "ok", `Saved exercise #${result.data.id}: “${result.data.name}”.`);
      $("#exercise-form").reset();
      $("#e-focus").value = "full_body";
      $("#e-sets").value = "3";
      $("#e-reps").value = "12";
      $("#e-duration").value = "30";
      navigate("exercises-list");
    } catch (err) {
      showStatus(status, "err", err.message || String(err));
    } finally {
      btn.disabled = false;
      setTimeout(() => progress.classList.add("hidden"), 600);
    }
  }

  async function deleteExercise(id) {
    if (!confirm(`Delete exercise #${id} from the library?`)) return;
    const { res, data } = await api(`/api/admin/exercises/${id}`, { method: "DELETE" });
    if (!res.ok) {
      alert((data && data.detail) || "Delete failed.");
      return;
    }
    refreshExercises();
  }

  // ---------- Workouts ----------

  function selectedExerciseIds() {
    return $$('#exercise-picker input[name="pick_ex"]:checked').map((el) =>
      Number(el.value)
    );
  }

  async function refreshWorkouts() {
    const tbody = $("#workout-list-body");
    const status = $("#workout-list-status");
    if (!tbody) return;
    tbody.innerHTML = "";
    showStatus(status, "info", "Loading workouts…");
    const publisher = getPublisherId();
    const { res, data } = await api(
      `/api/workouts?client_id=${encodeURIComponent(publisher)}&limit=50`,
      { headers: { "X-Client-Id": publisher } }
    );
    if (!res.ok) {
      showStatus(status, "err", (data && data.detail) || "Failed to load workouts.");
      return;
    }
    const items = (data && data.items) || [];
    if (!items.length) {
      showStatus(status, "info", "No workouts yet for this publisher id.");
      return;
    }
    status.classList.add("hidden");
    tbody.innerHTML = items
      .map(
        (w) => `
      <tr>
        ${mediaCell({
          thumb: w.thumbnail_url,
          videoUrl: w.video_url,
        })}
        <td class="mono">${w.id}</td>
        <td><strong>${escapeHtml(w.title)}</strong></td>
        <td>${w.duration_minutes || "?"} min</td>
        <td>${w.calories_kcal || "?"} kcal</td>
        <td class="actions">
          <button type="button" class="btn btn-danger btn-sm" data-del-w="${w.id}">Delete</button>
        </td>
      </tr>`
      )
      .join("");
  }

  async function createWorkout(ev) {
    ev.preventDefault();
    const status = $("#workout-status");
    const btn = $("#btn-create-workout");
    const progress = $("#workout-progress");
    const bar = progress.querySelector("span");
    const publisher = getPublisherId();
    const key = getAdminKey();

    try {
      const ids = selectedExerciseIds();
      if (!ids.length) throw new Error("Select at least one exercise from the library.");

      btn.disabled = true;
      progress.classList.remove("hidden");
      bar.style.width = "15%";
      showStatus(status, "info", "Creating workout from selected exercises…");

      const customBody = {
        client_id: publisher,
        title: $("#w-title").value.trim(),
        exercise_ids: ids,
        settings: {
          mute: false,
          auto_counting_enabled: false,
          rest_timer_seconds: Number($("#w-rest").value) || 30,
          countdown_seconds: Number($("#w-countdown").value) || 10,
          background_music: {},
        },
      };
      if (!customBody.title) throw new Error("Title is required.");

      const created = await api("/api/workouts/custom", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Client-Id": publisher,
          "Idempotency-Key": uuid(),
        },
        body: JSON.stringify(customBody),
      });
      if (!created.res.ok) {
        const detail = created.data && created.data.detail;
        throw new Error(
          typeof detail === "string" ? detail : JSON.stringify(detail || created.data)
        );
      }
      bar.style.width = "45%";
      const workoutId = created.data.id;

      const form = new FormData();
      form.append(
        "payload",
        JSON.stringify({
          duration_minutes: Number($("#w-duration").value),
          calories_kcal: Number($("#w-calories").value),
          category: $("#w-category").value.trim() || null,
        })
      );
      const thumb = $("#w-thumbnail").files[0];
      const video = $("#w-video").files[0];
      if (thumb) form.append("thumbnail", thumb, thumb.name);
      if (video) form.append("video", video, video.name);

      showStatus(status, "info", "Uploading cover media / updating details…");
      const updated = await new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        xhr.open("PUT", `/api/workouts/${workoutId}`);
        xhr.setRequestHeader("X-API-Key", key);
        xhr.setRequestHeader("X-Client-Id", publisher);
        xhr.upload.onprogress = (e) => {
          if (e.lengthComputable) {
            bar.style.width = `${45 + Math.round((e.loaded / e.total) * 50)}%`;
          }
        };
        xhr.onload = () => {
          let parsed = null;
          try {
            parsed = JSON.parse(xhr.responseText);
          } catch {
            parsed = xhr.responseText;
          }
          resolve({
            ok: xhr.status >= 200 && xhr.status < 300,
            status: xhr.status,
            data: parsed,
          });
        };
        xhr.onerror = () => reject(new Error("Network error on update."));
        xhr.send(form);
      });
      if (!updated.ok) {
        const detail = updated.data && updated.data.detail;
        throw new Error(
          `Workout #${workoutId} was created, but update failed: ` +
            (typeof detail === "string" ? detail : JSON.stringify(detail || updated.data))
        );
      }

      bar.style.width = "100%";
      showStatus(
        status,
        "ok",
        `Created workout #${workoutId}: “${created.data.title}” with ${ids.length} exercise(s).`
      );
      $("#workout-form").reset();
      $("#w-duration").value = "25";
      $("#w-calories").value = "400";
      $("#w-rest").value = "30";
      $("#w-countdown").value = "10";
      navigate("workouts-list");
    } catch (err) {
      showStatus(status, "err", err.message || String(err));
    } finally {
      btn.disabled = false;
      setTimeout(() => progress.classList.add("hidden"), 700);
    }
  }

  async function deleteWorkout(id) {
    if (!confirm(`Delete workout #${id}?`)) return;
    const publisher = getPublisherId();
    const { res, data } = await api(`/api/workouts/${id}`, {
      method: "DELETE",
      headers: { "X-Client-Id": publisher },
    });
    if (!res.ok) {
      alert((data && data.detail) || "Delete failed.");
      return;
    }
    refreshWorkouts();
  }

  function wire() {
    $("#login-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const key = $("#admin-key").value.trim();
      const status = $("#login-status");
      if (!key) {
        showStatus(status, "err", "Enter ADMIN_API_KEY.");
        return;
      }
      showStatus(status, "info", "Checking key…");
      const result = await verifyAdminKey(key);
      if (!result.ok) {
        showStatus(status, "err", result.message);
        return;
      }
      setAdminKey(key);
      setAuthedUI(true);
    });

    $("#btn-logout").addEventListener("click", () => {
      clearAdminKey();
      setAuthedUI(false);
      $("#admin-key").value = "";
    });

    $$(".nav-btn, .nav-jump").forEach((btn) => {
      btn.addEventListener("click", () => {
        const page = btn.dataset.page;
        if (page) navigate(page);
      });
    });

    $("#workout-form").addEventListener("submit", createWorkout);
    $("#exercise-form").addEventListener("submit", createExercise);
    $("#btn-reload-exercises").addEventListener("click", loadExercisePicker);
    $("#btn-refresh-workouts").addEventListener("click", refreshWorkouts);
    $("#btn-refresh-exercises").addEventListener("click", refreshExercises);

    $("#workout-list-body").addEventListener("click", (e) => {
      const del = e.target.closest("[data-del-w]");
      if (del) {
        deleteWorkout(del.getAttribute("data-del-w"));
        return;
      }
      const thumb = e.target.closest(".thumb-btn.has-video");
      if (thumb) {
        openVideoModal({ url: thumb.getAttribute("data-video-url") });
      }
    });
    $("#exercise-list-body").addEventListener("click", (e) => {
      const del = e.target.closest("[data-del-ex]");
      if (del) {
        deleteExercise(del.getAttribute("data-del-ex"));
        return;
      }
      const thumb = e.target.closest(".thumb-btn.has-video");
      if (thumb) {
        openVideoModal({ url: thumb.getAttribute("data-video-url") });
      }
    });

    $$("[data-close-video]").forEach((el) => {
      el.addEventListener("click", closeVideoModal);
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && !$("#video-modal").classList.contains("hidden")) {
        closeVideoModal();
      }
    });

    if (getAdminKey()) setAuthedUI(true);
    else setAuthedUI(false);
  }

  document.addEventListener("DOMContentLoaded", wire);
})();
