import { initializeApp, getApps, deleteApp } from "https://www.gstatic.com/firebasejs/11.1.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signOut,
  onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  onSnapshot,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-firestore.js";

const DEFAULT_PROJECT_ID = "gen-lang-client-0846516017";
const DEFAULT_DATABASE_ID = "ai-studio-android-cerdasda-62fca049-a395-47ed-98b3-f340e9ab7668";
const DEFAULT_ADMIN_EMAIL = "caturwisnu13@gmail.com";
const SESSION_CFG_KEY = "cerdas_dabetes_web_admin_firebase_cfg_v1";

let firebaseApp = null;
let auth = null;
let db = null;
let primaryAdminEmail = DEFAULT_ADMIN_EMAIL;
let currentUser = null;
let isPrimaryAdminUser = false;
let currentOfficerProfile = null;

let patients = [];
let readings = [];
let officers = [];
let unsubscribes = [];

const $ = (id) => document.getElementById(id);

function showToast(message, isError = false) {
  const toast = $("toast");
  toast.textContent = message;
  toast.classList.toggle("error", isError);
  toast.classList.remove("hidden");
  window.clearTimeout(showToast._timer);
  showToast._timer = window.setTimeout(() => toast.classList.add("hidden"), 4200);
}

function showView(viewId) {
  ["setupView", "loginView", "deniedView", "appShell"].forEach((id) => {
    $(id).classList.toggle("hidden", id !== viewId);
  });
}

function clearSubscriptions() {
  unsubscribes.forEach((fn) => {
    try {
      fn();
    } catch (_) {
      // Ignore cleanup errors
    }
  });
  unsubscribes = [];
  patients = [];
  readings = [];
  officers = [];
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function formatMmol(mgDl) {
  return (Number(mgDl) / 18.0182).toFixed(1);
}

function classifyWhoHba1c(val) {
  if (!Number.isFinite(val)) return "WHO: Normal <5,7% | Pradiabetes 5,7–6,4% | DM ≥6,5%";
  if (val < 5.7) return "Normal (WHO: <5,7%)";
  if (val < 6.5) return "Pradiabetes / Risiko Tinggi (WHO: 5,7–6,4%)";
  if (val < 7.0) return "DM Terkendali Baik (WHO/PERKENI: <7,0%)";
  return "Diabetes Melitus — Perlu Optimalisasi Terapi (WHO: ≥6,5%)";
}

function classifyWhoFpg(val) {
  if (!Number.isFinite(val)) return "WHO: Normal 70–99 | GDP Terganggu 100–125 | DM ≥126 mg/dL";
  const mmol = formatMmol(val);
  if (val < 70) return `Hipoglikemia (${mmol} mmol/L)`;
  if (val <= 99) return `Normal (${mmol} mmol/L)`;
  if (val <= 125) return `Glukosa Puasa Terganggu / IFG (${mmol} mmol/L)`;
  return `Kriteria Diabetes Melitus (${mmol} mmol/L — WHO ≥126 mg/dL)`;
}

function classifyWhoPp(val) {
  if (!Number.isFinite(val)) return "WHO: Normal <140 | TGT 140–199 | DM ≥200 mg/dL";
  const mmol = formatMmol(val);
  if (val < 70) return `Hipoglikemia (${mmol} mmol/L)`;
  if (val < 140) return `Normal (${mmol} mmol/L)`;
  if (val < 200) return `Toleransi Glukosa Terganggu / IGT (${mmol} mmol/L)`;
  return `Kriteria Diabetes Melitus (${mmol} mmol/L — WHO ≥200 mg/dL)`;
}

function classifyWhoRandom(val) {
  if (!Number.isFinite(val)) return "WHO: Normal <140 | Perlu Evaluasi 140–199 | DM ≥200 mg/dL";
  const mmol = formatMmol(val);
  if (val < 70) return `Hipoglikemia (${mmol} mmol/L)`;
  if (val < 140) return `Normal (${mmol} mmol/L)`;
  if (val < 200) return `Perlu Evaluasi Lanjut (${mmol} mmol/L)`;
  return `Hiperglikemia / Kriteria DM (${mmol} mmol/L — WHO ≥200 mg/dL)`;
}

function calculateAgeFromIso(isoDate) {
  if (!isoDate) return 0;
  const parts = isoDate.split("-").map(Number);
  if (parts.length !== 3 || parts.some(Number.isNaN)) return 0;
  const today = new Date();
  let age = today.getFullYear() - parts[0];
  const m = today.getMonth() + 1 - parts[1];
  if (m < 0 || (m === 0 && today.getDate() < parts[2])) age -= 1;
  return Math.max(0, Math.min(130, age));
}

function formatDateTime(millis) {
  if (!millis) return "-";
  return new Date(millis).toLocaleString("id-ID", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit"
  });
}

