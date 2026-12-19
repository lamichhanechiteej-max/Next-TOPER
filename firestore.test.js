const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_chiteej";
const ADMIN_EMAIL = "lamichhanechiteej@gmail.com";
const ALICE_UID = "alice_student";
const ALICE_EMAIL = "alice@example.com";
const BOB_UID = "bob_student";
const BOB_EMAIL = "bob@example.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function adminCtx() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function studentCtx(uid, email) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: true })
    .firestore();
}

test("Unauthenticated users cannot read or write protected collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("resources").where("visibility", "==", "public").get());
  await assertFails(db.collection("payment_reports").where("userId", "==", ALICE_UID).get());
});

test("User profile creation enforces student defaults and protects super admin role", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const now = pastDate();

  // Student cannot self-assign super_admin or active subscription
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: ALICE_EMAIL,
      role: "super_admin",
      subscriptionStatus: "active",
      planType: "admin_free",
      freeAccess: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid student profile create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      email: ALICE_EMAIL,
      role: "student",
      subscriptionStatus: "inactive",
      planType: "none",
      freeAccess: false,
      selectedClass: 10,
      language: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Student cannot escalate subscription status on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      planType: "yearly",
      updatedAt: pastDate(1000),
    })
  );

  // Student can update preferences and streak
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      currentStreak: 3,
      longestStreak: 3,
      lastStudyDate: "2026-12-19",
      updatedAt: pastDate(500),
    })
  );

  // Super admin with verified email can create own super_admin profile
  const adminDb = adminCtx();
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Chiteej",
      email: ADMIN_EMAIL,
      role: "super_admin",
      subscriptionStatus: "active",
      planType: "admin_free",
      freeAccess: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofed unverified admin email is rejected
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  await assertFails(spoofDb.collection("users").get());
  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      displayName: "Fake",
      email: ADMIN_EMAIL,
      role: "super_admin",
      subscriptionStatus: "active",
      planType: "admin_free",
      freeAccess: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super admin can activate Alice's subscription
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "active",
      planType: "monthly",
      updatedAt: pastDate(100),
    })
  );
});

test("Private student PDFs are strictly isolated to owner", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const bobDb = studentCtx(BOB_UID, BOB_EMAIL);
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private_pdfs").doc("pdf_1").set({
      userId: ALICE_UID,
      title: "My Algebra Notes",
      fileSizeBytes: 102400,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private_pdfs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private_pdfs").doc("pdf_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private_pdfs").get()
  );
});

