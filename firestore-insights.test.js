// Rules tests for the opt-in insights, mapping submissions and approved mappings.
// Run with the Firestore emulator: firebase emulators:exec --only firestore "node --test firestore-insights.test.js"
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const firebaseCompat = require("firebase/compat/app");
require("firebase/compat/firestore");
const ts = () => firebaseCompat.firestore.FieldValue.serverTimestamp();

let testEnv;
const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const ALICE = "alice_123";
const BOB = "bob_456";
const ADMIN = "admin_1";

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: process.env.GCP_PROJECT || "demo-no-project",
    firestore: { rules: fs.readFileSync("./firestore.rules", "utf8"), host, port: parseInt(portStr, 10) },
  });
});
after(async () => { if (testEnv) await testEnv.cleanup(); });
let adminInstance = null;
beforeEach(async () => {
  await testEnv.clearFirestore();
  adminInstance = null;
});

// Same pattern as firestore.test.js: seed the admin allowlist entry, one Firestore client per admin session.
async function seedAdmin() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN).set({ createdBy: "console" });
  });
}
const user = (uid) => testEnv.authenticatedContext(uid, { email_verified: true }).firestore();
const admin = () => (adminInstance ||= user(ADMIN));

const profile = (uid, extra = {}) => ({
  uid, email: `${uid}@example.com`, displayName: "Asha", deviceName: "Asha's phone", deviceModel: "Google Pixel 8",
  osVersion: "Android 15 (API 35)", appVersion: "2.7.0", appVersionCode: 13,
  firstSeen: ts(), consentAt: ts(), lastSeen: ts(), ...extra,
});
const event = (uid, extra = {}) => ({
  uid, type: "lookup", mode: "FMCG", outcome: "found", source: "photo", appVersion: "2.7.0", ts: ts(), ...extra,
});
const submission = (uid, extra = {}) => ({
  uid, queryKey: "fresho beetroot 300", itemKey: "10000047", itemKind: "SKU", itemName: "fresho! Beetroot 300 g",
  packSize: "300 g", brand: "fresho!", ean: "", status: "pending", createdAt: ts(), ...extra,
});
const approved = (extra = {}) => ({
  queryKey: "fresho beetroot 300", itemKey: "10000047", itemKind: "SKU", itemName: "fresho! Beetroot 300 g",
  packSize: "300 g", brand: "fresho!", ean: "", approvedAt: ts(), approvedBy: ADMIN, ...extra,
});

test("profile: owner creates and updates, others and guests are denied, admin can list", async () => {
  await seedAdmin();
  await assertSucceeds(user(ALICE).collection("insightProfiles").doc(ALICE).set(profile(ALICE)));
  await assertSucceeds(user(ALICE).collection("insightProfiles").doc(ALICE).update({ appVersion: "2.7.1", lastSeen: ts() }));
  await assertFails(user(BOB).collection("insightProfiles").doc(ALICE).get());
  await assertFails(user(BOB).collection("insightProfiles").get());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("insightProfiles").doc(ALICE).get());
  await assertSucceeds(admin().collection("insightProfiles").get());
});

test("profile: cannot be created for someone else or with extra fields", async () => {
  await assertFails(user(BOB).collection("insightProfiles").doc(ALICE).set(profile(ALICE)));
  await assertFails(user(ALICE).collection("insightProfiles").doc(ALICE).set(profile(ALICE, { password: "x" })));
  await assertFails(user(ALICE).collection("insightProfiles").doc(ALICE).set(profile(BOB)));
});

test("profile: owner can delete it (switching sharing off)", async () => {
  await user(ALICE).collection("insightProfiles").doc(ALICE).set(profile(ALICE));
  await assertSucceeds(user(ALICE).collection("insightProfiles").doc(ALICE).delete());
});