function riskPillClass(risk) {
  switch (risk) {
    case "KRITIS":
      return "pill pill-kritis";
    case "HIPOGLIKEMIA":
      return "pill pill-hipoglikemia";
    case "TINGGI":
      return "pill pill-tinggi";
    case "WASPADA":
      return "pill pill-waspada";
    case "TERKENDALI":
      return "pill pill-terkendali";
    default:
      return "pill pill-neutral";
  }
}

function dmTypeLabel(dmType) {
  return dmType === "DM2_INSULIN"
    ? "DM Tipe 2 dengan Terapi Insulin"
    : "DM Tipe 2 tanpa Terapi Insulin";
}

function testTypeLabel(testType) {
  if (testType === "GDP") return "Gula Darah Puasa (FPG)";
  if (testType === "GD2JPP") return "Gula Darah 2 Jam Post-Prandial (2hPG)";
  return "Gula Darah Sewaktu (RPG)";
}

function generateId(prefix) {
  const rand = Math.random().toString(36).slice(2, 8);
  return `${prefix}_${Date.now()}_${rand}`;
}

function generatePatientCode() {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let code = "CD-";
  for (let i = 0; i < 6; i += 1) {
    code += chars.charAt(Math.floor(Math.random() * chars.length));
  }
  return code;
}

function isValidConfig(cfg) {
  return (
    cfg &&
    typeof cfg.apiKey === "string" &&
    cfg.apiKey.trim().length > 10 &&
    !cfg.apiKey.includes("YOUR_FIREBASE") &&
    typeof cfg.appId === "string" &&
    cfg.appId.trim().length > 10 &&
    !cfg.appId.includes("YOUR_FIREBASE") &&
    typeof cfg.projectId === "string" &&
    cfg.projectId.trim().length > 0
  );
}

async function resolveFirebaseConfig() {
  try {
    const mod = await import("./firebase-config.js");
    if (isValidConfig(mod.FIREBASE_WEB_CONFIG)) {
      return {
        config: mod.FIREBASE_WEB_CONFIG,
        databaseId: mod.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID,
        adminEmail: (mod.PRIMARY_ADMIN_EMAIL || DEFAULT_ADMIN_EMAIL).toLowerCase()
      };
    }
  } catch (_) {
    // firebase-config.js not yet created; check sessionStorage next
  }

  try {
    const raw = window.sessionStorage.getItem(SESSION_CFG_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (isValidConfig(parsed.config)) {
        return {
          config: parsed.config,
          databaseId: parsed.databaseId || DEFAULT_DATABASE_ID,
          adminEmail: (parsed.adminEmail || DEFAULT_ADMIN_EMAIL).toLowerCase()
        };
      }
    }
  } catch (_) {
    // Ignore storage errors
  }
  return null;
}

async function bootstrapFirebase(resolved) {
  if (getApps().length > 0) {
    for (const existing of getApps()) {
      await deleteApp(existing);
    }
  }
  primaryAdminEmail = resolved.adminEmail;
  firebaseApp = initializeApp(resolved.config);
  auth = getAuth(firebaseApp);
  db = getFirestore(firebaseApp, resolved.databaseId);

  onAuthStateChanged(auth, async (user) => {
    clearSubscriptions();
    currentUser = user;
    isPrimaryAdminUser = false;
    currentOfficerProfile = null;

    if (!user) {
      showView("loginView");
      return;
    }

    await verifyOfficerAccess(user);
  });
}

