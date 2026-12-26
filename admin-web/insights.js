// Pure helpers for the admin dashboard: no DOM, no Firebase. Tested with `node --test`.

export const DAY_MS = 86_400_000;

/** Counts items by a key function and returns [{key, count}] sorted by count (then key). */
export function countBy(items, keyFn, limit = 10) {
  const m = new Map();
  for (const it of items) {
    const k = keyFn(it);
    if (k === undefined || k === null || k === "") continue;
    m.set(k, (m.get(k) || 0) + 1);
  }
  return [...m.entries()]
    .map(([key, count]) => ({ key, count }))
    .sort((a, b) => b.count - a.count || String(a.key).localeCompare(String(b.key)))
    .slice(0, limit);
}

/** yyyy-mm-dd in UTC, so the same event lands on the same day for every admin. */
export function dayKey(ms) {
  return new Date(ms).toISOString().slice(0, 10);
}

/**
 * profiles: [{uid, appVersion, deviceModel, lastSeenMs, firstSeenMs}]
 * events:   [{uid, type, mode, outcome, source, tsMs}]
 */
export function summarize(profiles, events, nowMs, days = 14) {
  const lookups = events.filter((e) => e.type === "lookup" || e.type === "photo_scan" || e.type === "share_in");
  const perDayMap = new Map();
  for (let i = days - 1; i >= 0; i--) perDayMap.set(dayKey(nowMs - i * DAY_MS), 0);
  for (const e of lookups) {
    const k = dayKey(e.tsMs);
    if (perDayMap.has(k)) perDayMap.set(k, perDayMap.get(k) + 1);
  }
  const answered = lookups.filter((e) => e.outcome);
  const notFound = answered.filter((e) => e.outcome === "not_found" || e.outcome === "unavailable").length;
  const errors = events.filter((e) => e.type === "error").length;
  const active = (windowMs) => profiles.filter((p) => nowMs - p.lastSeenMs <= windowMs).length;
  const photoLookups = lookups.filter((e) => e.source === "photo").length;
  return {
    totalUsers: profiles.length,
    active24h: active(DAY_MS),
    active7d: active(7 * DAY_MS),
    newUsers7d: profiles.filter((p) => nowMs - p.firstSeenMs <= 7 * DAY_MS).length,
    totalEvents: events.length,
    totalLookups: lookups.length,
    photoShare: lookups.length ? photoLookups / lookups.length : 0,
    notFoundRate: answered.length ? notFound / answered.length : 0,
    errorRate: events.length ? errors / events.length : 0,
    perDay: [...perDayMap.entries()].map(([day, count]) => ({ day, count })),
    byType: countBy(events, (e) => e.type),
    byMode: countBy(lookups, (e) => e.mode),
    byOutcome: countBy(answered, (e) => e.outcome),
    bySource: countBy(lookups, (e) => e.source),
    versions: countBy(profiles, (p) => p.appVersion),
    devices: countBy(profiles, (p) => p.deviceModel),
  };
}

/** Case-insensitive filter. Any field left empty is ignored. */
export function filterEvents(events, profilesByUid, { uid = "", type = "", text = "" } = {}) {
  const t = text.trim().toLowerCase();
  return events.filter((e) => {
    if (uid && e.uid !== uid) return false;
    if (type && e.type !== type) return false;
    if (!t) return true;
    const p = profilesByUid.get(e.uid);
    const hay = [e.type, e.mode, e.outcome, e.source, e.appVersion, p?.email, p?.displayName, p?.deviceName]
      .filter(Boolean).join(" ").toLowerCase();
    return hay.includes(t);
  });
}

export function filterProfiles(profiles, text) {
  const t = text.trim().toLowerCase();
  if (!t) return profiles;
  return profiles.filter((p) =>
    [p.email, p.displayName, p.deviceName, p.deviceModel, p.appVersion].filter(Boolean).join(" ").toLowerCase().includes(t));
}

/** Groups pending submissions so the same suggestion from many users is reviewed once. */
export function groupSubmissions(subs) {
  const groups = new Map();
  for (const s of subs) {
    const key = `${s.queryKey}|${s.itemKind}|${s.itemKey}`;
    let g = groups.get(key);
    if (!g) {
      g = { key, queryKey: s.queryKey, itemKey: s.itemKey, itemKind: s.itemKind, itemName: s.itemName,
        packSize: s.packSize || "", brand: s.brand || "", ean: s.ean || "", users: new Set(), ids: [] };
      groups.set(key, g);
    }
    g.users.add(s.uid);
    g.ids.push(s.id);
  }
  return [...groups.values()]
    .map((g) => ({ ...g, count: g.ids.length, userCount: g.users.size }))
    .sort((a, b) => b.userCount - a.userCount || b.count - a.count || a.queryKey.localeCompare(b.queryKey));
}

/** Stable Firestore document id for an approved link (letters and digits only). */
export async function mappingDocId(queryKey, itemKind, itemKey, subtle = globalThis.crypto?.subtle) {
  const data = new TextEncoder().encode(`${queryKey}|${itemKind}|${itemKey}`);
  const digest = await subtle.digest("SHA-256", data);
  return "m" + [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 40);
}

export function formatPercent(x) {
  return `${(x * 100).toFixed(1)}%`;
}

/** Quotes a CSV cell and defuses spreadsheet formulas ("=", "+", "-", "@"). */
export function csvCell(value) {
  let s = value === undefined || value === null ? "" : String(value);
  if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
  return `"${s.replace(/"/g, '""')}"`;
}

export function toCsv(rows, columns) {
  const head = columns.map((c) => csvCell(c.label)).join(",");
  const body = rows.map((r) => columns.map((c) => csvCell(c.get(r))).join(","));
  return [head, ...body].join("\n");
}

const PLATFORM_LABELS = { FLIPKART: "Flipkart", BIGBASKET: "BigBasket", ZEPTO: "Zepto", BLINKIT: "Blinkit", OTHER: "Other" };

/**
 * Platform choices from opted-in users: counts per platform, and the company names typed under "Other"
 * (grouped ignoring case and extra spaces, so "acme foods" and "Acme  Foods" are one company).
 */
export function summarizePlatforms(reports) {
  const byPlatform = countBy(reports, (r) => PLATFORM_LABELS[r.platform] || "Unknown", 10);
  const companies = new Map();
  for (const r of reports) {
    if (r.platform !== "OTHER" || !r.company) continue;
    const name = String(r.company).trim().replace(/\s+/g, " ");
    const k = name.toLowerCase();
    const g = companies.get(k) || { name, count: 0, users: new Set() };
    g.count += 1;
    g.users.add(r.uid);
    companies.set(k, g);
  }
  const otherCompanies = [...companies.values()]
    .map((g) => ({ name: g.name, count: g.count, userCount: g.users.size }))
    .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name));
  return { total: reports.length, byPlatform, otherCompanies };
}

export const platformLabel = (p) => PLATFORM_LABELS[p] || "Unknown";
