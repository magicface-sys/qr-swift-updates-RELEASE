const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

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