async function verifyOfficerAccess(user) {
  const emailLower = (user.email || "").toLowerCase();
  const isAdmin = Boolean(user.emailVerified && emailLower === primaryAdminEmail);

  let officerDocData = null;
  try {
    const officerSnap = await getDoc(doc(db, "officers", user.uid));
    if (officerSnap.exists() && officerSnap.data().active === true) {
      officerDocData = officerSnap.data();
    }
  } catch (_) {
    // Unauthorized or unavailable; treat as non-officer unless primary admin
  }

  if (!isAdmin && !officerDocData) {
    $("deniedEmail").textContent = user.email || "(Tanpa Email)";
    $("deniedUid").textContent = user.uid;
    showView("deniedView");
    return;
  }

  isPrimaryAdminUser = isAdmin;
  currentOfficerProfile = officerDocData || {
    officerUid: user.uid,
    displayName: user.displayName || "Admin Utama Cerdas Dabetes",
    email: emailLower,
    facilityName: "Puskesmas / Klinik Cerdas Dabetes",
    active: true
  };

  // Upsert authorized officer's /users/{uid} record safely
  try {
    const userRef = doc(db, "users", user.uid);
    const userSnap = await getDoc(userRef);
    if (!userSnap.exists()) {
      await setDoc(userRef, {
        userId: user.uid,
        displayName: (currentOfficerProfile.displayName || user.displayName || "Petugas").slice(0, 100),
        email: emailLower,
        role: "petugas",
        facilityName: (currentOfficerProfile.facilityName || "").slice(0, 120),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    }
  } catch (_) {
    // Non-blocking
  }

  $("roleBadge").textContent = isAdmin ? "ADMIN UTAMA" : "PETUGAS KESEHATAN";
  $("officerIdentity").textContent = `${currentOfficerProfile.displayName || user.displayName || "Petugas"} • ${emailLower}`;
  $("tabOfficersBtn").classList.toggle("hidden", !isAdmin);

  showView("appShell");
  switchTab("patients");
  startLiveSubscriptions();
}

function startLiveSubscriptions() {
  const patientsRef = collection(db, "patients");
  const patientsQuery = isPrimaryAdminUser
    ? patientsRef
    : query(patientsRef, where("officerUid", "==", currentUser.uid));

  unsubscribes.push(
    onSnapshot(
      patientsQuery,
      (snap) => {
        patients = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => (b.lastCheckedAtMillis || 0) - (a.lastCheckedAtMillis || 0));
        renderKpis();
        renderPatients();
      },
      (err) => showToast(`Gagal memuat data pasien: ${err.message}`, true)
    )
  );

  const readingsRef = collection(db, "glucose_readings");
  const readingsQuery = isPrimaryAdminUser
    ? readingsRef
    : query(readingsRef, where("officerUid", "==", currentUser.uid));

  unsubscribes.push(
    onSnapshot(
      readingsQuery,
      (snap) => {
        readings = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => (b.measuredAtMillis || 0) - (a.measuredAtMillis || 0));
        renderKpis();
        renderReadings();
      },
      (err) => showToast(`Gagal memuat pemeriksaan: ${err.message}`, true)
    )
  );

  if (isPrimaryAdminUser) {
    unsubscribes.push(
      onSnapshot(
        collection(db, "officers"),
        (snap) => {
          officers = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
          renderOfficers();
        },
        (err) => showToast(`Gagal memuat daftar petugas: ${err.message}`, true)
      )
    );
  }
}

function renderKpis() {
  $("kpiTotalPatients").textContent = String(patients.length);
  const highRisk = patients.filter((p) =>
    ["KRITIS", "HIPOGLIKEMIA", "TINGGI"].includes(p.lastRiskCategory)
  ).length;
  const controlled = patients.filter((p) => p.lastRiskCategory === "TERKENDALI").length;
  const pendingReview = readings.filter((r) => !r.reviewedByOfficer).length;

  $("kpiHighRisk").textContent = String(highRisk);
  $("kpiControlled").textContent = String(controlled);
  $("kpiPendingReview").textContent = String(pendingReview);
}

