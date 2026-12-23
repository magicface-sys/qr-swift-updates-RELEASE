/**
 * QR Swift – AI Website Studio Cloudflare Worker
 *
 * Capabilities:
 * 1. Privacy-first, cookieless analytics ingestion (POST /ingest) & stats query (GET /stats?site=<slug>)
 *    backed by Cloudflare KV binding `ANALYTICS_KV` (zero raw IP storage, zero cookies, zero tracking pixels).
 * 2. Optional branded subdomain routing (<slug>.<BRANDED_ROOT_DOMAIN> -> https://<slug>.pages.dev)
 *    with strict slug sanitization, GET/HEAD-only enforcement, upstream error handling, and hardened HTTP headers.
 *
 * Abuse protection & security notes:
 * - Never stores raw client IPs; per-minute rate limiting keys on a daily-salted SHA-256 hash when invoked.
 * - Optional `STATS_API_KEY` env var enables Bearer token auth on GET /stats.
 * - KV get-modify-put counters are eventually consistent; for high-volume atomic counting, migrate to Durable Objects.
 *
 * Wrangler bindings (wrangler.toml):
 *   [[kv_namespaces]]
 *   binding = "ANALYTICS_KV"
 *   id = "<your-kv-namespace-id>"
 *
 *   [vars]
 *   ALLOWED_ORIGIN = "*"
 *   BRANDED_ROOT_DOMAIN = "" # optional e.g. sites.qrswift.app
 *   # STATS_API_KEY = "<secret>" # optional: set via `wrangler secret put STATS_API_KEY`
 */

const SLUG_REGEX = /^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$/;
const FORBIDDEN_KEYS = new Set(["__proto__", "constructor", "prototype"]);
const MAX_INGEST_BYTES = 4096;
const MAX_TOP_PAGES_STORED = 200;
const RATE_WINDOW_MS = 60_000;
const RATE_LIMIT_INGEST_PER_MIN = 60;
const RATE_LIMIT_STATS_PER_MIN = 120;
const SECURITY_HEADERS = {
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "strict-origin-when-cross-origin",
};

// Best-effort per-isolate rate limiter (zero persistent raw IP storage).
const rateBuckets = new Map();

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const corsHeaders = buildCorsHeaders(env?.ALLOWED_ORIGIN || "*");

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: { ...corsHeaders, ...SECURITY_HEADERS } });
    }

    // 1. Privacy-First Analytics Ingestion
    if (url.pathname === "/ingest") {
      if (request.method !== "POST") {
        return jsonResp({ ok: false, error: "Method Not Allowed" }, 405, {
          ...corsHeaders,
          Allow: "POST, OPTIONS",
        });
      }
      if (!(await allowRequest(request, env, "ingest", RATE_LIMIT_INGEST_PER_MIN))) {
        return jsonResp({ ok: false, error: "Too Many Requests" }, 429, {
          ...corsHeaders,
          "Retry-After": "60",
        });
      }
      return handleAnalyticsIngest(request, env, corsHeaders);
    }

    // 2. Analytics Stats Read (used by QR Swift Android Website Studio -> SEO & Stats tab)
    if (url.pathname === "/stats") {
      if (request.method !== "GET" && request.method !== "HEAD") {
        return jsonResp({ error: "Method Not Allowed" }, 405, {
          ...corsHeaders,
          Allow: "GET, HEAD, OPTIONS",
        });
      }
      if (!(await allowRequest(request, env, "stats", RATE_LIMIT_STATS_PER_MIN))) {
        return jsonResp({ error: "Too Many Requests" }, 429, {
          ...corsHeaders,
          "Retry-After": "60",
        });
      }
      if (env?.STATS_API_KEY && !(await isAuthorizedStatsRequest(request, String(env.STATS_API_KEY)))) {
        return jsonResp({ error: "Unauthorized" }, 401, corsHeaders);
      }
      const resp = await handleAnalyticsStats(url, env, corsHeaders);
      return request.method === "HEAD" ? new Response(null, { status: resp.status, headers: resp.headers }) : resp;
    }

    // 3. Optional Branded Subdomain Proxy (<slug>.sites.yourdomain.com -> <slug>.pages.dev)
    const rootDomain = String(env?.BRANDED_ROOT_DOMAIN || "").trim().toLowerCase();
    if (rootDomain && url.hostname.toLowerCase().endsWith("." + rootDomain)) {
      const slug = url.hostname.toLowerCase().slice(0, -(rootDomain.length + 1));
      if (!SLUG_REGEX.test(slug)) {
        return new Response("Invalid site subdomain.", { status: 400, headers: SECURITY_HEADERS });
      }
      if (request.method !== "GET" && request.method !== "HEAD") {
        return new Response("Method Not Allowed", {
          status: 405,
          headers: { ...SECURITY_HEADERS, Allow: "GET, HEAD" },
        });
      }
      const upstream = new URL(url.pathname + url.search, `https://${slug}.pages.dev`);
      if (upstream.hostname !== `${slug}.pages.dev` || upstream.protocol !== "https:") {
        return new Response("Bad Request", { status: 400, headers: SECURITY_HEADERS });
      }
      let resp;
      try {
        resp = await fetch(upstream.toString(), {
          method: request.method,
          redirect: "manual",
          headers: { "User-Agent": "QRSwift-EdgeRouter/1.0" },
        });
      } catch {
        return new Response("Upstream unavailable.", { status: 502, headers: SECURITY_HEADERS });
      }
      const headers = new Headers(resp.headers);
      headers.set("X-Content-Type-Options", "nosniff");
      headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
      headers.set("X-Frame-Options", "SAMEORIGIN");
      return new Response(request.method === "HEAD" ? null : resp.body, { status: resp.status, headers });
    }

    return jsonResp(
      {
        service: "QR Swift AI Website Studio Worker",
        endpoints: ["POST /ingest", "GET /stats?site=<slug>"],
      },
      200,
      corsHeaders
    );
  },
};

