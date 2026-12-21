/**
 * Switz Admin API - Cloudflare Worker (zero npm dependencies).
 *
 * Endpoints (all JSON; everything except GET /health needs
 * `Authorization: Bearer <Firebase ID token>` of an allow-listed admin):
 *   GET  /health
 *   POST /push              -> FCM HTTP v1 data-only message to the topic FCM_TOPIC
 *   GET  /releases          -> newest 10 GitHub releases
 *   POST /releases/publish  -> publish a DRAFT (non-prerelease) release
 *
 * Wrangler vars / secrets: see wrangler.admin.toml.example
 *   FIREBASE_PROJECT_ID (var), ADMIN_UIDS (var), GITHUB_REPO (var), FCM_TOPIC (var, optional),
 *   FCM_SERVICE_ACCOUNT_JSON (secret), GITHUB_TOKEN (secret)
 *
 * Secrets and tokens are never logged and never echoed in error responses.
 */

export const MAX_BODY_BYTES = 4096;
export const URL_PREFIX = "https://github.com/magicface-sys/";
export const PUSH_KINDS = ["ANNOUNCEMENT", "UPDATE", "TIP"];
export const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const DEFAULT_TOPIC = "switz-all";
const USER_AGENT = "switz-admin-api";

/* ------------------------------------------------------------------ */
/* Small helpers                                                       */
/* ------------------------------------------------------------------ */

export class HttpError extends Error {
  constructor(status, code) {
    super(code);
    this.status = status;
    this.code = code;
  }
}

function json(status, obj) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
    },
  });
}

function fail(status, code) {
  return json(status, { ok: false, error: code });
}