function renderPatients() {
  const container = $("patientsContainer");
  container.replaceChildren();

  const keyword = $("patientSearchInput").value.trim().toLowerCase();
  const riskFilter = $("riskFilterSelect").value;

  const filtered = patients.filter((p) => {
    const matchesKeyword =
      !keyword ||
      (p.fullName || "").toLowerCase().includes(keyword) ||
      (p.patientEmail || "").toLowerCase().includes(keyword) ||
      (p.patientCode || "").toLowerCase().includes(keyword);
    const currentRisk = p.lastRiskCategory || "NONE";
    const matchesRisk = riskFilter === "ALL" || currentRisk === riskFilter;
    return matchesKeyword && matchesRisk;
  });

  if (filtered.length === 0) {
    container.appendChild(
      el(
        "div",
        "empty-state",
        "Belum ada data pasien yang sesuai filter. Klik '+ Pasien Baru (WHO)' untuk mendaftarkan profil awal pasien."
      )
    );
    return;
  }

  filtered.forEach((p) => {
    const card = el("article", "data-card");

    const head = el("div", "card-head");
    const headLeft = el("div");
    headLeft.appendChild(el("div", "card-title", p.fullName || "-"));
    headLeft.appendChild(
      el(
        "div",
        "card-meta mono",
        `${p.patientCode || "-"} • ${p.gender || "-"}, ${p.ageYears ?? "-"} th`
      )
    );
    headLeft.appendChild(el("div", "card-meta", `Email Pasien: ${p.patientEmail || "-"}`));
    head.appendChild(headLeft);

    const riskLabel = p.lastRiskCategory || "BELUM CEK";
    head.appendChild(el("span", riskPillClass(p.lastRiskCategory), riskLabel));
    card.appendChild(head);

    card.appendChild(
      el(
        "div",
        "card-meta",
        `${dmTypeLabel(p.dmType)} • Status Tautan Android: ${p.patientUid ? "Terhubung" : "Menunggu Login Pasien"}`
      )
    );

    const metrics = el("div", "metrics-row");
    const labItems = [
      { label: "HbA1c (WHO)", val: `${Number(p.baselineHba1c || 0).toFixed(1)}%`, sub: p.baselineHba1c >= 6.5 ? "Kriteria DM" : "Pantau" },
      { label: "GDP / FPG", val: `${Math.round(p.baselineFpg || 0)} mg/dL`, sub: `${formatMmol(p.baselineFpg || 0)} mmol/L` },
      { label: "GD2JPP / 2hPG", val: `${Math.round(p.baselinePostPrandial || 0)} mg/dL`, sub: `${formatMmol(p.baselinePostPrandial || 0)} mmol/L` },
      { label: "GDS / RPG", val: `${Math.round(p.baselineRandomGlucose || 0)} mg/dL`, sub: `${formatMmol(p.baselineRandomGlucose || 0)} mmol/L` }
    ];
    labItems.forEach((item) => {
      const chip = el("div", "metric-chip");
      chip.appendChild(el("div", "metric-chip-label", item.label));
      chip.appendChild(el("div", "metric-chip-val mono", item.val));
      chip.appendChild(el("div", "metric-chip-sub", item.sub));
      metrics.appendChild(chip);
    });
    card.appendChild(metrics);

    if (p.lastGlucoseMgDl) {
      const latestBox = el("div", "note-box");
      latestBox.appendChild(
        el(
          "div",
          "",
          `Cek Mandiri Terakhir: ${Math.round(p.lastGlucoseMgDl)} mg/dL (${p.lastTestType || "-"}) • ${formatDateTime(p.lastCheckedAtMillis)}`
        )
      );
      if (p.nextCheckAtMillis) {
        latestBox.appendChild(
          el(
            "div",
            "card-meta",
            `Jadwal Cek Berikutnya: ${formatDateTime(p.nextCheckAtMillis)} (${p.nextCheckLabel || "-"})`
          )
        );
      }
      card.appendChild(latestBox);
    }

    if (p.officerClinicalNote) {
      card.appendChild(el("div", "card-meta", `Catatan Petugas: ${p.officerClinicalNote}`));
    }

    const actions = el("div", "card-actions");
    const editBtn = el("button", "btn btn-sm btn-outline", "Edit Profil WHO");
    editBtn.type = "button";
    editBtn.addEventListener("click", () => openPatientModal(p));
    actions.appendChild(editBtn);

    const deleteBtn = el("button", "btn btn-sm btn-danger-outline", "Hapus");
    deleteBtn.type = "button";
    deleteBtn.addEventListener("click", async () => {
      if (!window.confirm(`Hapus profil pasien ${p.fullName}?`)) return;
      try {
        await deleteDoc(doc(db, "patients", p.id));
        showToast("Profil pasien berhasil dihapus.");
      } catch (err) {
        showToast(`Gagal menghapus pasien: ${err.message}`, true);
      }
    });
    actions.appendChild(deleteBtn);

    card.appendChild(actions);
    container.appendChild(card);
  });
}

