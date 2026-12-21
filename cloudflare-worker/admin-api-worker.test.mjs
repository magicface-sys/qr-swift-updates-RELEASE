import { test, beforeEach, afterEach } from "node:test";
import assert from "node:assert/strict";
import worker, {
  verifyFirebaseIdToken,
  validatePushBody,
  buildFcmMessage,
  resetCaches,
  JWKS_URL,
} from "./admin-api-worker.js";

const PROJECT = "demo-switz";
const ADMIN = "admin_uid_1";
const OTHER = "other_uid_2";
const KID = "kid-1";
const subtle = globalThis.crypto.subtle;

const b64u = (buf) => Buffer.from(buf).toString("base64url");
const enc = (o) => b64u(Buffer.from(JSON.stringify(o)));

async function genKey() {
  return subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"]
  );
}

const goodKeys = await genKey();
const otherKeys = await genKey();
const goodJwk = { ...(await subtle.exportKey("jwk", goodKeys.publicKey)), kid: KID, alg: "RS256", use: "sig" };

async function mint(overrides = {}, signKey = goodKeys.privateKey) {
  const now = Math.floor(Date.now() / 1000);
  const claims = {
    iss: "https://securetoken.google.com/" + PROJECT,
    aud: PROJECT,
    sub: ADMIN,
    iat: now - 10,
    exp: now + 3600,
    email_verified: true,
    ...overrides,
  };
  const head = enc({ alg: "RS256", kid: KID, typ: "JWT" });
  const body = enc(claims);
  const sig = await subtle.sign("RSASSA-PKCS1-v1_5", signKey, Buffer.from(head + "." + body));
  return head + "." + body + "." + b64u(sig);
}

// FCM service account (fake, generated)
const saKeys = await genKey();
const saPem =
  "-----BEGIN PRIVATE KEY-----\n" +
  Buffer.from(await subtle.exportKey("pkcs8", saKeys.privateKey)).toString("base64").replace(/(.{64})/g, "$1\n") +
  "\n-----END PRIVATE KEY-----\n";
const SA_JSON = JSON.stringify({
  project_id: PROJECT,
  client_email: "sa@demo-switz.iam.gserviceaccount.com",
  private_key: saPem,
  token_uri: "https://oauth2.googleapis.com/token",
});

const env = {
  FIREBASE_PROJECT_ID: PROJECT,
  ADMIN_UIDS: ADMIN + ", another_admin",
  GITHUB_REPO: "magicface-sys/qr-swift-updates-release",
  FCM_TOPIC: "switz-all",
  FCM_SERVICE_ACCOUNT_JSON: SA_JSON,
  GITHUB_TOKEN: "ghp_FAKE_TOKEN",
};

let calls;
let release; // mutable GitHub release fixture
const realFetch = globalThis.fetch;

beforeEach(() => {
  resetCaches();
  calls = [];
  release = { id: 42, tag_name: "v2.5.0", name: "Switz 2.5.0", draft: true, prerelease: false, html_url: "https://github.com/magicface-sys/qr-swift-updates-release/releases/tag/v2.5.0", published_at: null, assets: [{}, {}] };
  globalThis.fetch = async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (init.method || "GET").toUpperCase();
    calls.push({ url, method, init });
    if (url === JWKS_URL) {
      return new Response(JSON.stringify({ keys: [goodJwk] }), { status: 200, headers: { "cache-control": "public, max-age=3600" } });
    }
    if (url === "https://oauth2.googleapis.com/token") {
      return new Response(JSON.stringify({ access_token: "fake-access", expires_in: 3600 }), { status: 200 });
    }
    if (url.startsWith("https://fcm.googleapis.com/v1/projects/")) {
      return new Response(JSON.stringify({ name: "projects/demo-switz/messages/123" }), { status: 200 });
    }
    if (url.startsWith("https://api.github.com/repos/")) {
      if (method === "GET" && url.includes("/releases?")) return new Response(JSON.stringify([release]), { status: 200 });
      if (method === "GET") return new Response(JSON.stringify(release), { status: 200 });
      if (method === "PATCH") return new Response(JSON.stringify({ ...release, draft: false }), { status: 200 });
    }
    return new Response("nope", { status: 500 });
  };
});

afterEach(() => {
  globalThis.fetch = realFetch;
});

const req = (path, { method = "GET", token, body, headers = {} } = {}) =>
  new Request("https://admin.example.workers.dev" + path, {
    method,
    headers: { ...(token ? { authorization: "Bearer " + token } : {}), ...(body ? { "content-type": "application/json" } : {}), ...headers },
    body: body === undefined ? undefined : typeof body === "string" ? body : JSON.stringify(body),
  });

const run = (r) => worker.fetch(r, env);
const j = async (res) => res.json();

/* ---------------- token verification ---------------- */

test("valid admin token passes", async () => {
  const claims = await verifyFirebaseIdToken(await mint(), env);
  assert.equal(claims.sub, ADMIN);
});

