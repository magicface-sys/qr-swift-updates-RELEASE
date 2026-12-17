/**
 * QR Swift – AI Website Studio Cloudflare Worker
 *
 * Capabilities:
 * 1. Privacy-first, cookieless analytics ingestion (POST /ingest) & stats query (GET /stats?site=<slug>)
 *    backed by Cloudflare KV binding `ANALYTICS_KV` (zero raw IP storage, zero cookies, zero tracking pixels).
 * 2. Optional branded subdomain routing (<slug>.<BRANDED_ROOT_DOMAIN> -> https://<slug>.pages.dev)
 *    with strict slug sanitization and hardened HTTP security headers.
 *
 * Wrangler bindings (wrangler.toml):
 *   [[kv_namespaces]]
 *   binding = "ANALYTICS_KV"
 *   id = "<your-kv-namespace-id>"
 *
 *   [vars]
 *   ALLOWED_ORIGIN = "*"
 *   BRANDED_ROOT_DOMAIN = "" # optional e.g. sites.qrswift.app
 */

const SLUG_REGEX = /^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$/;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const corsHeaders = buildCorsHeaders(env.ALLOWED_ORIGIN || "*");

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders });
    }

    // 1. Privacy-First Analytics Ingestion
    if (url.pathname === "/ingest" && request.method === "POST") {
      return handleAnalyticsIngest(request, env, corsHeaders);
    }

    // 2. Analytics Stats Read (used by QR Swift Android Website Studio -> SEO & Stats tab)
    if (url.pathname === "/stats" && request.method === "GET") {
      return handleAnalyticsStats(url, env, corsHeaders);
    }

    // 3. Optional Branded Subdomain Proxy (<slug>.sites.yourdomain.com -> <slug>.pages.dev)
    const rootDomain = (env.BRANDED_ROOT_DOMAIN || "").trim().toLowerCase();
    if (rootDomain && url.hostname.toLowerCase().endsWith("." + rootDomain)) {
      const slug = url.hostname.toLowerCase().slice(0, -(rootDomain.length + 1));
      if (!SLUG_REGEX.test(slug)) {
        return new Response("Invalid site subdomain.", { status: 400 });
      }
      const upstream = new URL(url.pathname + url.search, `https://${slug}.pages.dev`);
      const resp = await fetch(upstream.toString(), {
        method: request.method,
        headers: { "User-Agent": "QRSwift-EdgeRouter/1.0" },
      });
      const headers = new Headers(resp.headers);
      headers.set("X-Content-Type-Options", "nosniff");
      headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
      headers.set("X-Frame-Options", "SAMEORIGIN");
      return new Response(resp.body, { status: resp.status, headers });
    }

    return new Response(
      JSON.stringify({
        service: "QR Swift AI Website Studio Worker",
        endpoints: ["POST /ingest", "GET /stats?site=<slug>"],
      }),
      {
        status: 200,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      }
    );
  },
};

async function handleAnalyticsIngest(request, env, corsHeaders) {
  if (!env.ANALYTICS_KV) {
    return jsonResp({ ok: false, error: "ANALYTICS_KV binding not configured" }, 503, corsHeaders);
  }
  let payload;
  try {
    payload = await request.json();
  } catch {
    return jsonResp({ ok: false, error: "Invalid JSON body" }, 400, corsHeaders);
  }

  const slug = String(payload.site || "").toLowerCase().trim();
  if (!SLUG_REGEX.test(slug)) {
    return jsonResp({ ok: false, error: "Invalid site slug" }, 400, corsHeaders);
  }

  const path = String(payload.path || "/").slice(0, 120);
  const isQrVisit = Boolean(payload.isQrVisit) || String(payload.utmSource || "") === "qrswift_qr";
  const ua = request.headers.get("User-Agent") || "";
  const deviceType = /mobile|android|iphone/i.test(ua)
    ? "Mobile"
    : /ipad|tablet/i.test(ua)
      ? "Tablet"
      : "Desktop";

  const kvKey = `stats:${slug}`;
  const current = (await env.ANALYTICS_KV.get(kvKey, { type: "json" })) || {
    visitors: 0,
    pageViews: 0,
    qrVisits: 0,
    pages: {},
    devices: { Mobile: 0, Tablet: 0, Desktop: 0 },
  };

  current.pageViews = (current.pageViews || 0) + 1;
  current.visitors = (current.visitors || 0) + (payload.isNewSession ? 1 : 0);
  if (current.visitors === 0) current.visitors = 1;
  if (isQrVisit) current.qrVisits = (current.qrVisits || 0) + 1;
  current.pages[path] = (current.pages[path] || 0) + 1;
  current.devices[deviceType] = (current.devices[deviceType] || 0) + 1;

  await env.ANALYTICS_KV.put(kvKey, JSON.stringify(current));
  return jsonResp({ ok: true }, 200, corsHeaders);
}

async function handleAnalyticsStats(url, env, corsHeaders) {
  if (!env.ANALYTICS_KV) {
    return jsonResp({ error: "ANALYTICS_KV binding not configured" }, 503, corsHeaders);
  }
  const slug = (url.searchParams.get("site") || "").toLowerCase().trim();
  if (!SLUG_REGEX.test(slug)) {
    return jsonResp({ error: "Invalid site slug" }, 400, corsHeaders);
  }

  const raw = (await env.ANALYTICS_KV.get(`stats:${slug}`, { type: "json" })) || {
    visitors: 0,
    pageViews: 0,
    qrVisits: 0,
    pages: {},
    devices: {},
  };

  const topPages = Object.entries(raw.pages || {})
    .sort((a, b) => b[1] - a[1])
    .slice(0, 10)
    .map(([path, views]) => ({ path, views }));

  const devices = Object.entries(raw.devices || {}).map(([type, count]) => ({ type, count }));

  return jsonResp(
    {
      site: slug,
      visitors: raw.visitors || 0,
      pageViews: raw.pageViews || 0,
      qrVisits: raw.qrVisits || 0,
      topPages,
      devices,
    },
    200,
    corsHeaders
  );
}

function buildCorsHeaders(origin) {
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
  };
}

function jsonResp(body, status, extraHeaders) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...extraHeaders, "Content-Type": "application/json" },
  });
}