function renderReadings() {
  const container = $("readingsContainer");
  container.replaceChildren();

  const keyword = $("readingSearchInput").value.trim().toLowerCase();
  const reviewFilter = $("reviewFilterSelect").value;

  const filtered = readings.filter((r) => {
    const matchesKeyword =
      !keyword ||
      (r.patientName || "").toLowerCase().includes(keyword) ||
      (r.whoStatus || "").toLowerCase().includes(keyword) ||
      (r.patientEmail || "").toLowerCase().includes(keyword);
    const matchesReview =
      reviewFilter === "ALL" ||
      (reviewFilter === "PENDING" && !r.reviewedByOfficer) ||
      (reviewFilter === "REVIEWED" && r.reviewedByOfficer);
    return matchesKeyword && matchesReview;
  });

  if (filtered.length === 0) {
    container.appendChild(
      el(
        "div",
        "empty-state",
        "Belum ada data hasil cek gula darah dari Aplikasi Android Pasien."
      )
    );
    return;
  }

  filtered.forEach((r) => {
    const card = el("article", "data-card");

    const head = el("div", "card-head");
    const left = el("div");
    left.appendChild(
      el(
        "div",
        "card-title",
        `${r.patientName || "-"} — ${Math.round(r.glucoseMgDl || 0)} mg/dL (${Number(r.glucoseMmolL || 0).toFixed(1)} mmol/L)`
      )
    );
    left.appendChild(
      el(
        "div",
        "card-meta",
        `${testTypeLabel(r.testType)} • ${formatDateTime(r.measuredAtMillis)} • ${r.whoStatus || "-"}`
      )
    );
    head.appendChild(left);
    head.appendChild(el("span", riskPillClass(r.riskCategory), r.riskCategory || "-"));
    card.appendChild(head);

    card.appendChild(
      el(
        "div",
        "card-meta",
        `Jadwal Cek Berikutnya: ${formatDateTime(r.nextCheckAtMillis)} (${r.nextCheckLabel || "-"})`
      )
    );

    if (r.educationSummary) {
      card.appendChild(el("div", "note-box", `Edukasi Sistem (WHO/Kemenkes): ${r.educationSummary}`));
    }

    if (r.patientNote) {
      card.appendChild(el("div", "card-meta", `Keluhan / Catatan Pasien: ${r.patientNote}`));
    }

    if (r.officerFeedback) {
      card.appendChild(el("div", "feedback-box", `Umpan Balik Petugas: ${r.officerFeedback}`));
    }

    const actions = el("div", "card-actions");
    const fbBtn = el(
      "button",
      "btn btn-sm btn-primary",
      r.reviewedByOfficer ? "Perbarui Umpan Balik Medis" : "Tinjau & Kirim Umpan Balik"
    );
    fbBtn.type = "button";
    fbBtn.addEventListener("click", () => openFeedbackModal(r));
    actions.appendChild(fbBtn);

    card.appendChild(actions);
    container.appendChild(card);
  });
}