test("wrong aud / wrong iss / expired / bad signature / unverified email are 401", async () => {
  const cases = [
    await mint({ aud: "other-project" }),
    await mint({ iss: "https://securetoken.google.com/other" }),
    await mint({ exp: Math.floor(Date.now() / 1000) - 5 }),
    await mint({}, otherKeys.privateKey),
    await mint({ email_verified: false }),
    await mint({ iat: Math.floor(Date.now() / 1000) + 600 }),
    await mint({ sub: "" }),
    "garbage.token.value",
    "notatoken",
  ];
  for (const t of cases) {
    await assert.rejects(() => verifyFirebaseIdToken(t, env), (e) => e.status === 401);
  }
});

test("non-admin uid is 403 via verify and via HTTP", async () => {
  const t = await mint({ sub: OTHER });
  await assert.rejects(() => verifyFirebaseIdToken(t, env), (e) => e.status === 403 && e.code === "not_admin");
  const res = await run(req("/releases", { token: t }));
  assert.equal(res.status, 403);
  assert.deepEqual(await j(res), { ok: false, error: "not_admin" });
});

test("missing / malformed Authorization header is 401", async () => {
  let res = await run(req("/releases"));
  assert.equal(res.status, 401);
  res = await run(req("/releases", { headers: { authorization: "Basic abc" } }));
  assert.equal(res.status, 401);
  res = await run(req("/push", { method: "POST", body: { title: "a" } }));
  assert.equal(res.status, 401);
});

test("JWKS is cached between requests", async () => {
  const t = await mint();
  await verifyFirebaseIdToken(t, env);
  await verifyFirebaseIdToken(t, env);
  assert.equal(calls.filter((c) => c.url === JWKS_URL).length, 1);
});

/* ---------------- push validation ---------------- */

test("validatePushBody accepts valid input and strips control characters", () => {
  const r = validatePushBody({ title: "Hi\nthere\u0007", body: "Body\ttext", kind: "TIP" });
  assert.equal(r.ok, true);
  assert.deepEqual(r.value, { title: "Hi there", body: "Body text", kind: "TIP", url: "" });
  const u = validatePushBody({ title: "T", body: "B", kind: "UPDATE", url: "https://github.com/magicface-sys/qr-swift-updates-release/releases/latest" });
  assert.equal(u.ok, true);
});

test("validatePushBody rejects bad input", () => {
  const ok = { title: "T", body: "B", kind: "TIP" };
  const bad = [
    null,
    [],
    "x",
    {},
    { ...ok, title: "x".repeat(66) },
    { ...ok, title: "" },
    { ...ok, title: "\n\n" },
    { ...ok, body: "x".repeat(241) },
    { ...ok, body: undefined },
    { ...ok, kind: "SPAM" },
    { ...ok, kind: undefined },
    { ...ok, url: "https://evil.example.com/" },
    { ...ok, url: "http://github.com/magicface-sys/x" },
    { ...ok, url: 5 },
    { ...ok, title: 5 },
  ];
  for (const b of bad) assert.equal(validatePushBody(b).ok, false, JSON.stringify(b));
});

test("POST /push with invalid body is 400 and sends nothing", async () => {
  const res = await run(req("/push", { method: "POST", token: await mint(), body: { title: "x".repeat(66), body: "b", kind: "TIP" } }));
  assert.equal(res.status, 400);
  assert.equal(calls.filter((c) => c.url.includes("fcm.googleapis.com")).length, 0);
});

test("buildFcmMessage is data-only, to the topic, HIGH priority", () => {
  const m = buildFcmMessage("switz-all", { title: "T", body: "B", kind: "UPDATE", url: "" }, 1700000000000);
  assert.equal(m.message.topic, "switz-all");
  assert.equal(m.message.notification, undefined);
  assert.deepEqual(m.message.data, { title: "T", body: "B", kind: "UPDATE", url: "", sentAt: "1700000000000" });
  assert.equal(m.message.android.priority, "HIGH");
});

test("POST /push sends one FCM v1 message with a service-account OAuth token", async () => {
  const res = await run(req("/push", { method: "POST", token: await mint(), body: { title: "Hello", body: "World", kind: "ANNOUNCEMENT" } }));
  assert.equal(res.status, 200);
  assert.deepEqual(await j(res), { ok: true, messageId: "projects/demo-switz/messages/123" });
  const oauth = calls.find((c) => c.url === "https://oauth2.googleapis.com/token");
  assert.ok(oauth);
  assert.match(String(oauth.init.body), /grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer/);
  const sends = calls.filter((c) => c.url === "https://fcm.googleapis.com/v1/projects/demo-switz/messages:send");
  assert.equal(sends.length, 1);
  assert.equal(sends[0].init.headers.authorization, "Bearer fake-access");
  const sent = JSON.parse(sends[0].init.body);
  assert.equal(sent.message.topic, "switz-all");
  assert.equal(sent.message.android.priority, "HIGH");
  assert.equal(sent.message.notification, undefined);
  assert.equal(sent.message.data.title, "Hello");
  assert.equal(sent.message.data.kind, "ANNOUNCEMENT");
  assert.equal(sent.message.data.url, "");
  assert.match(sent.message.data.sentAt, /^\d+$/);
});

