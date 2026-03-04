function qs(id) {
  return document.getElementById(id);
}

function getQueryParam(name) {
  const params = new URLSearchParams(window.location.search);
  return params.get(name) || "";
}

function showQueryMessages() {
  const error = getQueryParam("error");
  const success = getQueryParam("success");
  const mail = getQueryParam("mail");
  const devCode = getQueryParam("devCode");
  const email = getQueryParam("email");
  const box = qs("queryMsg");
  const mailBox = qs("mailStatusMsg");
  const devCodeBox = qs("devCodeMsg");
  if (!box) return;
  if (error) {
    box.className = "msg error";
    box.textContent = decodeURIComponent(error);
    box.classList.remove("hidden");
  } else if (success) {
    box.className = "msg success";
    box.textContent = decodeURIComponent(success);
    box.classList.remove("hidden");
  }

  if (mailBox && mail) {
    if (mail === "sent") {
      mailBox.className = "msg success";
      mailBox.textContent = "Email delivery: verification mail sent successfully.";
    } else if (mail === "queued") {
      mailBox.className = "msg info";
      mailBox.textContent = "Email delivery: request queued. Email may take a moment to arrive.";
    } else {
      mailBox.className = "msg info";
      mailBox.textContent = "Email delivery: SMTP not active or failed. Check Tomcat logs for the verification code (dev mode).";
    }
    mailBox.classList.remove("hidden");
  }

  if (devCodeBox && devCode) {
    devCodeBox.className = "msg info";
    devCodeBox.textContent = `Verification code (dev fallback): ${decodeURIComponent(devCode)}`;
    devCodeBox.classList.remove("hidden");
    if (qs("verifyCode")) qs("verifyCode").value = decodeURIComponent(devCode);
  }

  if (devCodeBox && !devCode && mail && mail !== "sent" && email) {
    fetch(`api/dev-code?email=${encodeURIComponent(email)}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (!data || !data.ok || !data.code) return;
        devCodeBox.className = "msg info";
        devCodeBox.textContent = `Verification code (dev fallback): ${data.code}`;
        devCodeBox.classList.remove("hidden");
        if (qs("verifyCode")) qs("verifyCode").value = data.code;
      })
      .catch(() => {});
  }
}

async function formPost(url, data) {
  const body = new URLSearchParams(data);
  const res = await fetch(url, { method: "POST", body });
  if (!res.ok) {
    throw new Error(await res.text());
  }
  const type = res.headers.get("content-type") || "";
  return type.includes("application/json") ? res.json() : res.text();
}

let notificationState = {};
let timerSeconds = 0;
let timerInterval = null;
let targetSeconds = 0;
let activeTaskId = "";
let taskTimes = {};
let currentAutoTheme = "night";
let pageMsgTimer = null;
let activeSubjectTab = "semester";

function getTodayKey() {
  const d = new Date();
  const mm = String(d.getMonth() + 1).padStart(2, "0");
  const dd = String(d.getDate()).padStart(2, "0");
  return `${d.getFullYear()}-${mm}-${dd}`;
}

function loadTaskTimes() {
  const raw = localStorage.getItem(`studyflow_task_times_${getTodayKey()}`);
  taskTimes = raw ? JSON.parse(raw) : {};
}

function saveTaskTimes() {
  localStorage.setItem(`studyflow_task_times_${getTodayKey()}`, JSON.stringify(taskTimes));
}

function formatDuration(seconds) {
  const h = String(Math.floor(seconds / 3600)).padStart(2, "0");
  const m = String(Math.floor((seconds % 3600) / 60)).padStart(2, "0");
  const s = String(seconds % 60).padStart(2, "0");
  return `${h}:${m}:${s}`;
}

function refreshTaskTimeUi(prefix) {
  const sel = qs(prefix + "Task");
  const stats = qs(prefix + "TaskStats");
  if (!sel || !stats) return;
  const tid = sel.value || "";
  const sec = Number(taskTimes[tid] || 0);
  stats.textContent = `Task time: ${formatDuration(sec)}`;
}

function parseHHMM(str) {
  if (!str || !str.includes(":")) return null;
  const [h, m] = str.split(":").map(Number);
  if (Number.isNaN(h) || Number.isNaN(m)) return null;
  return h * 60 + m;
}

function notify(title, body) {
  if (!("Notification" in window)) return;
  if (Notification.permission === "granted") {
    new Notification(title, { body });
  }
}

function pageMessage(text, type) {
  const el = qs("pageMessage");
  if (!el) return;
  el.className = `msg ${type || "success"}`;
  el.textContent = text;
  el.classList.remove("hidden");
  clearTimeout(pageMsgTimer);
  pageMsgTimer = setTimeout(() => el.classList.add("hidden"), 2800);
}

function runReminderChecks(tasks) {
  const now = new Date();
  const minutes = now.getHours() * 60 + now.getMinutes();

  tasks.forEach((t) => {
    if (t.status !== "pending") return;
    const key = String(t.id);
    const reminder = parseHHMM(t.reminderTime);
    if (reminder == null) return;
    if (!notificationState[key]) notificationState[key] = { first: false, second: false, missed: false };
    const st = notificationState[key];

    if (minutes >= reminder && !st.first) {
      notify("StudyFlow Task Reminder", `Time for: ${t.title}`);
      st.first = true;
    }
    if (minutes >= reminder + 10 && !st.second) {
      notify("Second Reminder", `Still pending: ${t.title}`);
      st.second = true;
    }
    if (minutes >= reminder + 20 && !st.missed) {
      st.missed = true;
      markTaskMissed(t.id);
      notify("Task Marked Missed", `${t.title} missed. Streak may reset.`);
    }
  });
}

function startNotificationPermission() {
  if ("Notification" in window && Notification.permission === "default") {
    Notification.requestPermission();
  }
}

function renderTimer() {
  const el = qs("timerDisplay") || qs("fullTimerDisplay");
  if (!el) return;
  el.textContent = formatDuration(timerSeconds);
}

function timerStart() {
  if (timerInterval) return;
  timerInterval = setInterval(() => {
    timerSeconds += 1;
    if (activeTaskId) {
      taskTimes[activeTaskId] = Number(taskTimes[activeTaskId] || 0) + 1;
      saveTaskTimes();
      refreshTaskTimeUi("widget");
      refreshTaskTimeUi("full");
    }
    renderTimer();
    if (targetSeconds > 0 && timerSeconds >= targetSeconds) {
      notify("Focus Timer Complete", "Your configured focus timer has finished.");
      clearInterval(timerInterval);
      timerInterval = null;
    }
  }, 1000);
}

function timerPause() {
  clearInterval(timerInterval);
  timerInterval = null;
}

function timerReset() {
  timerPause();
  timerSeconds = 0;
  renderTimer();
}

function setPresetMinutes(prefix, minutes) {
  const target = qs(prefix + "Target");
  if (target) {
    target.value = String(minutes);
  }
  targetSeconds = minutes * 60;
  timerSeconds = 0;
  renderTimer();
}

function bindPomodoro(prefix) {
  const pomo = qs(prefix + "Pomodoro");
  const shortBreak = qs(prefix + "ShortBreak");
  const longBreak = qs(prefix + "LongBreak");
  if (pomo) pomo.onclick = () => setPresetMinutes(prefix, 25);
  if (shortBreak) shortBreak.onclick = () => setPresetMinutes(prefix, 5);
  if (longBreak) longBreak.onclick = () => setPresetMinutes(prefix, 15);
}

function bindTimer(prefix) {
  const start = qs(prefix + "Start");
  const pause = qs(prefix + "Pause");
  const reset = qs(prefix + "Reset");
  const target = qs(prefix + "Target");
  const taskSel = qs(prefix + "Task");

  if (start) start.onclick = () => {
    if (taskSel) activeTaskId = taskSel.value || "";
    targetSeconds = target && target.value ? Number(target.value) * 60 : 0;
    timerStart();
  };
  if (pause) pause.onclick = timerPause;
  if (reset) reset.onclick = timerReset;
  if (taskSel) taskSel.onchange = () => refreshTaskTimeUi(prefix);
  bindPomodoro(prefix);
}

function populateTaskSelectors(tasks) {
  ["widgetTask", "fullTask"].forEach((id) => {
    const sel = qs(id);
    if (!sel) return;
    const old = sel.value;
    sel.innerHTML = "<option value=''>General Focus (no task)</option>";
    tasks.forEach((t) => {
      const opt = document.createElement("option");
      opt.value = String(t.id);
      opt.textContent = t.title;
      sel.appendChild(opt);
    });
    sel.value = old && [...sel.options].some((o) => o.value === old) ? old : "";
    refreshTaskTimeUi(id === "widgetTask" ? "widget" : "full");
  });
}

function applyTheme(themeChoice) {
  const body = document.body;
  body.classList.remove("theme-morning", "theme-afternoon", "theme-evening", "theme-night");
  const selected = themeChoice === "auto" ? currentAutoTheme : themeChoice;
  body.classList.add("theme-" + selected);
  localStorage.setItem("studyflow_theme_choice", themeChoice);
}

function initThemeSelect() {
  const select = qs("themeSelect");
  if (!select) return;
  select.onchange = () => applyTheme(select.value);
}

function setAuthPageDefaults() {
  const verifyEmail = qs("verifyEmail");
  const resendEmail = qs("resendEmail");
  const resetEmail = qs("resetEmail");
  const resetToken = qs("resetToken");
  const emailFromQuery = getQueryParam("email");
  const tokenFromQuery = getQueryParam("token");

  if (verifyEmail && emailFromQuery) verifyEmail.value = emailFromQuery;
  if (resendEmail && emailFromQuery) resendEmail.value = emailFromQuery;
  if (resetEmail && emailFromQuery) resetEmail.value = emailFromQuery;
  if (resetToken && tokenFromQuery) resetToken.value = tokenFromQuery;
}

async function loadDashboard() {
  const profileName = qs("profileName");
  if (!profileName) return;

  try {
    const res = await fetch("api/dashboard");
    if (res.status === 401) {
      window.location.href = "login.html?error=Please+login";
      return;
    }
    const data = await res.json();
    const u = data.user;

    qs("profileName").value = u.name || "";
    qs("classSemester").value = u.classSemester || "";
    if (qs("yearDetail")) qs("yearDetail").value = u.yearDetail || "";
    qs("goal").value = u.goal || "";
    qs("aboutMe").value = u.aboutMe || "";
    qs("photo").value = u.photo || "";
    if (qs("resumeText")) qs("resumeText").value = u.resumeText || "";
    if (qs("resumeLink")) qs("resumeLink").value = u.resumeLink || "";
    if (qs("themeSelect")) qs("themeSelect").value = u.preferredTheme || "auto";
    if (qs("profileDisplayName")) qs("profileDisplayName").textContent = u.name || "Learner";
    if (qs("profileEmailDisplay")) qs("profileEmailDisplay").textContent = u.email || "email@example.com";

    qs("welcomeName").textContent = u.name || "Learner";
    if (qs("greetingText")) qs("greetingText").textContent = data.greeting || "Welcome";
    qs("streakCount").textContent = u.streak || 0;
    qs("quoteText").textContent = data.dailyQuote || "";
    const progressText = `${data.todayStats.done}/${data.todayStats.total} tasks done`;
    qs("todayProgress").textContent = progressText;
    if (qs("todayProgressStat")) qs("todayProgressStat").textContent = `${data.todayStats.done}/${data.todayStats.total}`;
    if (qs("dashClassSem")) qs("dashClassSem").textContent = u.classSemester || "-";
    if (qs("dashYear")) qs("dashYear").textContent = u.yearDetail || "-";
    if (qs("dashGoal")) qs("dashGoal").textContent = u.goal || "-";

    currentAutoTheme = data.timeTheme || "night";
    applyTheme(u.preferredTheme || "auto");

    if (u.photo) {
      qs("photoPreview").src = u.photo;
      if (qs("profilePhotoLarge")) qs("profilePhotoLarge").src = u.photo;
    } else if (qs("profilePhotoLarge")) {
      qs("profilePhotoLarge").src = "https://images.unsplash.com/photo-1527980965255-d3b416303d12?auto=format&fit=crop&w=500&q=60";
    }
    await loadTasks();
    await loadLibrarySubjects();
  } catch (e) {
    pageMessage("Failed to load dashboard", "error");
  }
}

async function saveProfile(e) {
  e.preventDefault();
  const about = qs("aboutMe").value.trim();
  const wc = about ? about.split(/\s+/).length : 0;
  if (about && (wc < 50 || wc > 200)) {
    alert("About me must be between 50 and 200 words.");
    return;
  }

  try {
    await formPost("api/dashboard", {
      name: qs("profileName").value,
      classSemester: qs("classSemester").value,
      yearDetail: qs("yearDetail") ? qs("yearDetail").value : "",
      goal: qs("goal").value,
      aboutMe: about,
      photo: qs("photo").value,
      preferredTheme: qs("themeSelect") ? qs("themeSelect").value : "auto",
      resumeText: qs("resumeText") ? qs("resumeText").value : "",
      resumeLink: qs("resumeLink") ? qs("resumeLink").value : ""
    });
    pageMessage("Saved successfully", "success");
    loadDashboard();
  } catch (err) {
    pageMessage("Save failed", "error");
  }
}

async function saveResume(e) {
  e.preventDefault();
  try {
    await formPost("api/dashboard", {
      action: "resume",
      resumeText: qs("resumeText") ? qs("resumeText").value.trim() : "",
      resumeLink: qs("resumeLink") ? qs("resumeLink").value.trim() : ""
    });
    pageMessage("Resume saved", "success");
    loadDashboard();
  } catch (err) {
    pageMessage("Unable to save resume", "error");
  }
}

async function uploadPdfForSubject(subjectId, file) {
  const fd = new FormData();
  fd.append("subjectId", subjectId);
  fd.append("pdf", file);
  const upRes = await fetch("api/pdfs", { method: "POST", body: fd });
  if (!upRes.ok) {
    throw new Error("upload failed");
  }
}

async function uploadManyPdfsForSubject(subjectId, files) {
  const list = Array.from(files || []).filter((f) => f && /\.pdf$/i.test(f.name));
  for (const file of list) {
    await uploadPdfForSubject(subjectId, file);
  }
  return list.length;
}

async function addTask(e) {
  e.preventDefault();
  const title = qs("taskTitle").value.trim();
  if (!title) return;
  try {
    await formPost("api/tasks", {
      action: "add",
      title,
      reminderTime: qs("taskReminder").value
    });
    qs("taskTitle").value = "";
    await loadTasks();
  } catch (e1) {
    pageMessage("Add task failed", "error");
  }
}

async function markTaskDone(taskId) {
  try {
    await formPost("api/tasks", { action: "done", taskId });
    await loadTasks();
  } catch (e) {
    pageMessage("Unable to mark task done", "error");
  }
}

async function markTaskMissed(taskId) {
  try {
    await formPost("api/tasks", { action: "miss", taskId });
    await loadTasks();
  } catch (e) {
    console.error(e);
  }
}

async function deleteTask(taskId) {
  try {
    await formPost("api/tasks", { action: "delete", taskId, id: taskId, task_id: taskId });
    await loadTasks();
  } catch (e) {
    pageMessage("Unable to delete task", "error");
  }
}

async function loadTasks() {
  const host = qs("taskList");
  const res = await fetch("api/tasks");
  if (!res.ok) return;
  const data = await res.json();

  if (host) {
    host.innerHTML = "";
    data.tasks.forEach((t) => {
      const row = document.createElement("div");
      row.className = `task ${t.status}`;
      const left = document.createElement("div");
      left.innerHTML = `<strong>${t.title}</strong><br><span class='muted'>Reminder: ${t.reminderTime || "none"}</span>`;
      const right = document.createElement("div");
      right.className = "task-actions";
      if (t.status === "pending") {
        const b = document.createElement("button");
        b.textContent = "Done";
        b.onclick = () => markTaskDone(t.id);
        const del = document.createElement("button");
        del.className = "ghost";
        del.textContent = "Delete";
        del.onclick = () => deleteTask(t.id);
        right.appendChild(b);
        right.appendChild(del);
      } else {
        right.innerHTML = `<span class='badge'>${t.status}</span>`;
        const del = document.createElement("button");
        del.className = "ghost";
        del.textContent = "Delete";
        del.onclick = () => deleteTask(t.id);
        right.appendChild(del);
      }
      row.append(left, right);
      host.appendChild(row);
    });
  }

  const total = data.tasks.length;
  const done = data.tasks.filter((t) => t.status === "done").length;
  if (qs("todayProgress")) qs("todayProgress").textContent = `${done}/${total} tasks done`;
  if (qs("todayProgressStat")) qs("todayProgressStat").textContent = `${done}/${total}`;

  populateTaskSelectors(data.tasks);
  runReminderChecks(data.tasks);
}

async function loadSubjects() {
  const semesterList = qs("semesterSubjectList");
  const skillList = qs("skillSubjectList");
  const legacyList = qs("subjectList");
  if (!semesterList && !skillList && !legacyList) return;
  const res = await fetch("api/subjects");
  if (!res.ok) return;
  const data = await res.json();
  if (semesterList) semesterList.innerHTML = "";
  if (skillList) skillList.innerHTML = "";
  if (legacyList) legacyList.innerHTML = "";
  const side = qs("subjectSidebar");
  if (side) side.innerHTML = "";

  data.subjects.forEach((s) => {
    const card = document.createElement("div");
    card.className = "task";
    card.style.display = "block";
    card.innerHTML = `
      <div class="row">
        <div>
          <strong>${s.name}</strong><br>
          <span class='muted'>${s.semester || "No semester"}</span>
        </div>
        <div class="task-actions" style="text-align:right;">
          <a class='pdf-link' href='subject.html?id=${s.id}'>Open</a>
          <button type="button" class="ghost delete-subject-btn" data-subject-id="${s.id}">Delete</button>
        </div>
      </div>
      <p class="muted">${s.notes || "No notes added yet."}</p>
      <form class="subject-inline-upload" data-subject-id="${s.id}">
        <div class="row">
          <input type="file" accept="application/pdf" multiple required>
          <button type="submit">Upload PDF</button>
        </div>
      </form>
      <div id="pdf-${s.id}"></div>
    `;

    if (s.type === "skill") {
      if (skillList) skillList.appendChild(card);
    } else {
      if (semesterList) semesterList.appendChild(card);
    }
    if (legacyList) legacyList.appendChild(card.cloneNode(true));

    loadPdfs(s.id);
  });

  document.querySelectorAll(".subject-inline-upload").forEach((form) => {
    form.onsubmit = async (e) => {
      e.preventDefault();
      const subjectId = form.getAttribute("data-subject-id");
      const files = form.querySelector("input[type='file']").files;
      if (!files || !files.length) return;
      try {
        const uploaded = await uploadManyPdfsForSubject(subjectId, files);
        if (!uploaded) {
          pageMessage("Only PDF files are allowed", "error");
          return;
        }
      } catch (err) {
        pageMessage("PDF upload failed", "error");
        return;
      }
      form.reset();
      pageMessage("PDFs uploaded", "success");
      loadPdfs(subjectId);
    };
  });

  document.querySelectorAll(".delete-subject-btn").forEach((btn) => {
    btn.onclick = () => deleteSubject(btn.getAttribute("data-subject-id"));
  });

  data.subjects.forEach((s) => {
    if (side) {
      const a = document.createElement("a");
      a.href = "subject.html?id=" + s.id;
      a.textContent = `${s.name} (${s.type})`;
      a.className = "pdf-link";
      side.appendChild(a);
    }
  });

  if (semesterList && semesterList.children.length === 0) {
    semesterList.innerHTML = "<p class='muted'>No semester subjects yet.</p>";
  }
  if (skillList && skillList.children.length === 0) {
    skillList.innerHTML = "<p class='muted'>No skill subjects yet.</p>";
  }
}

async function addSubject(e) {
  e.preventDefault();
  try {
    await formPost("api/subjects", {
      name: qs("subjectName").value,
      type: qs("subjectType").value,
      semester: qs("subjectSemester").value,
      notes: qs("subjectNotes") ? qs("subjectNotes").value : ""
    });
    e.target.reset();
    pageMessage("Subject added", "success");
    loadSubjects();
  } catch (err) {
    pageMessage("Unable to add subject", "error");
  }
}

async function deleteSubject(subjectId) {
  if (!subjectId) return;
  if (!window.confirm("Delete this subject and all attached PDFs?")) return;
  try {
    await formPost("api/subjects", { action: "delete", subjectId, id: subjectId });
    pageMessage("Subject deleted", "success");
    loadLibrarySubjects();
    loadSubjects();
  } catch (err) {
    pageMessage("Unable to delete subject. Refresh page and try again.", "error");
  }
}

function setSubjectTab(tab) {
  activeSubjectTab = tab;
  const semester = qs("tabSemester");
  const skill = qs("tabSkill");
  if (semester) semester.classList.toggle("active", tab === "semester");
  if (skill) skill.classList.toggle("active", tab === "skill");
  const type = qs("subjectType");
  if (type) type.value = tab;
  loadSubjects();
}

function initSubjectsUi() {
  const tabSemester = qs("tabSemester");
  const tabSkill = qs("tabSkill");
  const openBtn = qs("openAddSubjectBtn");
  const emptyBtn = qs("emptyAddSubject");
  const cancelBtn = qs("cancelAddSubject");
  const panel = qs("subjectFormPanel");

  if (tabSemester) tabSemester.onclick = () => setSubjectTab("semester");
  if (tabSkill) tabSkill.onclick = () => setSubjectTab("skill");
  if (openBtn && panel) openBtn.onclick = () => panel.classList.toggle("hidden");
  if (emptyBtn && panel) emptyBtn.onclick = () => panel.classList.remove("hidden");
  if (cancelBtn && panel) cancelBtn.onclick = () => panel.classList.add("hidden");
}

async function loadSubjectsUser() {
  const nameEl = qs("subjectUserName");
  const emailEl = qs("subjectUserEmail");
  const initialEl = qs("subjectUserInitial");
  if (!nameEl || !emailEl || !initialEl) return;

  try {
    const res = await fetch("api/dashboard");
    if (res.status === 401) {
      window.location.href = "login.html?error=Please+login";
      return;
    }
    const data = await res.json();
    const user = data.user || {};
    const name = user.name || "User";
    const email = user.email || "user@email.com";
    nameEl.textContent = name;
    emailEl.textContent = email;
    initialEl.textContent = name.charAt(0).toUpperCase();
  } catch (e) {
    nameEl.textContent = "User";
    emailEl.textContent = "Not loaded";
    initialEl.textContent = "U";
  }
}

async function uploadPdf(e) {
  e.preventDefault();
  const fd = new FormData();
  fd.append("subjectId", qs("pdfSubjectId").value);
  fd.append("pdf", qs("pdfFile").files[0]);
  const res = await fetch("api/pdfs", { method: "POST", body: fd });
  if (!res.ok) {
    alert("Upload failed");
    return;
  }
  alert("PDF uploaded");
  loadPdfs(qs("pdfSubjectId").value);
}

async function loadPdfs(subjectId) {
  const holder = qs(`pdf-${subjectId}`) || qs("pdfList") || qs("subjectPdfList");
  if (!holder) return;
  const res = await fetch(`api/pdfs?subjectId=${subjectId}`);
  if (!res.ok) return;
  const data = await res.json();
  holder.innerHTML = "";

  data.pdfs.forEach((p) => {
    const wrap = document.createElement("div");
    const openUrl = `api/pdfs?mode=download&pdfId=${p.id}`;
    wrap.innerHTML = `<a href="${openUrl}" target="_blank" class="pdf-link">${p.fileName}</a>`;

    const viewer = qs("pdfViewer");
    if (viewer) {
      const viewBtn = document.createElement("button");
      viewBtn.type = "button";
      viewBtn.textContent = "View Embedded";
      viewBtn.onclick = () => {
        viewer.src = openUrl;
      };
      wrap.appendChild(viewBtn);
    }
    holder.appendChild(wrap);
  });
}

async function loadSubjectPage() {
  const titleEl = qs("subjectTitle");
  if (!titleEl) return;
  const id = getQueryParam("id");
  if (!id) {
    titleEl.textContent = "Missing Subject ID";
    return;
  }
  const res = await fetch("api/subjects");
  if (!res.ok) return;
  const data = await res.json();
  const subject = data.subjects.find((s) => String(s.id) === String(id));
  if (!subject) {
    titleEl.textContent = "Subject Not Found";
    return;
  }
  titleEl.textContent = subject.name;
  qs("subjectMeta").textContent = `${subject.type}${subject.semester ? " | " + subject.semester : ""}`;
  qs("subjectIdHidden").value = subject.id;
  loadPdfs(subject.id);
}

async function uploadSubjectPdf(e) {
  e.preventDefault();
  const subjectId = qs("subjectIdHidden").value;
  const files = qs("subjectPdfFile").files;
  if (!subjectId || !files || !files.length) return;
  try {
    const uploaded = await uploadManyPdfsForSubject(subjectId, files);
    if (!uploaded) {
      alert("Only PDF files are allowed");
      return;
    }
  } catch (err) {
    alert("Upload failed");
    return;
  }
  e.target.reset();
  loadPdfs(subjectId);
}

function showSection(name) {
  document.querySelectorAll("[data-section]").forEach((el) => el.classList.add("hidden"));
  const target = document.querySelector(`[data-section='${name}']`);
  if (target) target.classList.remove("hidden");
  document.querySelectorAll(".nav-btn").forEach((b) => b.classList.remove("active"));
  const active = document.querySelector(`[data-nav='${name}']`);
  if (active) active.classList.add("active");
}

function initHomeNav() {
  document.querySelectorAll(".nav-btn").forEach((b) => {
    b.onclick = () => {
      showSection(b.dataset.nav);
      closeDrawer();
    };
  });
  const goTasks = qs("goTasks");
  const goLibrary = qs("goLibrary");
  if (goTasks) goTasks.onclick = () => showSection("tasks");
  if (goLibrary) goLibrary.onclick = () => showSection("library");
}

function initProfileUi() {
  const photoBtn = qs("profilePhotoBtn");
  if (!photoBtn) return;
  photoBtn.onclick = () => {
    const current = qs("photo") ? qs("photo").value : "";
    const value = window.prompt("Paste profile photo image URL", current || "");
    if (!value) return;
    if (qs("photo")) qs("photo").value = value.trim();
    if (qs("profilePhotoLarge")) qs("profilePhotoLarge").src = value.trim();
    if (qs("photoPreview")) qs("photoPreview").src = value.trim();
  };
}

function openDrawer() {
  const drawer = qs("homeDrawer");
  const overlay = qs("drawerOverlay");
  if (drawer) drawer.classList.remove("drawer-closed");
  if (overlay) overlay.classList.remove("hidden");
}

function closeDrawer() {
  const drawer = qs("homeDrawer");
  const overlay = qs("drawerOverlay");
  if (drawer) drawer.classList.add("drawer-closed");
  if (overlay) overlay.classList.add("hidden");
}

function initDrawer() {
  const menuBtn = qs("navMenuBtn");
  const overlay = qs("drawerOverlay");
  if (menuBtn) menuBtn.onclick = openDrawer;
  if (overlay) overlay.onclick = closeDrawer;
}

async function loadLibrarySubjects() {
  const semesterList = qs("librarySemesterList");
  const skillList = qs("librarySkillList");
  if (!semesterList && !skillList) return;
  const res = await fetch("api/subjects");
  if (!res.ok) return;
  const data = await res.json();

  if (semesterList) semesterList.innerHTML = "";
  if (skillList) skillList.innerHTML = "";

  const renderCard = (s, holder) => {
    if (!holder) return;
    const row = document.createElement("div");
    row.className = "task";
    row.style.display = "block";
    row.innerHTML = `
      <div class="row">
        <div>
          <strong>${s.name}</strong><br>
          <span class='muted'>${s.semester || "No semester"}</span>
        </div>
        <div class="task-actions">
          <a class='pdf-link' href='subject.html?id=${s.id}'>Open</a>
          <button type="button" class="ghost delete-library-subject-btn" data-subject-id="${s.id}">Delete</button>
        </div>
      </div>
      <p class="muted">${s.notes || "No notes yet."}</p>
      <form class="home-subject-upload" data-subject-id="${s.id}">
        <div class="row">
          <input type="file" accept="application/pdf" multiple required>
          <button type="submit">Add PDF</button>
        </div>
      </form>
      <div id="pdf-${s.id}"></div>`;
    holder.appendChild(row);
    loadPdfs(s.id);
  };

  const semesterSubjects = data.subjects.filter((s) => s.type === "semester");
  const skillSubjects = data.subjects.filter((s) => s.type === "skill");

  semesterSubjects.forEach((s) => renderCard(s, semesterList));
  skillSubjects.forEach((s) => renderCard(s, skillList));

  if (semesterList && semesterSubjects.length === 0) {
    semesterList.innerHTML = "<p class='muted'>No semester subjects yet.</p>";
  }
  if (skillList && skillSubjects.length === 0) {
    skillList.innerHTML = "<p class='muted'>No skill subjects yet.</p>";
  }

  document.querySelectorAll(".home-subject-upload").forEach((form) => {
    form.onsubmit = async (e) => {
      e.preventDefault();
      const subjectId = form.getAttribute("data-subject-id");
      const files = form.querySelector("input[type='file']").files;
      if (!files || !files.length) return;
      try {
        const uploaded = await uploadManyPdfsForSubject(subjectId, files);
        if (!uploaded) {
          pageMessage("Only PDF files are allowed", "error");
          return;
        }
      } catch (err) {
        pageMessage("PDF upload failed", "error");
        return;
      }
      form.reset();
      pageMessage("PDFs added", "success");
      loadPdfs(subjectId);
    };
  });

  document.querySelectorAll(".delete-library-subject-btn").forEach((btn) => {
    btn.onclick = () => deleteSubject(btn.getAttribute("data-subject-id"));
  });
}

async function addLibrarySubject(e) {
  e.preventDefault();
  const name = qs("librarySubjectName").value.trim();
  if (!name) return;
  try {
    const created = await formPost("api/subjects", {
      name,
      type: qs("librarySubjectType").value,
      semester: qs("librarySubjectSemester").value.trim(),
      notes: qs("librarySubjectNotes").value.trim()
    });
    const pdfInput = qs("librarySubjectPdf");
    const files = pdfInput && pdfInput.files ? pdfInput.files : null;
    let uploaded = 0;
    if (files && files.length && created && created.subjectId > 0) {
      uploaded = await uploadManyPdfsForSubject(created.subjectId, files);
    }
    e.target.reset();
    pageMessage(uploaded ? `Subject and ${uploaded} PDF(s) added` : "Subject added", "success");
    loadLibrarySubjects();
  } catch (err) {
    pageMessage("Unable to add subject", "error");
  }
}

function init() {
  const normalizedPath = window.location.pathname.replace(/^\/+/, "/");
  if (normalizedPath !== window.location.pathname) {
    window.location.replace(normalizedPath + window.location.search + window.location.hash);
    return;
  }

  showQueryMessages();
  setAuthPageDefaults();
  startNotificationPermission();
  loadTaskTimes();
  applyTheme(localStorage.getItem("studyflow_theme_choice") || "night");
  initThemeSelect();

  const profileForm = qs("profileForm");
  if (profileForm) {
    profileForm.onsubmit = saveProfile;
    if (qs("resumeForm")) qs("resumeForm").onsubmit = saveResume;
    if (qs("taskForm")) qs("taskForm").onsubmit = addTask;
    if (qs("libraryForm")) qs("libraryForm").onsubmit = addLibrarySubject;
    initHomeNav();
    initProfileUi();
    initDrawer();
    bindTimer("widget");
    showSection("dashboard");
    loadDashboard();
    setInterval(loadTasks, 60000);
  }

  const subjectForm = qs("subjectForm");
  if (subjectForm) {
    subjectForm.onsubmit = addSubject;
    if (qs("tabSemester")) initSubjectsUi();
    loadSubjects();
    loadSubjectsUser();
  }

  if (qs("fullTimerDisplay")) {
    bindTimer("full");
    renderTimer();
    loadTasks();
  }

  const subjectPageForm = qs("subjectPdfUploadForm");
  if (subjectPageForm) {
    subjectPageForm.onsubmit = uploadSubjectPdf;
    loadSubjectPage();
  }
}

document.addEventListener("DOMContentLoaded", init);