function renderOfficers() {
  const container = $("officersContainer");
  container.replaceChildren();

  if (officers.length === 0) {
    container.appendChild(
      el(
        "div",
        "empty-state",
        "Belum ada petugas tambahan yang didaftarkan. Admin Utama selalu memiliki akses penuh."
      )
    );
    return;
  }

  officers.forEach((o) => {
    const card = el("article", "data-card");
    const head = el("div", "card-head");
    const left = el("div");
    left.appendChild(el("div", "card-title", o.displayName || "-"));
    left.appendChild(el("div", "card-meta", `${o.email || "-"} • ${o.facilityName || "-"}`));
    left.appendChild(el("div", "card-meta mono", `UID: ${o.officerUid || o.id}`));
    head.appendChild(left);
    head.appendChild(
      el("span", o.active ? "pill pill-terkendali" : "pill pill-kritis", o.active ? "AKTIF" : "NONAKTIF")
    );
    card.appendChild(head);

    const actions = el("div", "card-actions");
    const toggleBtn = el(
      "button",
      "btn btn-sm btn-outline",
      o.active ? "Nonaktifkan Akses" : "Aktifkan Kembali"
    );
    toggleBtn.type = "button";
    toggleBtn.addEventListener("click", async () => {
      try {
        await updateDoc(doc(db, "officers", o.id), {
          active: !o.active,
          updatedAt: serverTimestamp()
        });
        showToast(o.active ? "Akses petugas dinonaktifkan." : "Akses petugas diaktifkan.");
      } catch (err) {
        showToast(`Gagal mengubah status petugas: ${err.message}`, true);
      }
    });
    actions.appendChild(toggleBtn);

    const delBtn = el("button", "btn btn-sm btn-danger-outline", "Hapus Petugas");
    delBtn.type = "button";
    delBtn.addEventListener("click", async () => {
      if (!window.confirm(`Hapus akses petugas ${o.displayName}?`)) return;
      try {
        await deleteDoc(doc(db, "officers", o.id));
        showToast("Petugas berhasil dihapus.");
      } catch (err) {
        showToast(`Gagal menghapus petugas: ${err.message}`, true);
      }
    });
    actions.appendChild(delBtn);

    card.appendChild(actions);
    container.appendChild(card);
  });
}

function switchTab(tab) {
  $("tabPatientsBtn").classList.toggle("active", tab === "patients");
  $("tabReadingsBtn").classList.toggle("active", tab === "readings");
  $("tabOfficersBtn").classList.toggle("active", tab === "officers");

  $("panelPatients").classList.toggle("hidden", tab !== "patients");
  $("panelReadings").classList.toggle("hidden", tab !== "readings");
  $("panelOfficers").classList.toggle("hidden", tab !== "officers");
}

function updateWhoHints() {
  $("hintHba1c").textContent = classifyWhoHba1c(parseFloat($("pHba1c").value));
  $("hintFpg").textContent = classifyWhoFpg(parseFloat($("pFpg").value));
  $("hintPp").textContent = classifyWhoPp(parseFloat($("pPostPrandial").value));
  $("hintRandom").textContent = classifyWhoRandom(parseFloat($("pRandomGlucose").value));
}

function openPatientModal(existing = null) {
  $("patientForm").reset();
  $("pDocId").value = existing ? existing.id : "";
  $("patientModalTitle").textContent = existing
    ? `Edit Profil Awal Pasien — ${existing.fullName}`
    : "Tambah Profil Awal Pasien (Standar WHO)";
  $("savePatientSubmitBtn").textContent = existing ? "Simpan Perubahan" : "Simpan Profil Pasien";

  if (existing) {
    $("pFullName").value = existing.fullName || "";
    $("pEmail").value = existing.patientEmail || "";
    $("pBirthDate").value = existing.birthDateIso || "";
    $("pAgeYears").value = String(existing.ageYears ?? calculateAgeFromIso(existing.birthDateIso));
    $("pGender").value = existing.gender || "Laki-laki";
    $("pDmType").value = existing.dmType || "DM2_NON_INSULIN";
    $("pAddress").value = existing.address || "";
    $("pHba1c").value = String(existing.baselineHba1c ?? "");
    $("pFpg").value = String(existing.baselineFpg ?? "");
    $("pPostPrandial").value = String(existing.baselinePostPrandial ?? "");
    $("pRandomGlucose").value = String(existing.baselineRandomGlucose ?? "");
    $("pOfficerName").value = existing.officerName || currentOfficerProfile?.displayName || "";
    $("pOfficerFacility").value = existing.officerFacility || currentOfficerProfile?.facilityName || "";
    $("pClinicalNote").value = existing.officerClinicalNote || "";
  } else {
    $("pOfficerName").value = currentOfficerProfile?.displayName || currentUser?.displayName || "Petugas Kesehatan";
    $("pOfficerFacility").value = currentOfficerProfile?.facilityName || "Puskesmas / Klinik";
    $("pAgeYears").value = "0";
  }

  updateWhoHints();
  $("patientModal").classList.remove("hidden");
}

