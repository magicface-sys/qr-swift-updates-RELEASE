import { test } from "node:test";
import assert from "node:assert/strict";
import { webcrypto } from "node:crypto";
import { summarizePlatforms, summarize, countBy, filterEvents, filterProfiles, groupSubmissions, mappingDocId, csvCell, toCsv, dayKey, DAY_MS }
  from "./insights.js";

const NOW = Date.UTC(2026, 11, 24, 12, 0, 0);
const profiles = [
  { uid: "a", email: "asha@example.com", displayName: "Asha", deviceName: "Asha's phone", deviceModel: "Google Pixel 8", appVersion: "2.7.0", lastSeenMs: NOW - 1000, firstSeenMs: NOW - 2 * DAY_MS },
  { uid: "b", email: "ravi@example.com", displayName: "Ravi", deviceName: "Ravi", deviceModel: "Samsung S23", appVersion: "2.6.0", lastSeenMs: NOW - 3 * DAY_MS, firstSeenMs: NOW - 30 * DAY_MS },
  { uid: "c", email: "old@example.com", displayName: "Old", deviceName: "Old", deviceModel: "Samsung S23", appVersion: "2.6.0", lastSeenMs: NOW - 20 * DAY_MS, firstSeenMs: NOW - 40 * DAY_MS },
];
const ev = (uid, type, extra = {}) => ({ uid, type, mode: "FMCG", outcome: "found", source: "text", tsMs: NOW - 1000, ...extra });
const events = [
  ev("a", "lookup"), ev("a", "photo_scan", { source: "photo", outcome: "not_found" }), ev("b", "lookup", { outcome: "candidates" }),
  ev("b", "error", { outcome: "error" }), ev("a", "app_open", { mode: "", outcome: "", source: "" }),
  ev("a", "lookup", { tsMs: NOW - 3 * DAY_MS }),
];

test("summary counts users, activity, rates and breakdowns", () => {
  const s = summarize(profiles, events, NOW);
  assert.equal(s.totalUsers, 3);
  assert.equal(s.active24h, 1);
  assert.equal(s.active7d, 2);
  assert.equal(s.newUsers7d, 1);
  assert.equal(s.totalLookups, 4);
  assert.equal(s.photoShare, 0.25);
  assert.equal(s.notFoundRate, 0.25);
  assert.equal(s.errorRate, 1 / 6);
  assert.equal(s.perDay.length, 14);
  assert.equal(s.perDay.at(-1).day, dayKey(NOW));
  assert.equal(s.perDay.at(-1).count, 3);
  assert.equal(s.perDay.find((d) => d.day === dayKey(NOW - 3 * DAY_MS)).count, 1);
  assert.deepEqual(s.devices[0], { key: "Samsung S23", count: 2 });
  assert.deepEqual(s.versions.map((v) => v.key), ["2.6.0", "2.7.0"]);
});

test("summary of nothing is all zeros, never NaN", () => {
  const s = summarize([], [], NOW);
  assert.equal(s.notFoundRate, 0);
  assert.equal(s.errorRate, 0);
  assert.equal(s.photoShare, 0);
  assert.equal(s.perDay.every((d) => d.count === 0), true);
});

test("countBy skips empty keys and limits", () => {
  assert.deepEqual(countBy([{ k: "x" }, { k: "" }, { k: "x" }, { k: "y" }], (i) => i.k, 1), [{ key: "x", count: 2 }]);
});

test("event and profile filters", () => {
  const by = new Map(profiles.map((p) => [p.uid, p]));
  assert.equal(filterEvents(events, by, { uid: "b" }).length, 2);
  assert.equal(filterEvents(events, by, { type: "error" }).length, 1);
  assert.equal(filterEvents(events, by, { text: "PIXEL" }).length, 0); // model is not in the log haystack, device name is
  assert.equal(filterEvents(events, by, { text: "asha's" }).length, 4);
  assert.equal(filterProfiles(profiles, "samsung").length, 2);
  assert.equal(filterProfiles(profiles, "").length, 3);
});

test("the same suggestion from several users is reviewed once", () => {
  const g = groupSubmissions([
    { id: "1", uid: "a", queryKey: "beetroot 300", itemKind: "SKU", itemKey: "10000047", itemName: "fresho! Beetroot 300 g" },
    { id: "2", uid: "b", queryKey: "beetroot 300", itemKind: "SKU", itemKey: "10000047", itemName: "fresho! Beetroot 300 g" },
    { id: "3", uid: "b", queryKey: "beetroot 300", itemKind: "SKU", itemKey: "10000047", itemName: "fresho! Beetroot 300 g" },
    { id: "4", uid: "a", queryKey: "ginger", itemKind: "SKU", itemKey: "10000117", itemName: "fresho! Ginger 100 g" },
  ]);
  assert.equal(g.length, 2);
  assert.equal(g[0].userCount, 2);
  assert.equal(g[0].count, 3);
  assert.deepEqual(g[0].ids, ["1", "2", "3"]);
});

test("mapping document ids are stable and Firestore safe", async () => {
  const a = await mappingDocId("beetroot 300", "SKU", "10000047", webcrypto.subtle);
  const b = await mappingDocId("beetroot 300", "SKU", "10000047", webcrypto.subtle);
  const c = await mappingDocId("beetroot 300", "EAN", "10000047", webcrypto.subtle);
  assert.equal(a, b);
  assert.notEqual(a, c);
  assert.match(a, /^m[0-9a-f]{40}$/);
});

test("CSV export quotes cells and defuses formulas", () => {
  assert.equal(csvCell('He said "hi"'), '"He said ""hi"""');
  assert.equal(csvCell("=HYPERLINK(\"x\")"), '"\'=HYPERLINK(""x"")"');
  assert.equal(csvCell("+91"), `"'+91"`);
  assert.equal(csvCell(null), '""');
  assert.equal(toCsv([{ n: "a,b" }], [{ label: "Name", get: (r) => r.n }]), '"Name"\n"a,b"');
});

test("platform summary counts platforms and groups Other companies ignoring case and spaces", () => {
  const r = (uid, platform, company) => ({ uid, platform, company });
  const s = summarizePlatforms([
    r("a", "ZEPTO"), r("b", "ZEPTO"), r("a", "BLINKIT"),
    r("a", "OTHER", "Acme Foods"), r("b", "OTHER", "acme   foods"), r("c", "OTHER", "Zed Corp"), r("c", "OTHER"),
  ]);
  assert.equal(s.total, 7);
  assert.deepEqual(s.byPlatform.slice(0, 2), [{ key: "Other", count: 4 }, { key: "Zepto", count: 2 }]);
  assert.equal(s.otherCompanies.length, 2);
  assert.deepEqual(s.otherCompanies[0], { name: "Acme Foods", count: 2, userCount: 2 });
});
