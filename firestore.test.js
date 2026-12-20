const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const PRIMARY_ADMIN_UID = "admin_primary_uid";
const PRIMARY_ADMIN_EMAIL = "caturwisnu13@gmail.com";

const OFFICER_UID = "officer_dr_sari";
const OFFICER_EMAIL = "dr.sari@puskesmas.id";

const PATIENT_UID = "patient_budi";
const PATIENT_EMAIL = "budi.santoso@gmail.com";

const INTRUDER_UID = "intruder_999";
const INTRUDER_EMAIL = "intruder@example.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPatientPayload(officerUid = OFFICER_UID, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    patientCode: "CD-482910",
    officerUid,
    officerName: "dr. Sari Wulandari",
    officerFacility: "Puskesmas Sehat Mandiri",
    patientUid: "",
    patientEmail: PATIENT_EMAIL,
    fullName: "Budi Santoso",
    birthDateIso: "1972-05-14",
    ageYears: 54,
    gender: "Laki-laki",
    address: "Jl. Merdeka No. 12, Bandung",
    dmType: "DM2_INSULIN",
    baselineHba1c: 8.2,
    baselineFpg: 158.0,
    baselinePostPrandial: 224.0,
    baselineRandomGlucose: 240.0,
    officerClinicalNote: "Kontrol rutin tiap bulan, pantau GDP setiap pagi.",
    reminderActive: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validReadingPayload(patientId, officerUid = OFFICER_UID, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    patientId,
    patientName: "Budi Santoso",
    officerUid,
    patientUid: PATIENT_UID,
    patientEmail: PATIENT_EMAIL,
    glucoseMgDl: 185.0,
    glucoseMmolL: 10.3,
    testType: "GD2JPP",
    whoStatus: "Hiperglikemia (Di Atas Target)",
    riskCategory: "TINGGI",
    recommendedIntervalHours: 6.0,
    nextCheckAtMillis: Date.now() + 6 * 3600 * 1000,
    nextCheckLabel: "6 jam lagi (sesuai algoritma PERKENI/Kemenkes)",
    educationSummary: "Evaluasi pola makan 3J, patuhi jadwal insulin, dan cek ulang 6 jam lagi.",
    patientNote: "Setelah makan siang",
    reviewedByOfficer: false,
    measuredAtMillis: Date.now() - 1000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are blocked from all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("officers").doc(OFFICER_UID).get());
  await assertFails(unauthDb.collection("users").doc(PATIENT_UID).get());
  await assertFails(unauthDb.collection("patients").get());
  await assertFails(unauthDb.collection("glucose_readings").get());
});