function b64urlToBytes(s) {
  const b64 = s.replace(/-/g, "+").replace(/_/g, "/");
  const pad = b64.length % 4 === 0 ? "" : "=".repeat(4 - (b64.length % 4));
  const bin = atob(b64 + pad);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function bytesToB64url(bytes) {
  let bin = "";
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function strToB64url(str) {
  return bytesToB64url(new TextEncoder().encode(str));
}

function decodeJsonPart(part) {
  return JSON.parse(new TextDecoder().decode(b64urlToBytes(part)));
}

/** Remove control characters (incl. newlines/tabs/DEL) and trim. */
export function stripControlChars(s) {
  return String(s).replace(/[\u0000-\u001F\u007F-\u009F\u2028\u2029]/g, " ").replace(/\s+/g, " ").trim();
}

export function parseAdminUids(raw) {
  return String(raw || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
}

/* ------------------------------------------------------------------ */
/* Firebase ID token verification                                      */
/* ------------------------------------------------------------------ */

let jwksCache = { keys: null, expiresAt: 0 };

export function resetCaches() {
  jwksCache = { keys: null, expiresAt: 0 };
  fcmTokenCache = { token: null, expiresAt: 0, key: "" };
}

async function getJwks(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && jwksCache.keys && jwksCache.expiresAt > now) return jwksCache.keys;
  const res = await fetch(JWKS_URL);
  if (!res.ok) throw new HttpError(502, "jwks_unavailable");
  const body = await res.json();
  if (!body || !Array.isArray(body.keys)) throw new HttpError(502, "jwks_unavailable");
  let maxAge = 3600;
  const cc = res.headers.get("cache-control") || "";
  const m = /max-age=(\d+)/i.exec(cc);
  if (m) maxAge = Math.min(Math.max(parseInt(m[1], 10), 60), 24 * 3600);
  jwksCache = { keys: body.keys, expiresAt: now + maxAge * 1000 };
  return jwksCache.keys;
}

/**
 * Verifies a Firebase ID token. Returns the claims on success.
 * Throws HttpError(401, code) for invalid tokens and HttpError(403, "not_admin")
 * for valid tokens of non-admin users.
 * @param {string} token
 * @param {{FIREBASE_PROJECT_ID:string, ADMIN_UIDS:string}} env
 * @param {number} [nowMs]
 */
export async function verifyFirebaseIdToken(token, env, nowMs = Date.now()) {
  const projectId = env && env.FIREBASE_PROJECT_ID;
  if (!projectId) throw new HttpError(500, "server_misconfigured");
  if (typeof token !== "string" || token.length > 4096) throw new HttpError(401, "invalid_token");
  const parts = token.split(".");
  if (parts.length !== 3) throw new HttpError(401, "invalid_token");

  let header, claims;
  try {
    header = decodeJsonPart(parts[0]);
    claims = decodeJsonPart(parts[1]);
  } catch (_) {
    throw new HttpError(401, "invalid_token");
  }
  if (!header || header.alg !== "RS256" || typeof header.kid !== "string") {
    throw new HttpError(401, "invalid_token");
  }

  let keys = await getJwks();
  let jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) {
    keys = await getJwks(true);
    jwk = keys.find((k) => k.kid === header.kid);
  }
  if (!jwk) throw new HttpError(401, "invalid_token");

  let valid = false;
  try {
    const key = await crypto.subtle.importKey(
      "jwk",
      { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"]
    );
    valid = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5",
      key,
      b64urlToBytes(parts[2]),
      new TextEncoder().encode(parts[0] + "." + parts[1])
    );
  } catch (_) {
    valid = false;
  }
  if (!valid) throw new HttpError(401, "invalid_token");

  const nowSec = Math.floor(nowMs / 1000);
  if (!claims || typeof claims !== "object") throw new HttpError(401, "invalid_token");
  if (claims.iss !== "https://securetoken.google.com/" + projectId) throw new HttpError(401, "invalid_token");
  if (claims.aud !== projectId) throw new HttpError(401, "invalid_token");
  if (typeof claims.exp !== "number" || claims.exp <= nowSec) throw new HttpError(401, "token_expired");
  if (typeof claims.iat !== "number" || claims.iat > nowSec + 60) throw new HttpError(401, "invalid_token");
  if (typeof claims.sub !== "string" || claims.sub.length === 0) throw new HttpError(401, "invalid_token");
  if (claims.email_verified !== true) throw new HttpError(401, "email_not_verified");

  const admins = parseAdminUids(env.ADMIN_UIDS);
  if (!admins.includes(claims.sub)) throw new HttpError(403, "not_admin");
  return claims;
}

/* ------------------------------------------------------------------ */
/* Push validation + FCM                                               */
/* ------------------------------------------------------------------ */

/**
 * Strictly validates a /push body. Returns { ok:true, value } or { ok:false, error }.
 */
export function validatePushBody(body) {
  if (!body || typeof body !== "object" || Array.isArray(body)) return { ok: false, error: "invalid_body" };
  const { title, body: text, kind, url } = body;
  if (typeof title !== "string" || typeof text !== "string") return { ok: false, error: "invalid_body" };
  const cleanTitle = stripControlChars(title);
  const cleanBody = stripControlChars(text);
  if (cleanTitle.length < 1 || cleanTitle.length > 65) return { ok: false, error: "invalid_title" };
  if (cleanBody.length < 1 || cleanBody.length > 240) return { ok: false, error: "invalid_body_text" };
  if (typeof kind !== "string" || !PUSH_KINDS.includes(kind)) return { ok: false, error: "invalid_kind" };
  let cleanUrl = "";
  if (url !== undefined && url !== null && url !== "") {
    if (typeof url !== "string" || url.length > 300 || !url.startsWith(URL_PREFIX) || /[\s\u0000-\u001F\u007F]/.test(url)) {
      return { ok: false, error: "invalid_url" };
    }
    cleanUrl = url;
  }
  return { ok: true, value: { title: cleanTitle, body: cleanBody, kind, url: cleanUrl } };
}

/** Builds the FCM HTTP v1 request body: DATA-ONLY, HIGH priority, to a topic. */
export function buildFcmMessage(topic, { title, body, kind, url }, nowMs = Date.now()) {
  return {
    message: {
      topic,
      data: {
        title,
        body,
        kind,
        url: url || "",
        sentAt: String(nowMs),
      },
      android: { priority: "HIGH" },
    },
  };
}

let fcmTokenCache = { token: null, expiresAt: 0, key: "" };

function parseServiceAccount(raw) {
  let sa;
  try {
    sa = JSON.parse(raw);
  } catch (_) {
    throw new HttpError(500, "server_misconfigured");
  }
  if (!sa || typeof sa.client_email !== "string" || typeof sa.private_key !== "string" || typeof sa.project_id !== "string") {
    throw new HttpError(500, "server_misconfigured");
  }
  return sa;
}

function pemToPkcs8(pem) {
  const b64 = pem.replace(/-----BEGIN [A-Z ]+-----/, "").replace(/-----END [A-Z ]+-----/, "").replace(/\s+/g, "");
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out.buffer;
}

/** Mints (and caches) an OAuth2 access token from the service-account JSON. */
export async function getFcmAccessToken(saJson, nowMs = Date.now()) {
  const sa = parseServiceAccount(saJson);
  const cacheKey = sa.client_email;
  if (fcmTokenCache.token && fcmTokenCache.key === cacheKey && fcmTokenCache.expiresAt - 120000 > nowMs) {
    return fcmTokenCache.token;
  }
  const tokenUri = typeof sa.token_uri === "string" && sa.token_uri.startsWith("https://") ? sa.token_uri : "https://oauth2.googleapis.com/token";
  const iat = Math.floor(nowMs / 1000);
  const header = strToB64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = strToB64url(
    JSON.stringify({ iss: sa.client_email, scope: FCM_SCOPE, aud: tokenUri, iat, exp: iat + 3600 })
  );
  let signature;
  try {
    const key = await crypto.subtle.importKey(
      "pkcs8",
      pemToPkcs8(sa.private_key),
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["sign"]
    );
    signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(header + "." + claims));
  } catch (_) {
    throw new HttpError(500, "server_misconfigured");
  }
  const assertion = header + "." + claims + "." + bytesToB64url(new Uint8Array(signature));
  const res = await fetch(tokenUri, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }).toString(),
  });
  if (!res.ok) throw new HttpError(502, "fcm_auth_failed");
  const data = await res.json().catch(() => null);
  if (!data || typeof data.access_token !== "string") throw new HttpError(502, "fcm_auth_failed");
  const ttl = typeof data.expires_in === "number" ? data.expires_in : 3600;
  fcmTokenCache = { token: data.access_token, expiresAt: nowMs + ttl * 1000, key: cacheKey };
  return data.access_token;
}

