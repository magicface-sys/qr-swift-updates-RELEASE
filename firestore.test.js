const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const firebaseCompat = require("firebase/compat/app");
require("firebase/compat/firestore");
const serverTimestamp = () => firebaseCompat.firestore.FieldValue.serverTimestamp();

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Guest (unauthenticated) access is strictly denied across all paths", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(guestDb.collection("users").doc(ALICE_UID).get());
  await assertFails(guestDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(guestDb.collection("users").doc(ALICE_UID).collection("backups").get());
  await assertFails(
    guestDb.collection("users").doc(ALICE_UID).collection("backups").doc("b1").set({
      userId: ALICE_UID,
    })
  );
});

test("Owner can create, read, update, and delete UserAccountProfile with strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      displayName: "Alice Munesh",
      email: "alice@example.com",
      themeMode: "LIGHT",
      accentScheme: "ELECTRIC_INDIGO",
      interfaceStyle: "BALANCED_3D",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(profileRef.get());
  await assertSucceeds(
    profileRef.update({
      accentScheme: "EMERALD_CYAN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(profileRef.delete());
});

test("Owner-isolated trusted devices, append-only security events, encrypted backups, and recovery metadata enforce strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Trusted Device CRUD
  const devRef = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_01");
  await assertSucceeds(
    devRef.set({
      deviceId: "dev_01",
      userId: ALICE_UID,
      deviceLabel: "Pixel 9 Pro",
      osVersion: "Android 15",
      appVersion: "2.0.0",
      trusted: true,
      revoked: false,
      createdAt: now,
      lastActiveAt: now,
    })
  );
  await assertSucceeds(devRef.update({ revoked: true, lastActiveAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(devRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_01").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_01").delete());

  // Append-only security event
  const evtRef = aliceDb.collection("users").doc(ALICE_UID).collection("securityEvents").doc("evt_01");
  await assertSucceeds(
    evtRef.set({
      userId: ALICE_UID,
      category: "LOGIN",
      severity: "INFO",
      summary: "Google Sign-In verified on Pixel 9 Pro",
      deviceId: "dev_01",
      createdAt: now,
    })
  );
  await assertFails(evtRef.update({ summary: "tampered" }));

  // Zero-knowledge AES-256-GCM backup (rejects weak KDF iterations or cross-user read)
  const bkpRef = aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("bkp_01");
  await assertFails(
    bkpRef.set({
      userId: ALICE_UID,
      algorithm: "AES-256-GCM",
      kdf: "PBKDF2-HMAC-SHA256",
      kdfIterations: 1000,
      saltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      ivB64: "AAAAAAAAAAAAAAAA",
      ciphertextB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      integritySha256: "a".repeat(64),
      recordCount: 5,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bkpRef.set({
      userId: ALICE_UID,
      algorithm: "AES-256-GCM",
      kdf: "PBKDF2-HMAC-SHA256",
      kdfIterations: 210000,
      saltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      ivB64: "AAAAAAAAAAAAAAAA",
      ciphertextB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      integritySha256: "a".repeat(64),
      recordCount: 5,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("bkp_01").get());

  // Recovery metadata (strictly docId == 'recovery')
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("securityState").doc("recovery").set({
      userId: ALICE_UID,
      recoveryCodeSaltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      recoveryCodeHashes: ["b".repeat(64)],
      riskScore: 12,
      riskLevel: "LOW",
      sharedNetworkAppealSubmitted: false,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("securityState").doc("other").set({
      userId: ALICE_UID,
      recoveryCodeSaltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      recoveryCodeHashes: [],
      riskScore: 10,
      riskLevel: "LOW",
      sharedNetworkAppealSubmitted: false,
      updatedAt: now,
    })
  );
});

test("Rejects cross-user access, shadow fields, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const futureDate = new Date(Date.now() + 86400000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      themeMode: "DARK",
      accentScheme: "ELECTRIC_INDIGO",
      interfaceStyle: "BALANCED_3D",
      createdAt: futureDate,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      themeMode: "DARK",
      accentScheme: "ELECTRIC_INDIGO",
      interfaceStyle: "BALANCED_3D",
      admin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("AI Website Studio projects enforce owner-only CRUD, strict schema, immutability, and payload limits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  const siteRef = aliceDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_01");
  const validSite = {
    userId: ALICE_UID,
    siteId: "site_01",
    name: "Urban Loom Studio",
    slug: "urban-loom-studio",
    category: "CLOTHING_STORE",
    deploymentStatus: "DRAFT",
    hostingProvider: "CLOUDFLARE_PAGES",
    publishedUrl: "",
    payloadJson: JSON.stringify({ id: "site_01", name: "Urban Loom Studio" }),
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated access denied
  await assertFails(guestDb.collection("users").doc(ALICE_UID).collection("websites").get());
  await assertFails(guestDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_01").set(validSite));

  // Owner create, read, list, update
  await assertSucceeds(siteRef.set(validSite));
  await assertSucceeds(siteRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("websites").get());
  await assertSucceeds(
    siteRef.update({
      deploymentStatus: "PUBLISHED",
      publishedUrl: "https://urban-loom-studio.pages.dev",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_01").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_01").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable siteId / createdAt tampering denied
  await assertFails(
    siteRef.update({
      siteId: "other_id",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    siteRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Oversized payload denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_huge").set({
      ...validSite,
      siteId: "site_huge",
      payloadJson: "x".repeat(720001),
    })
  );

  // Non-HTTPS publishedUrl (e.g. javascript: or http:) denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_bad_url").set({
      ...validSite,
      siteId: "site_bad_url",
      publishedUrl: "javascript:alert(1)",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("websites").doc("site_http_url").set({
      ...validSite,
      siteId: "site_http_url",
      publishedUrl: "http://insecure.example.com",
    })
  );

  // Non-HTTPS profile photoUrl denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      photoUrl: "javascript:alert(1)",
      themeMode: "DARK",
      accentScheme: "ELECTRIC_INDIGO",
      interfaceStyle: "BALANCED_3D",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner delete allowed
  await assertSucceeds(siteRef.delete());
});


// ---------------------------------------------------------------------------
// Admin system: appConfig/global, admins/{uid}, adminAudit/{id}
// ---------------------------------------------------------------------------
const ADMIN_UID = "admin_789";

async function seedAdmin(uid = ADMIN_UID) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(uid).set({ createdBy: "console" });
  });
}

function adminDb(emailVerified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, { email_verified: emailVerified }).firestore();
}

function validConfig(overrides = {}) {
  return {
    maintenanceEnabled: false,
    maintenanceMessage: "Back soon",
    minVersionCode: 10,
    forceUpdateMessage: "Please update",
    updateUrl: "https://github.com/magicface-sys/qr-swift-updates-release/releases/latest",
    latestVersionName: "2.5.0",
    features: { productFinder: true, websiteStudio: false },
    updatedAt: serverTimestamp(),
    updatedBy: ADMIN_UID,
    ...overrides,
  };
}

test("appConfig/global: guest can get but cannot list or write", async () => {
  await seedAdmin();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("appConfig").doc("global").set({ maintenanceEnabled: false });
  });
  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(guestDb.collection("appConfig").doc("global").get());
  await assertFails(guestDb.collection("appConfig").get());
  await assertFails(guestDb.collection("appConfig").doc("global").set(validConfig()));
  await assertFails(guestDb.collection("appConfig").doc("other").get());
});

test("appConfig/global: signed-in non-admin cannot write", async () => {
  await seedAdmin();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  await assertFails(
    aliceDb.collection("appConfig").doc("global").set(validConfig({ updatedBy: ALICE_UID }))
  );
});

test("appConfig/global: admin with verified email can create and update a valid config", async () => {
  await seedAdmin();
  const ref = adminDb().collection("appConfig").doc("global");
  await assertSucceeds(ref.set(validConfig()));
  await assertSucceeds(ref.update({ maintenanceEnabled: true, updatedAt: serverTimestamp(), updatedBy: ADMIN_UID }));
  await assertSucceeds(ref.set({ updatedAt: serverTimestamp(), updatedBy: ADMIN_UID, updateUrl: "" }));
  await assertFails(ref.delete());
});

test("appConfig/global: admin with unverified email is denied", async () => {
  await seedAdmin();
  await assertFails(adminDb(false).collection("appConfig").doc("global").set(validConfig()));
});

test("appConfig/global: invalid shapes are denied even for admins", async () => {
  await seedAdmin();
  const ref = adminDb().collection("appConfig").doc("global");
  await assertFails(ref.set(validConfig({ unknownKey: 1 })));
  await assertFails(ref.set(validConfig({ maintenanceMessage: "x".repeat(301) })));
  await assertFails(ref.set(validConfig({ forceUpdateMessage: "x".repeat(301) })));
  await assertFails(ref.set(validConfig({ latestVersionName: "x".repeat(33) })));
  await assertFails(ref.set(validConfig({ updateUrl: "https://evil.example.com/magicface-sys/" })));
  await assertFails(ref.set(validConfig({ updateUrl: "http://github.com/magicface-sys/x" })));
  await assertFails(ref.set(validConfig({ updateUrl: "https://github.com/other-org/x" })));
  await assertFails(ref.set(validConfig({ features: { productFinder: true, evilFlag: true } })));
  await assertFails(ref.set(validConfig({ features: { productFinder: "yes" } })));
  await assertFails(ref.set(validConfig({ updatedAt: new Date() })));
  await assertFails(ref.set(validConfig({ updatedBy: ALICE_UID })));
  await assertFails(ref.set(validConfig({ minVersionCode: -1 })));
  await assertFails(ref.set(validConfig({ minVersionCode: "10" })));
  await assertFails(ref.set(validConfig({ maintenanceEnabled: "true" })));
});

test("admins/{uid}: readable only by its owner, never writable or listable", async () => {
  await seedAdmin();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(ownerDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(aliceDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(guestDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(ownerDb.collection("admins").get());
  await assertFails(ownerDb.collection("admins").doc(ADMIN_UID).set({ x: 1 }));
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ x: 1 }));
  await assertFails(ownerDb.collection("admins").doc(ADMIN_UID).delete());
});

test("adminAudit: admin-only append-only log with strict shape", async () => {
  await seedAdmin();
  const db = adminDb();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const entry = () => ({ action: "config.update", summary: "Enabled maintenance", uid: ADMIN_UID, createdAt: serverTimestamp() });

  const ref = db.collection("adminAudit").doc("a1");
  await assertSucceeds(ref.set(entry()));
  await assertSucceeds(ref.get());
  await assertSucceeds(db.collection("adminAudit").get());

  await assertFails(aliceDb.collection("adminAudit").doc("a2").set({ ...entry(), uid: ALICE_UID }));
  await assertFails(aliceDb.collection("adminAudit").get());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("adminAudit").get());
  await assertFails(adminDb(false).collection("adminAudit").doc("a3").set(entry()));

  await assertFails(db.collection("adminAudit").doc("b1").set({ ...entry(), extra: true }));
  await assertFails(db.collection("adminAudit").doc("b2").set({ ...entry(), uid: ALICE_UID }));
  await assertFails(db.collection("adminAudit").doc("b3").set({ ...entry(), createdAt: new Date() }));
  await assertFails(db.collection("adminAudit").doc("b4").set({ ...entry(), action: "" }));
  await assertFails(db.collection("adminAudit").doc("b5").set({ ...entry(), summary: "x".repeat(241) }));

  await assertFails(ref.update({ summary: "tampered" }));
  await assertFails(ref.delete());
});