test("Strict RBAC: Patients CANNOT self-register as officer/admin or create patient records", async () => {
  const patientDb = testEnv.authenticatedContext(PATIENT_UID, {
    email: PATIENT_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext(INTRUDER_UID, {
    email: PRIMARY_ADMIN_EMAIL,
    email_verified: false, // Unverified admin email spoof MUST fail!
  }).firestore();
  const ts = new Date(Date.now() - 2000);

  // Patient cannot register themselves in /officers
  await assertFails(
    patientDb.collection("officers").doc(PATIENT_UID).set({
      officerUid: PATIENT_UID,
      displayName: "Fake Officer",
      email: PATIENT_EMAIL,
      facilityName: "Fake",
      active: true,
      createdBy: PATIENT_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient cannot register a /users doc with role='petugas'
  await assertFails(
    patientDb.collection("users").doc(PATIENT_UID).set({
      userId: PATIENT_UID,
      displayName: "Budi",
      email: PATIENT_EMAIL,
      role: "petugas",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient CAN register their own /users doc with role='pasien'
  await assertSucceeds(
    patientDb.collection("users").doc(PATIENT_UID).set({
      userId: PATIENT_UID,
      displayName: "Budi",
      email: PATIENT_EMAIL,
      role: "pasien",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient CANNOT create a patient record in /patients
  await assertFails(
    patientDb.collection("patients").doc("illegal_patient").set(validPatientPayload(PATIENT_UID))
  );

  // Unverified spoofed admin email CANNOT access /officers or create /patients
  await assertFails(spoofedAdminDb.collection("officers").get());
  await assertFails(
    spoofedAdminDb.collection("patients").doc("spoof_patient").set(validPatientPayload(INTRUDER_UID))
  );
});

test("Primary Admin registers Officer; Officer creates Patient on Web; Patient reads read-only on Android & logs glucose", async () => {
  const adminDb = testEnv.authenticatedContext(PRIMARY_ADMIN_UID, {
    email: PRIMARY_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const officerDb = testEnv.authenticatedContext(OFFICER_UID, {
    email: OFFICER_EMAIL,
    email_verified: true,
  }).firestore();
  const patientDb = testEnv.authenticatedContext(PATIENT_UID, {
    email: PATIENT_EMAIL,
    email_verified: true,
  }).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID, {
    email: INTRUDER_EMAIL,
    email_verified: true,
  }).firestore();

  const ts = new Date(Date.now() - 5000);

  // Primary Admin registers Dr. Sari in /officers
  await assertSucceeds(
    adminDb.collection("officers").doc(OFFICER_UID).set({
      officerUid: OFFICER_UID,
      displayName: "dr. Sari Wulandari",
      email: OFFICER_EMAIL,
      facilityName: "Puskesmas Sehat Mandiri",
      active: true,
      createdBy: PRIMARY_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Officer checks their own authorization document
  await assertSucceeds(officerDb.collection("officers").doc(OFFICER_UID).get());

  // Officer creates PatientProfile on Web Dashboard
  await assertSucceeds(
    officerDb.collection("patients").doc("patient_doc_1").set(validPatientPayload(OFFICER_UID))
  );

  // Patient auto-discovers profile by verified email on Android App
  await assertSucceeds(
    patientDb.collection("patients").where("patientEmail", "==", PATIENT_EMAIL).get()
  );

  // Patient binds UID on first Android login
  await assertSucceeds(
    patientDb.collection("patients").doc("patient_doc_1").update({
      patientUid: PATIENT_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Patient CANNOT edit baseline profile (strictly read-only for patient!)
  await assertFails(
    patientDb.collection("patients").doc("patient_doc_1").update({
      baselineHba1c: 5.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Patient CANNOT delete patient profile
  await assertFails(patientDb.collection("patients").doc("patient_doc_1").delete());

  // Intruder CANNOT read patient profile
  await assertFails(intruderDb.collection("patients").doc("patient_doc_1").get());

  // Patient logs glucose reading from Android App & updates patient latest summary
  await assertSucceeds(
    patientDb.collection("glucose_readings").doc("reading_1").set(
      validReadingPayload("patient_doc_1", OFFICER_UID)
    )
  );
  await assertSucceeds(
    patientDb.collection("patients").doc("patient_doc_1").update({
      lastGlucoseMgDl: 185.0,
      lastTestType: "GD2JPP",
      lastRiskCategory: "TINGGI",
      lastCheckedAtMillis: Date.now() - 1000,
      nextCheckAtMillis: Date.now() + 6 * 3600 * 1000,
      nextCheckLabel: "6 jam lagi",
      reminderActive: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Patient CANNOT spoof officerFeedback on create or update
  await assertFails(
    patientDb.collection("glucose_readings").doc("reading_spoof").set(
      validReadingPayload("patient_doc_1", OFFICER_UID, { reviewedByOfficer: true })
    )
  );
  await assertFails(
    patientDb.collection("glucose_readings").doc("reading_1").update({
      officerFeedback: "Self-approved",
      reviewedByOfficer: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Officer monitors readings in real time and sends clinical feedback from Web Dashboard
  await assertSucceeds(
    officerDb.collection("glucose_readings").where("officerUid", "==", OFFICER_UID).get()
  );
  await assertSucceeds(
    officerDb.collection("glucose_readings").doc("reading_1").update({
      officerFeedback: "Tetap pantau gula darah malam ini, lanjutkan dosis insulin.",
      reviewedByOfficer: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Primary Admin can monitor all patients and readings across the clinic
  await assertSucceeds(adminDb.collection("patients").get());
  await assertSucceeds(adminDb.collection("glucose_readings").get());
});