test("FCM failure is 502 and does not leak secrets", async () => {
  const prev = globalThis.fetch;
  globalThis.fetch = async (u, i) => (String(u).includes("fcm.googleapis.com") ? new Response("secret-detail", { status: 500 }) : prev(u, i));
  const res = await run(req("/push", { method: "POST", token: await mint(), body: { title: "a", body: "b", kind: "TIP" } }));
  assert.equal(res.status, 502);
  const text = JSON.stringify(await j(res));
  assert.equal(text, JSON.stringify({ ok: false, error: "fcm_failed" }));
});

/* ---------------- releases ---------------- */

test("GET /releases maps GitHub releases and sends required headers", async () => {
  const res = await run(req("/releases", { token: await mint() }));
  assert.equal(res.status, 200);
  const body = await j(res);
  assert.deepEqual(body, {
    ok: true,
    releases: [{ id: 42, tag: "v2.5.0", name: "Switz 2.5.0", draft: true, prerelease: false, htmlUrl: release.html_url, publishedAt: null, assetCount: 2 }],
  });
  const gh = calls.find((c) => c.url.startsWith("https://api.github.com/repos/magicface-sys/qr-swift-updates-release/releases"));
  assert.equal(gh.init.headers.authorization, "Bearer ghp_FAKE_TOKEN");
  assert.equal(gh.init.headers.accept, "application/vnd.github+json");
  assert.equal(gh.init.headers["x-github-api-version"], "2022-11-28");
  assert.ok(gh.init.headers["user-agent"]);
});

test("publish refuses a non-draft release", async () => {
  release.draft = false;
  const res = await run(req("/releases/publish", { method: "POST", token: await mint(), body: { releaseId: 42 } }));
  assert.equal(res.status, 400);
  assert.deepEqual(await j(res), { ok: false, error: "already_published" });
  assert.equal(calls.filter((c) => c.method === "PATCH").length, 0);
});

test("publish refuses a prerelease", async () => {
  release.prerelease = true;
  const res = await run(req("/releases/publish", { method: "POST", token: await mint(), body: { releaseId: 42 } }));
  assert.equal(res.status, 400);
  assert.equal(calls.filter((c) => c.method === "PATCH").length, 0);
});

test("publish publishes a draft with make_latest", async () => {
  const res = await run(req("/releases/publish", { method: "POST", token: await mint(), body: { releaseId: 42 } }));
  assert.equal(res.status, 200);
  assert.deepEqual(await j(res), { ok: true, tag: "v2.5.0", htmlUrl: release.html_url });
  const patch = calls.find((c) => c.method === "PATCH");
  assert.ok(patch.url.endsWith("/releases/42"));
  assert.deepEqual(JSON.parse(patch.init.body), { draft: false, make_latest: "true" });
});

test("publish validates releaseId strictly", async () => {
  for (const id of ["42", 4.5, -1, 0, null, undefined, "../x", 1e20]) {
    const res = await run(req("/releases/publish", { method: "POST", token: await mint(), body: { releaseId: id } }));
    assert.equal(res.status, 400, String(id));
  }
  assert.equal(calls.filter((c) => c.url.startsWith("https://api.github.com")).length, 0);
});

/* ---------------- routing / limits ---------------- */

test("health needs no auth", async () => {
  const res = await run(req("/health"));
  assert.equal(res.status, 200);
  assert.deepEqual(await j(res), { ok: true });
});

test("oversize body is 413", async () => {
  const big = JSON.stringify({ title: "a", body: "x".repeat(5000), kind: "TIP" });
  const res = await run(req("/push", { method: "POST", token: await mint(), body: big }));
  assert.equal(res.status, 413);
  assert.deepEqual(await j(res), { ok: false, error: "payload_too_large" });
});

test("unknown route is 404 and wrong method is 405", async () => {
  assert.equal((await run(req("/nope", { token: await mint() }))).status, 404);
  assert.equal((await run(req("/push", { token: await mint() }))).status, 405);
  assert.equal((await run(req("/health", { method: "POST", body: {} }))).status, 405);
  assert.equal((await run(req("/releases", { method: "POST", token: await mint(), body: {} }))).status, 405);
});

test("OPTIONS is 204 without wildcard CORS", async () => {
  const res = await run(req("/push", { method: "OPTIONS" }));
  assert.equal(res.status, 204);
  assert.equal(res.headers.get("access-control-allow-origin"), null);
});

test("invalid JSON is 400", async () => {
  const res = await run(req("/push", { method: "POST", token: await mint(), body: "{not json" }));
  assert.equal(res.status, 400);
});