async function handleAnalyticsIngest(request, env, corsHeaders) {
  if (!env?.ANALYTICS_KV) {
    return jsonResp({ ok: false, error: "ANALYTICS_KV binding not configured" }, 503, corsHeaders);
  }

  const contentType = (request.headers.get("Content-Type") || "").toLowerCase();
  if (contentType && !contentType.includes("application/json")) {
    return jsonResp({ ok: false, error: "Content-Type must be application/json" }, 415, corsHeaders);
  }

  const contentLength = parseInt(request.headers.get("Content-Length") || "0", 10);
  if (Number.isFinite(contentLength) && contentLength > MAX_INGEST_BYTES) {
    return jsonResp({ ok: false, error: "Payload Too Large" }, 413, corsHeaders);
  }

  let rawText;
  try {
    rawText = await request.text();
  } catch {
    return jsonResp({ ok: false, error: "Unable to read request body" }, 400, corsHeaders);
  }
  if (rawText.length > MAX_INGEST_BYTES) {
    return jsonResp({ ok: false, error: "Payload Too Large" }, 413, corsHeaders);
  }

  let payload;
  try {
    payload = JSON.parse(rawText);
  } catch {
    return jsonResp({ ok: false, error: "Invalid JSON body" }, 400, corsHeaders);
  }
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
    return jsonResp({ ok: false, error: "Invalid JSON payload" }, 400, corsHeaders);
  }

  const slug = String(payload.site || "").toLowerCase().trim();
  if (!SLUG_REGEX.test(slug)) {
    return jsonResp({ ok: false, error: "Invalid site slug" }, 400, corsHeaders);
  }

  const path = sanitizePath(payload.path);
  const isQrVisit = Boolean(payload.isQrVisit) || String(payload.utmSource || "") === "qrswift_qr";
  const ua = request.headers.get("User-Agent") || "";
  const deviceType = /mobile|android|iphone/i.test(ua)
    ? "Mobile"
    : /ipad|tablet/i.test(ua)
      ? "Tablet"
      : "Desktop";

  const kvKey = `stats:${slug}`;
  let current;
  try {
    current = (await env.ANALYTICS_KV.get(kvKey, { type: "json" })) || {
      visitors: 0,
      pageViews: 0,
      qrVisits: 0,
      pages: {},
      devices: { Mobile: 0, Tablet: 0, Desktop: 0 },
    };
  } catch {
    return jsonResp({ ok: false, error: "Analytics store temporarily unavailable" }, 503, corsHeaders);
  }

  const pages = Object.create(null);
  for (const [k, v] of Object.entries(current.pages || {})) {
    if (!FORBIDDEN_KEYS.has(k) && typeof v === "number" && Number.isFinite(v)) {
      pages[k] = v;
    }
  }
  const devices = Object.assign(
    Object.create(null),
    { Mobile: 0, Tablet: 0, Desktop: 0 },
    current.devices && typeof current.devices === "object" ? current.devices : {}
  );

  current.pageViews = (Number(current.pageViews) || 0) + 1;
  current.visitors = (Number(current.visitors) || 0) + (payload.isNewSession ? 1 : 0);
  if (current.visitors === 0) current.visitors = 1;
  if (isQrVisit) current.qrVisits = (Number(current.qrVisits) || 0) + 1;
  if (Object.hasOwn(pages, path) || Object.keys(pages).length < MAX_TOP_PAGES_STORED) {
    pages[path] = (Object.hasOwn(pages, path) ? pages[path] : 0) + 1;
  }
  devices[deviceType] = (Object.hasOwn(devices, deviceType) ? Number(devices[deviceType]) || 0 : 0) + 1;
  current.pages = pages;
  current.devices = devices;

  try {
    await env.ANALYTICS_KV.put(kvKey, JSON.stringify(current));
  } catch {
    return jsonResp({ ok: false, error: "Failed to persist analytics event" }, 503, corsHeaders);
  }
  return jsonResp({ ok: true }, 200, corsHeaders);
}