test("events: valid lines are accepted, search text and forged uid are not", async () => {
  const col = user(ALICE).collection("insightEvents");
  await assertSucceeds(col.add(event(ALICE)));
  await assertFails(col.add(event(ALICE, { query: "nutella" })));
  await assertFails(col.add(event(BOB)));
  await assertFails(col.add(event(ALICE, { type: "keylog" })));
  await assertFails(col.add(event(ALICE, { mode: "SOMETHING" })));
  await assertFails(col.add(event(ALICE, { ts: new Date(Date.now() - 86400000) })));
});

test("events: append-only; owner reads/deletes own, others cannot; admin reads all", async () => {
  await seedAdmin();
  const ref = await user(ALICE).collection("insightEvents").add(event(ALICE));
  await assertFails(ref.update({ outcome: "error" }));
  await assertSucceeds(user(ALICE).collection("insightEvents").where("uid", "==", ALICE).get());
  await assertFails(user(BOB).collection("insightEvents").where("uid", "==", ALICE).get());
  await assertFails(user(BOB).collection("insightEvents").get());
  await assertSucceeds(admin().collection("insightEvents").get());
  await assertFails(user(BOB).collection("insightEvents").doc(ref.id).delete());
  await assertSucceeds(user(ALICE).collection("insightEvents").doc(ref.id).delete());
});

test("submissions: id must start with the uid, must be pending, owner can retry while pending", async () => {
  const col = user(ALICE).collection("mappingSubmissions");
  await assertSucceeds(col.doc(`${ALICE}_abc123`).set(submission(ALICE)));
  await assertSucceeds(col.doc(`${ALICE}_abc123`).set(submission(ALICE)));
  await assertFails(col.doc(`${BOB}_abc123`).set(submission(ALICE)));
  await assertFails(col.doc(`${ALICE}_def456`).set(submission(ALICE, { status: "approved" })));
  await assertFails(col.doc(`${ALICE}_def457`).set(submission(ALICE, { queryKey: "x" })));
  await assertFails(col.doc(`${ALICE}_def458`).set(submission(ALICE, { itemKind: "OTHER" })));
});

test("submissions: users cannot approve; admin approves; others cannot read", async () => {
  await seedAdmin();
  await user(ALICE).collection("mappingSubmissions").doc(`${ALICE}_abc123`).set(submission(ALICE));
  await assertFails(user(ALICE).collection("mappingSubmissions").doc(`${ALICE}_abc123`).update({ status: "approved" }));
  await assertFails(user(BOB).collection("mappingSubmissions").doc(`${ALICE}_abc123`).get());
  await assertSucceeds(admin().collection("mappingSubmissions").doc(`${ALICE}_abc123`).update({ status: "approved" }));
  await assertFails(admin().collection("mappingSubmissions").doc(`${ALICE}_abc123`).update({ itemName: "Changed" }));
  await assertFails(user(ALICE).collection("mappingSubmissions").doc(`${ALICE}_abc123`).set(submission(ALICE)));
});

test("approvedMappings: signed-in users read, only admin writes", async () => {
  await seedAdmin();
  await assertSucceeds(admin().collection("approvedMappings").doc("m1").set(approved()));
  await assertSucceeds(user(BOB).collection("approvedMappings").get());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("approvedMappings").get());
  await assertFails(user(BOB).collection("approvedMappings").doc("m2").set(approved({ approvedBy: BOB })));
  await assertFails(admin().collection("approvedMappings").doc("m3").set(approved({ approvedBy: BOB })));
  await assertFails(admin().collection("approvedMappings").doc("m4").set(approved({ email: "a@b.c" })));
  await assertSucceeds(admin().collection("approvedMappings").doc("m1").delete());
});

test("a signed-in user who is not in admins cannot act as admin even with a verified e-mail", async () => {
  await assertFails(user(BOB).collection("insightProfiles").get());
  await assertFails(user(BOB).collection("approvedMappings").doc("x").set(approved({ approvedBy: BOB })));
});