async function sendFcm(env, value) {
  if (!env.FCM_SERVICE_ACCOUNT_JSON) throw new HttpError(500, "server_misconfigured");
  const sa = parseServiceAccount(env.FCM_SERVICE_ACCOUNT_JSON);
  const accessToken = await getFcmAccessToken(env.FCM_SERVICE_ACCOUNT_JSON);
  const topic = env.FCM_TOPIC && /^[a-zA-Z0-9-_.~%]{1,900}$/.test(env.FCM_TOPIC) ? env.FCM_TOPIC : DEFAULT_TOPIC;
  const res = await fetch("https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(sa.project_id) + "/messages:send", {
    method: "POST",
    headers: { authorization: "Bearer " + accessToken, "content-type": "application/json; charset=UTF-8" },
    body: JSON.stringify(buildFcmMessage(topic, value)),
  });
  if (!res.ok) throw new HttpError(502, "fcm_failed");
  const data = await res.json().catch(() => ({}));
  return typeof data.name === "string" ? data.name : "";
}

/* ------------------------------------------------------------------ */
/* GitHub                                                              */
/* ------------------------------------------------------------------ */

function githubHeaders(env) {
  return {
    authorization: "Bearer " + env.GITHUB_TOKEN,
    accept: "application/vnd.github+json",
    "x-github-api-version": "2022-11-28",
    "user-agent": USER_AGENT,
  };
}

function validRepo(env) {
  if (!env.GITHUB_TOKEN || typeof env.GITHUB_REPO !== "string" || !/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(env.GITHUB_REPO)) {
    throw new HttpError(500, "server_misconfigured");
  }
  return env.GITHUB_REPO;
}

export function mapRelease(r) {
  return {
    id: r.id,
    tag: r.tag_name,
    name: r.name || r.tag_name || "",
    draft: !!r.draft,
    prerelease: !!r.prerelease,
    htmlUrl: r.html_url,
    publishedAt: r.published_at || null,
    assetCount: Array.isArray(r.assets) ? r.assets.length : 0,
  };
}