async function handleAnalyticsStats(url, env, corsHeaders) {
  if (!env?.ANALYTICS_KV) {
    return jsonResp({ error: "ANALYTICS_KV binding not configured" }, 503, corsHeaders);
  }
  const slug = (url.searchParams.get("site") || "").toLowerCase().trim();
  if (!SLUG_REGEX.test(slug)) {
    return jsonResp({ error: "Invalid site slug" }, 400, corsHeaders);
  }

  let raw;
  try {
    raw = (await env.ANALYTICS_KV.get(`stats:${slug}`, { type: "json" })) || {
      visitors: 0,
      pageViews: 0,
      qrVisits: 0,
      pages: {},
      devices: {},
    };
  } catch {
    return jsonResp({ error: "Analytics store temporarily unavailable" }, 503, corsHeaders);
  }

  const topPages = Object.entries(raw.pages || {})
    .filter(([p]) => !FORBIDDEN_KEYS.has(p))
    .sort((a, b) => b[1] - a[1])
    .slice(0, 10)
    .map(([path, views]) => ({ path, views }));

  const devices = Object.entries(raw.devices || {})
    .filter(([t]) => !FORBIDDEN_KEYS.has(t))
    .map(([type, count]) => ({ type, count }));

  return jsonResp(
    {
      site: slug,
      visitors: Number(raw.visitors) || 0,
      pageViews: Number(raw.pageViews) || 0,
      qrVisits: Number(raw.qrVisits) || 0,
      topPages,
      devices,
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

function sanitizePath(raw) {
  const cleaned = String(raw || "/").replace(/[\u0000-\u001F\u007F]/g, "").trim().slice(0, 120);
  if (!cleaned || FORBIDDEN_KEYS.has(cleaned)) return "/";
  return cleaned.startsWith("/") ? cleaned : "/" + cleaned.replace(/^\/+/, "");
}

async function allowRequest(request, env, bucketName, maxPerMin) {
  const ip = request.headers.get("CF-Connecting-IP") || "local";
  const now = Date.now();
  const minuteSlot = Math.floor(now / RATE_WINDOW_MS);
  const keyMaterial = `${bucketName}:${minuteSlot}:${await sha256Short(ip)}`;

  const existing = rateBuckets.get(keyMaterial) || 0;
  if (existing >= maxPerMin) return false;
  rateBuckets.set(keyMaterial, existing + 1);

  if (rateBuckets.size > 1000) {
    for (const k of rateBuckets.keys()) {
      if (!k.includes(`:${minuteSlot}:`)) rateBuckets.delete(k);
    }
  }
  return true;
}

async function isAuthorizedStatsRequest(request, expectedKey) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) return false;
  const provided = authHeader.slice(7);
  if (provided.length !== expectedKey.length) return false;
  let diff = 0;
  for (let i = 0; i < expectedKey.length; i++) {
    diff |= provided.charCodeAt(i) ^ expectedKey.charCodeAt(i);
  }
  return diff === 0;
}

async function sha256Short(value) {
  const day = new Date().toISOString().slice(0, 10);
  const data = new TextEncoder().encode(`${day}:${value}`);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest).slice(0, 8))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function buildCorsHeaders(origin) {
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
  };
}

function jsonResp(body, status, extraHeaders) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...SECURITY_HEADERS, ...extraHeaders, "Content-Type": "application/json" },
  });
}