function openFeedbackModal(reading) {
  $("fbReadingId").value = reading.id;
  $("feedbackReadingSummary").textContent = `${reading.patientName} • ${Math.round(reading.glucoseMgDl)} mg/dL (${reading.testType}) • Risiko ${reading.riskCategory}`;
  $("fbMessage").value = reading.officerFeedback || "";
  $("feedbackModal").classList.remove("hidden");
}

function wireEvents() {
  $("configForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const apiKey = $("cfgApiKey").value.trim();
    const appId = $("cfgAppId").value.trim();
    const projectId = $("cfgProjectId").value.trim() || DEFAULT_PROJECT_ID;
    const databaseId = $("cfgDatabaseId").value.trim() || DEFAULT_DATABASE_ID;

    const resolved = {
      config: {
        apiKey,
        authDomain: `${projectId}.firebaseapp.com`,
        projectId,
        storageBucket: `${projectId}.firebasestorage.app`,
        messagingSenderId: "374947240868",
        appId
      },
      databaseId,
      adminEmail: DEFAULT_ADMIN_EMAIL
    };

    if (!isValidConfig(resolved.config)) {
      showToast("Mohon masukkan Firebase Web API Key dan App ID yang valid.", true);
      return;
    }

    window.sessionStorage.setItem(SESSION_CFG_KEY, JSON.stringify(resolved));
    try {
      await bootstrapFirebase(resolved);
      showToast("Konfigurasi Firebase Web tersimpan.");
    } catch (err) {
      showToast(`Gagal inisialisasi Firebase: ${err.message}`, true);
    }
  });

  $("reconfigureBtn").addEventListener("click", () => {
    window.sessionStorage.removeItem(SESSION_CFG_KEY);
    showView("setupView");
  });

  $("googleSignInBtn").addEventListener("click", async () => {
    try {
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      await signInWithPopup(auth, provider);
    } catch (err) {
      showToast(`Login Google dibatalkan atau gagal: ${err.message}`, true);
    }
  });

  const handleSignOut = async () => {
    try {
      clearSubscriptions();
      await signOut(auth);
      showView("loginView");
    } catch (err) {
      showToast(`Gagal keluar: ${err.message}`, true);
    }
  };
  $("signOutBtn").addEventListener("click", handleSignOut);
  $("deniedSignOutBtn").addEventListener("click", handleSignOut);

  $("tabPatientsBtn").addEventListener("click", () => switchTab("patients"));
  $("tabReadingsBtn").addEventListener("click", () => switchTab("readings"));
  $("tabOfficersBtn").addEventListener("click", () => switchTab("officers"));

  $("patientSearchInput").addEventListener("input", renderPatients);
  $("riskFilterSelect").addEventListener("change", renderPatients);
  $("readingSearchInput").addEventListener("input", renderReadings);
  $("reviewFilterSelect").addEventListener("change", renderReadings);

  $("addPatientBtn").addEventListener("click", () => openPatientModal(null));
  $("closePatientModalBtn").addEventListener("click", () => $("patientModal").classList.add("hidden"));
  $("cancelPatientModalBtn").addEventListener("click", () => $("patientModal").classList.add("hidden"));

  $("pBirthDate").addEventListener("change", () => {
    $("pAgeYears").value = String(calculateAgeFromIso($("pBirthDate").value));
  });
  ["pHba1c", "pFpg", "pPostPrandial", "pRandomGlucose"].forEach((id) => {
    $(id).addEventListener("input", updateWhoHints);
  });

  $("patientForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const docId = $("pDocId").value.trim();
    const birthDateIso = $("pBirthDate").value.trim();
    const ageYears = calculateAgeFromIso(birthDateIso);
    const clinicalNote = $("pClinicalNote").value.trim();

    const sharedFields = {
      officerName: $("pOfficerName").value.trim(),
      officerFacility: $("pOfficerFacility").value.trim(),
      patientEmail: $("pEmail").value.trim().toLowerCase(),
      fullName: $("pFullName").value.trim(),
      birthDateIso,
      ageYears,
      gender: $("pGender").value,
      address: $("pAddress").value.trim(),
      dmType: $("pDmType").value,
      baselineHba1c: Number($("pHba1c").value),
      baselineFpg: Number($("pFpg").value),
      baselinePostPrandial: Number($("pPostPrandial").value),
      baselineRandomGlucose: Number($("pRandomGlucose").value),
      updatedAt: serverTimestamp()
    };

    if (clinicalNote.length > 0) {
      sharedFields.officerClinicalNote = clinicalNote;
    }

    try {
      if (docId) {
        if (clinicalNote.length === 0) {
          sharedFields.officerClinicalNote = "";
        }
        await updateDoc(doc(db, "patients", docId), sharedFields);
        showToast("Profil awal pasien berhasil diperbarui.");
      } else {
        const newId = generateId("pat");
        await setDoc(doc(db, "patients", newId), {
          patientCode: generatePatientCode(),
          officerUid: currentUser.uid,
          patientUid: "",
          reminderActive: false,
          createdAt: serverTimestamp(),
          ...sharedFields
        });
        showToast("Profil awal pasien berhasil dibuat & siap muncul di Aplikasi Android Pasien.");
      }
      $("patientModal").classList.add("hidden");
    } catch (err) {
      showToast(`Gagal menyimpan data pasien: ${err.message}`, true);
    }
  });

  $("closeFeedbackModalBtn").addEventListener("click", () => $("feedbackModal").classList.add("hidden"));
  $("cancelFeedbackModalBtn").addEventListener("click", () => $("feedbackModal").classList.add("hidden"));

  $("feedbackForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const readingId = $("fbReadingId").value.trim();
    const feedbackText = $("fbMessage").value.trim();
    if (!readingId || feedbackText.length < 3) return;

    try {
      await updateDoc(doc(db, "glucose_readings", readingId), {
        officerFeedback: feedbackText,
        reviewedByOfficer: true,
        updatedAt: serverTimestamp()
      });
      $("feedbackModal").classList.add("hidden");
      showToast("Umpan balik medis terkirim ke Aplikasi Android Pasien.");
    } catch (err) {
      showToast(`Gagal mengirim umpan balik: ${err.message}`, true);
    }
  });

  $("addOfficerBtn").addEventListener("click", () => {
    $("officerForm").reset();
    $("officerModal").classList.remove("hidden");
  });
  $("closeOfficerModalBtn").addEventListener("click", () => $("officerModal").classList.add("hidden"));
  $("cancelOfficerModalBtn").addEventListener("click", () => $("officerModal").classList.add("hidden"));

  $("officerForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const officerUid = $("oUid").value.trim();
    const displayName = $("oDisplayName").value.trim();
    const email = $("oEmail").value.trim().toLowerCase();
    const facilityName = $("oFacility").value.trim();

    if (!/^[A-Za-z0-9_\-]+$/.test(officerUid)) {
      showToast("Format UID petugas tidak valid.", true);
      return;
    }

    try {
      await setDoc(doc(db, "officers", officerUid), {
        officerUid,
        displayName,
        email,
        facilityName,
        active: true,
        createdBy: currentUser.uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      $("officerModal").classList.add("hidden");
      showToast("Akun petugas kesehatan berhasil diaktifkan.");
    } catch (err) {
      showToast(`Gagal menambah petugas: ${err.message}`, true);
    }
  });
}

async function init() {
  wireEvents();
  const resolved = await resolveFirebaseConfig();
  if (!resolved) {
    showView("setupView");
    return;
  }
  try {
    await bootstrapFirebase(resolved);
  } catch (err) {
    showToast(`Gagal memuat Firebase: ${err.message}`, true);
    showView("setupView");
  }
}

init();