async function listReleases(env) {
  const repo = validRepo(env);
  const res = await fetch("https://api.github.com/repos/" + repo + "/releases?per_page=10", { headers: githubHeaders(env) });
  if (!res.ok) throw new HttpError(502, "github_failed");
  const data = await res.json().catch(() => null);
  if (!Array.isArray(data)) throw new HttpError(502, "github_failed");
  return data.slice(0, 10).map(mapRelease);
}

async function publishRelease(env, releaseId) {
  const repo = validRepo(env);
  const url = "https://api.github.com/repos/" + repo + "/releases/" + releaseId;
  const getRes = await fetch(url, { headers: githubHeaders(env) });
  if (getRes.status === 404) throw new HttpError(404, "release_not_found");
  if (!getRes.ok) throw new HttpError(502, "github_failed");
  const rel = await getRes.json().catch(() => null);
  if (!rel || typeof rel !== "object") throw new HttpError(502, "github_failed");
  if (!rel.draft) throw new HttpError(400, "already_published");
  if (rel.prerelease) throw new HttpError(400, "prerelease_not_allowed");
  const patch = await fetch(url, {
    method: "PATCH",
    headers: { ...githubHeaders(env), "content-type": "application/json" },
    body: JSON.stringify({ draft: false, make_latest: "true" }),
  });
  if (!patch.ok) throw new HttpError(502, "github_failed");
  const out = await patch.json().catch(() => ({}));
  return { tag: out.tag_name || rel.tag_name, htmlUrl: out.html_url || rel.html_url };
}

/* ------------------------------------------------------------------ */
/* Request handling                                                    */
/* ------------------------------------------------------------------ */

async function readJsonBody(request) {
  const declared = parseInt(request.headers.get("content-length") || "0", 10);
  if (declared > MAX_BODY_BYTES) throw new HttpError(413, "payload_too_large");
  const buf = await request.arrayBuffer();
  if (buf.byteLength > MAX_BODY_BYTES) throw new HttpError(413, "payload_too_large");
  if (buf.byteLength === 0) throw new HttpError(400, "invalid_body");
  try {
    return JSON.parse(new TextDecoder().decode(buf));
  } catch (_) {
    throw new HttpError(400, "invalid_json");
  }
}

const ROUTES = {
  "/health": "GET",
  "/push": "POST",
  "/releases": "GET",
  "/releases/publish": "POST",
};

export async function handleRequest(request, env) {
  const url = new URL(request.url);
  const path = url.pathname.length > 1 ? url.pathname.replace(/\/+$/, "") : url.pathname;

  if (request.method === "OPTIONS") return new Response(null, { status: 204 });

  const allowed = ROUTES[path];
  if (!allowed) return fail(404, "not_found");
  if (request.method !== allowed) return fail(405, "method_not_allowed");

  if (path === "/health") return json(200, { ok: true });

  // Size guard before any heavy work
  if (request.method === "POST") {
    const declared = parseInt(request.headers.get("content-length") || "0", 10);
    if (declared > MAX_BODY_BYTES) return fail(413, "payload_too_large");
  }

  const auth = request.headers.get("authorization") || "";
  const m = /^Bearer\s+(\S+)$/i.exec(auth);
  if (!m) return fail(401, "missing_token");
  await verifyFirebaseIdToken(m[1], env);

  if (path === "/releases") {
    return json(200, { ok: true, releases: await listReleases(env) });
  }

  const body = await readJsonBody(request);

  if (path === "/push") {
    const v = validatePushBody(body);
    if (!v.ok) return fail(400, v.error);
    const messageId = await sendFcm(env, v.value);
    return json(200, { ok: true, messageId });
  }

  // /releases/publish
  const id = body && typeof body === "object" ? body.releaseId : undefined;
  if (typeof id !== "number" || !Number.isSafeInteger(id) || id <= 0) return fail(400, "invalid_release_id");
  const out = await publishRelease(env, id);
  return json(200, { ok: true, tag: out.tag, htmlUrl: out.htmlUrl });
}

export default {
  async fetch(request, env) {
    try {
      return await handleRequest(request, env || {});
    } catch (err) {
      if (err instanceof HttpError) return fail(err.status, err.code);
      // Never log request headers/tokens; only a generic marker.
      console.error("admin-api: unexpected error");
      return fail(500, "internal_error");
    }
  },
};