test("Resources can only be published by super admin and read via public query", async () => {
  const adminDb = adminCtx();
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const now = pastDate();

  // Student cannot upload official public resources
  await assertFails(
    aliceDb.collection("resources").doc("res_1").set({
      ownerId: ALICE_UID,
      title: "Unauthorized PDF",
      classLevel: 10,
      subject: "Mathematics",
      chapter: "Sets",
      lessonNumber: 1,
      contentType: "PDF",
      visibility: "public",
      fileSizeBytes: 1024,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin can publish
  await assertSucceeds(
    adminDb.collection("resources").doc("res_1").set({
      ownerId: ADMIN_UID,
      title: "Class 10 Sets Guide",
      classLevel: 10,
      subject: "Mathematics",
      chapter: "Sets",
      lessonNumber: 1,
      contentType: "PDF",
      visibility: "public",
      fileSizeBytes: 512000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered public query succeeds for student
  await assertSucceeds(
    aliceDb.collection("resources").where("visibility", "==", "public").get()
  );
});

test("Payment reports enforce exact pricing, privacy, and admin-only review", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const bobDb = studentCtx(BOB_UID, BOB_EMAIL);
  const adminDb = adminCtx();
  const now = pastDate();

  // Mismatched amount rejected (monthly must be 50, not 20)
  await assertFails(
    aliceDb.collection("payment_reports").doc("rep_bad").set({
      userId: ALICE_UID,
      studentName: "Alice",
      studentEmail: ALICE_EMAIL,
      planType: "monthly",
      claimedAmountNpr: 20,
      provider: "qr",
      status: "pending",
      subscriptionActivated: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Self-approval on create rejected
  await assertFails(
    aliceDb.collection("payment_reports").doc("rep_auto").set({
      userId: ALICE_UID,
      studentName: "Alice",
      studentEmail: ALICE_EMAIL,
      planType: "weekly",
      claimedAmountNpr: 20,
      provider: "qr",
      status: "approved",
      subscriptionActivated: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending QR report (1 Week = NPR 20) succeeds
  await assertSucceeds(
    aliceDb.collection("payment_reports").doc("rep_1").set({
      userId: ALICE_UID,
      studentName: "Alice",
      studentEmail: ALICE_EMAIL,
      planType: "weekly",
      claimedAmountNpr: 20,
      provider: "qr",
      transactionRef: "TXN12345",
      message: "Paid NPR 20 via QR, please approve 1 week AI plan",
      status: "pending",
      adminReply: "",
      internalNote: "",
      subscriptionActivated: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending QR report (1 Month = NPR 50) succeeds
  await assertSucceeds(
    aliceDb.collection("payment_reports").doc("rep_2").set({
      userId: ALICE_UID,
      studentName: "Alice",
      studentEmail: ALICE_EMAIL,
      planType: "monthly",
      claimedAmountNpr: 50,
      provider: "qr",
      message: "Paid NPR 50 via QR for 1 month AI boost",
      status: "pending",
      adminReply: "",
      internalNote: "",
      subscriptionActivated: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's payment report or list all reports
  await assertFails(bobDb.collection("payment_reports").doc("rep_1").get());
  await assertFails(bobDb.collection("payment_reports").get());

  // Alice can query her own reports, cannot approve
  await assertSucceeds(
    aliceDb.collection("payment_reports").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(
    aliceDb.collection("payment_reports").doc("rep_1").update({
      status: "approved",
      subscriptionActivated: true,
      updatedAt: pastDate(500),
    })
  );

  // Super admin can review and privately reply
  await assertSucceeds(
    adminDb.collection("payment_reports").doc("rep_1").update({
      status: "approved",
      adminReply: "Verified on QR statement. 50 AI/day activated!",
      internalNote: "Matched ref TXN12345",
      subscriptionActivated: true,
      updatedAt: pastDate(100),
    })
  );
});

test("Daily AI counter cannot be reset or decreased on the same day by a student", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      email: ALICE_EMAIL,
      role: "student",
      subscriptionStatus: "inactive",
      planType: "none",
      freeAccess: false,
      aiDailyDate: "2026-12-19",
      aiDailyCount: 5,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot decrease same-day count
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      aiDailyDate: "2026-12-19",
      aiDailyCount: 0,
      updatedAt: pastDate(500),
    })
  );

  // Can increment same-day count
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      aiDailyDate: "2026-12-19",
      aiDailyCount: 6,
      updatedAt: pastDate(300),
    })
  );

  // Can reset to 1 on a strictly newer calendar date
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      aiDailyDate: "2026-12-20",
      aiDailyCount: 1,
      updatedAt: pastDate(100),
    })
  );
});

test("Admin-only payment alert notifications cannot be read by students", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const bobDb = studentCtx(BOB_UID, BOB_EMAIL);
  const adminDb = adminCtx();
  const now = pastDate();

  // Alice sends admin-only payment alert when submitting report
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_pay_1").set({
      audience: "admin",
      senderId: ALICE_UID,
      title: "New payment report",
      body: "Alice submitted NPR 20 QR screenshot",
      category: "payment_alert",
      read: false,
      createdAt: now,
    })
  );

  // Students cannot read admin alerts
  await assertFails(aliceDb.collection("notifications").doc("notif_pay_1").get());
  await assertFails(bobDb.collection("notifications").doc("notif_pay_1").get());

  // Super admin can read all notifications
  await assertSucceeds(adminDb.collection("notifications").get());
});

test("Private 1:1 chat restricts reads and writes to participants", async () => {
  const aliceDb = studentCtx(ALICE_UID, ALICE_EMAIL);
  const bobDb = studentCtx(BOB_UID, BOB_EMAIL);
  const charlieDb = studentCtx("charlie_student", "charlie@example.com");
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("conversations").doc("alice_bob").set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessage: "Hi Bob!",
      lastSenderId: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc("alice_bob").collection("messages").doc("msg_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      text: "Hi Bob, ready to revise Trigonometry?",
      createdAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("conversations").where("participantIds", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("conversations").doc("alice_bob").get());
  await assertFails(
    charlieDb.collection("conversations").doc("alice_bob").collection("messages").doc("msg_1").get()
  );
});
