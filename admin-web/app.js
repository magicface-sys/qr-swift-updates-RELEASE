import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithPopup, signOut, onAuthStateChanged }
  from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import { getFirestore, collection, doc, getDoc, getDocs, query, orderBy, limit, where, writeBatch, serverTimestamp }
  from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { firebaseConfig, databaseId } from "./config.js";
import { summarize, filterEvents, filterProfiles, groupSubmissions, mappingDocId, formatPercent, toCsv }
  from "./insights.js";

const $ = (id) => document.getElementById(id);
const state = { user: null, profiles: [], events: [], submissions: [], approved: [], platforms: [], logUid: "" };
const EVENT_LIMIT = 2000;
const PROFILE_LIMIT = 1000;

/** Builds DOM nodes with textContent only, so nothing a user typed can ever run as HTML. */
function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (k === "class") node.className = v;
    else if (k.startsWith("on")) node.addEventListener(k.slice(2), v);
    else if (v !== false && v !== undefined && v !== null) node.setAttribute(k, v);
  }
  for (const c of children.flat()) node.append(c instanceof Node ? c : document.createTextNode(String(c ?? "")));
  return node;
}

const setStatus = (msg) => { $("status").textContent = msg || ""; };
const fmtTime = (ms) => (ms ? new Date(ms).toLocaleString() : "");
const ms = (ts) => (ts && typeof ts.toMillis === "function" ? ts.toMillis() : 0);

if (firebaseConfig.apiKey === "REPLACE_ME" || firebaseConfig.appId === "REPLACE_ME") {
  $("gate-msg").textContent = "Setup needed: open config.js and paste your Firebase web apiKey and appId (see docs/ADMIN_SETUP.md, section F).";
  $("signin").hidden = true;
  throw new Error("config.js is not filled in");
}

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app, databaseId);

$("signin").addEventListener("click", async () => {
  try { await signInWithPopup(auth, new GoogleAuthProvider()); }
  catch (e) { $("gate-msg").textContent = `Sign-in failed: ${e.code || e.message}`; }
});
$("signout").addEventListener("click", () => signOut(auth));
$("refresh").addEventListener("click", () => loadAll());
$("tabs").addEventListener("click", (e) => {
  const tab = e.target?.dataset?.tab;
  if (tab) showTab(tab);
});

onAuthStateChanged(auth, async (user) => {
  state.user = null;
  $("app").hidden = true; $("gate").hidden = false; $("signout").hidden = !user;
  $("whoami").textContent = user ? user.email || "" : "";
  if (!user) return;
  try {
    const snap = await getDoc(doc(db, "admins", user.uid));
    if (!snap.exists() || !user.emailVerified) throw new Error("not-admin");
  } catch {
    $("gate-msg").textContent = "This Google account is not an admin. Ask the owner to add admins/<your uid> (see ADMIN_SETUP.md).";
    return;
  }
  state.user = user;
  $("gate").hidden = true; $("app").hidden = false;
  await loadAll();
});

function showTab(name) {
  for (const b of document.querySelectorAll("#tabs button[data-tab]")) b.classList.toggle("active", b.dataset.tab === name);
  for (const s of ["overview", "users", "logs", "learning", "platforms"]) $(`tab-${s}`).hidden = s !== name;
}

async function loadAll() {
  setStatus("Loading...");
  try {
    const [p, e, s, a, pl] = await Promise.all([
      getDocs(query(collection(db, "insightProfiles"), orderBy("lastSeen", "desc"), limit(PROFILE_LIMIT))),
      getDocs(query(collection(db, "insightEvents"), orderBy("ts", "desc"), limit(EVENT_LIMIT))),
      getDocs(query(collection(db, "mappingSubmissions"), where("status", "==", "pending"), limit(500))),
      getDocs(query(collection(db, "approvedMappings"), orderBy("approvedAt", "desc"), limit(300))),
      getDocs(query(collection(db, "platformReports"), orderBy("updatedAt", "desc"), limit(2000))),
    ]);
    state.platforms = pl.docs.map((d) => {
      const x = d.data();
      return { id: d.id, uid: x.uid, itemKey: x.itemKey || "", itemName: x.itemName || "", platform: x.platform || "",
        company: x.company || "", updatedMs: ms(x.updatedAt) };
    });
    state.profiles = p.docs.map((d) => {
      const x = d.data();
      return { uid: d.id, email: x.email || "", displayName: x.displayName || "", deviceName: x.deviceName || "",
        deviceModel: x.deviceModel || "", osVersion: x.osVersion || "", appVersion: x.appVersion || "",
        lastSeenMs: ms(x.lastSeen), firstSeenMs: ms(x.firstSeen) };
    });
    state.events = e.docs.map((d) => {
      const x = d.data();
      return { id: d.id, uid: x.uid, type: x.type, mode: x.mode || "", outcome: x.outcome || "", source: x.source || "",
        appVersion: x.appVersion || "", tsMs: ms(x.ts) };
    });
    state.submissions = s.docs.map((d) => ({ id: d.id, ...d.data() }));
    state.approved = a.docs.map((d) => ({ id: d.id, ...d.data(), approvedMs: ms(d.data().approvedAt) }));
    const cut = state.events.length >= EVENT_LIMIT ? ` (newest ${EVENT_LIMIT} log lines only)` : "";
    setStatus(`Updated ${new Date().toLocaleTimeString()}${cut}`);
    renderAll();
  } catch (err) {
    setStatus(`Could not load data: ${err.code || err.message}`);
  }
}

function renderAll() { renderOverview(); renderUsers(); renderLogs(); renderLearning(); renderPlatforms(); }

// ---------- Overview ----------
function barList(title, rows) {
  const max = Math.max(1, ...rows.map((r) => r.count));
  return el("div", { class: "panel" }, el("h3", {}, title),
    rows.length === 0 ? el("div", { class: "muted" }, "No data yet") :
      rows.map((r) => el("div", { class: "bar" },
        el("div", { class: "lab", title: String(r.key) }, r.key),
        el("div", { class: "fill", style: `width:${Math.round((r.count / max) * 100)}%` }),
        el("div", { class: "val" }, r.count))));
}

function renderOverview() {
  const s = summarize(state.profiles, state.events, Date.now());
  const card = (n, l) => el("div", { class: "card" }, el("div", { class: "n" }, n), el("div", { class: "l" }, l));
  const days = s.perDay.map((d) => ({ key: d.day.slice(5), count: d.count }));
  $("tab-overview").replaceChildren(
    el("div", { class: "cards" },
      card(s.totalUsers, "Users who opted in"), card(s.active24h, "Active in 24 hours"), card(s.active7d, "Active in 7 days"),
      card(s.newUsers7d, "New in 7 days"), card(s.totalLookups, "Lookups (loaded logs)"),
      card(formatPercent(s.photoShare), "Lookups from photos"), card(formatPercent(s.notFoundRate), "Not found / offline"),
      card(formatPercent(s.errorRate), "Error log lines"), card(state.submissions.length, "Suggestions to review")),
    barList("Lookups per day (last 14 days)", days),
    el("div", { class: "grid2" },
      barList("By detector", s.byMode), barList("Outcome", s.byOutcome), barList("Input", s.bySource),
      barList("Event types", s.byType), barList("App versions", s.versions), barList("Device models", s.devices)));
}

// ---------- Users ----------
function renderUsers() {
  const box = $("tab-users");
  const input = el("input", { type: "search", placeholder: "Search name, e-mail, device...", "aria-label": "Search users" });
  const holder = el("div");
  const draw = () => {
    const rows = filterProfiles(state.profiles, input.value);
    holder.replaceChildren(el("table", {},
      el("thead", {}, el("tr", {}, ["Name", "E-mail", "Device name", "Model", "Android", "App", "First seen", "Last seen", "Logs"]
        .map((h) => el("th", {}, h)))),
      el("tbody", {}, rows.map((p) => {
        const count = state.events.filter((e) => e.uid === p.uid).length;
        return el("tr", { class: "click", onclick: () => { state.logUid = p.uid; renderLogs(); showTab("logs"); } },
          el("td", {}, p.displayName), el("td", {}, p.email), el("td", {}, p.deviceName), el("td", {}, p.deviceModel),
          el("td", {}, p.osVersion), el("td", {}, p.appVersion), el("td", {}, fmtTime(p.firstSeenMs)),
          el("td", {}, fmtTime(p.lastSeenMs)), el("td", {}, count));
      }))));
  };
  input.addEventListener("input", draw);
  const exportBtn = el("button", { class: "secondary", onclick: () => download("users.csv", toCsv(
    filterProfiles(state.profiles, input.value), [
      { label: "Name", get: (r) => r.displayName }, { label: "Email", get: (r) => r.email },
      { label: "Device name", get: (r) => r.deviceName }, { label: "Model", get: (r) => r.deviceModel },
      { label: "Android", get: (r) => r.osVersion }, { label: "App", get: (r) => r.appVersion },
      { label: "First seen", get: (r) => fmtTime(r.firstSeenMs) }, { label: "Last seen", get: (r) => fmtTime(r.lastSeenMs) },
    ])) }, "Export CSV");
  box.replaceChildren(el("div", { class: "toolbar" }, input, exportBtn,
    el("span", { class: "muted" }, `${state.profiles.length} users. Only people who switched sharing on appear here.`)), holder);
  draw();
}

// ---------- Logs ----------
function renderLogs() {
  const box = $("tab-logs");
  const byUid = new Map(state.profiles.map((p) => [p.uid, p]));
  const types = [...new Set(state.events.map((e) => e.type))].sort();
  const typeSel = el("select", { "aria-label": "Event type" }, el("option", { value: "" }, "All types"),
    types.map((t) => el("option", { value: t }, t)));
  const text = el("input", { type: "search", placeholder: "Filter text...", "aria-label": "Filter logs" });
  const userLabel = el("span", { class: "muted" });
  const clearUser = el("button", { class: "secondary", onclick: () => { state.logUid = ""; draw(); } }, "All users");
  const holder = el("div");
  const draw = () => {
    const rows = filterEvents(state.events, byUid, { uid: state.logUid, type: typeSel.value, text: text.value });
    const who = state.logUid ? byUid.get(state.logUid) : null;
    userLabel.textContent = who ? `User: ${who.displayName || who.email}` : "All users";
    clearUser.hidden = !state.logUid;
    holder.replaceChildren(el("table", {},
      el("thead", {}, el("tr", {}, ["Time", "User", "Device", "Type", "Detector", "Outcome", "Input", "App"].map((h) => el("th", {}, h)))),
      el("tbody", {}, rows.slice(0, 500).map((e) => {
        const p = byUid.get(e.uid);
        const bad = e.outcome === "error" || e.type === "error";
        return el("tr", {}, el("td", {}, fmtTime(e.tsMs)), el("td", {}, p ? (p.displayName || p.email) : e.uid),
          el("td", {}, p?.deviceName || ""), el("td", {}, e.type), el("td", {}, e.mode),
          el("td", {}, e.outcome ? el("span", { class: `tag ${bad ? "bad" : e.outcome === "found" ? "good" : ""}` }, e.outcome) : ""),
          el("td", {}, e.source), el("td", {}, e.appVersion));
      }))),
      rows.length > 500 ? el("p", { class: "muted" }, `Showing the newest 500 of ${rows.length}. Use filters or export.`) : "");
  };
  typeSel.addEventListener("change", draw);
  text.addEventListener("input", draw);
  const exportBtn = el("button", { class: "secondary", onclick: () => download("logs.csv", toCsv(
    filterEvents(state.events, byUid, { uid: state.logUid, type: typeSel.value, text: text.value }), [
      { label: "Time", get: (r) => fmtTime(r.tsMs) }, { label: "User", get: (r) => byUid.get(r.uid)?.email || r.uid },
      { label: "Type", get: (r) => r.type }, { label: "Detector", get: (r) => r.mode },
      { label: "Outcome", get: (r) => r.outcome }, { label: "Input", get: (r) => r.source }, { label: "App", get: (r) => r.appVersion },
    ])) }, "Export CSV");
  box.replaceChildren(el("div", { class: "toolbar" }, typeSel, text, userLabel, clearUser, exportBtn),
    el("p", { class: "muted" }, "Logs contain only what kind of action happened. They never contain search text, photos or barcodes."), holder);
  draw();
}

// ---------- Learning queue ----------
async function audit(batch, action, summary) {
  batch.set(doc(collection(db, "adminAudit")), { action, summary: summary.slice(0, 240), uid: state.user.uid, createdAt: serverTimestamp() });
}

async function approveGroup(g) {
  const id = await mappingDocId(g.queryKey, g.itemKind, g.itemKey);
  const batch = writeBatch(db);
  batch.set(doc(db, "approvedMappings", id), {
    queryKey: g.queryKey, itemKey: g.itemKey, itemKind: g.itemKind, itemName: g.itemName,
    packSize: g.packSize, brand: g.brand, ean: g.ean, approvedAt: serverTimestamp(), approvedBy: state.user.uid,
  });
  // Firestore batches hold 500 writes; one group never has more than a few hundred suggestions.
  for (const sid of g.ids.slice(0, 450)) batch.update(doc(db, "mappingSubmissions", sid), { status: "approved" });
  await audit(batch, "approve_mapping", `Approved "${g.queryKey}" -> ${g.itemKind} ${g.itemKey}`);
  await batch.commit();
}

async function rejectGroup(g) {
  const batch = writeBatch(db);
  for (const sid of g.ids.slice(0, 450)) batch.update(doc(db, "mappingSubmissions", sid), { status: "rejected" });
  await audit(batch, "reject_mapping", `Rejected "${g.queryKey}" -> ${g.itemKind} ${g.itemKey}`);
  await batch.commit();
}

async function revoke(m) {
  const batch = writeBatch(db);
  batch.delete(doc(db, "approvedMappings", m.id));
  await audit(batch, "revoke_mapping", `Revoked "${m.queryKey}" -> ${m.itemKind} ${m.itemKey}`);
  await batch.commit();
}

async function act(fn, arg, confirmText) {
  if (confirmText && !confirm(confirmText)) return;
  setStatus("Saving...");
  try { await fn(arg); await loadAll(); }
  catch (e) { setStatus(`Failed: ${e.code || e.message}`); }
}

function renderLearning() {
  const groups = groupSubmissions(state.submissions);
  const pending = el("div", { class: "panel" }, el("h3", {}, `Waiting for review (${groups.length})`),
    groups.length === 0 ? el("div", { class: "muted" }, "Nothing waiting.") :
      el("table", {}, el("thead", {}, el("tr", {}, ["Text people used", "Chosen item", "Pack", "Users", "", ""].map((h) => el("th", {}, h)))),
        el("tbody", {}, groups.map((g) => el("tr", {},
          el("td", {}, g.queryKey), el("td", {}, `${g.itemKind} ${g.itemKey} - ${g.itemName}`), el("td", {}, g.packSize),
          el("td", {}, `${g.userCount} (${g.count})`),
          el("td", {}, el("button", { onclick: () => act(approveGroup, g) }, "Approve")),
          el("td", {}, el("button", { class: "secondary", onclick: () => act(rejectGroup, g) }, "Reject")))))));
  const live = el("div", { class: "panel" }, el("h3", {}, `Approved and live (${state.approved.length})`),
    el("p", { class: "muted" }, "Phones download these. Revoking stops new downloads; phones that already have a link keep it."),
    state.approved.length === 0 ? el("div", { class: "muted" }, "None yet.") :
      el("table", {}, el("thead", {}, el("tr", {}, ["Text", "Item", "Approved", ""].map((h) => el("th", {}, h)))),
        el("tbody", {}, state.approved.map((m) => el("tr", {},
          el("td", {}, m.queryKey), el("td", {}, `${m.itemKind} ${m.itemKey} - ${m.itemName}`), el("td", {}, fmtTime(m.approvedMs)),
          el("td", {}, el("button", { class: "danger", onclick: () => act(revoke, m, `Revoke "${m.queryKey}"?`) }, "Revoke")))))));
  $("tab-learning").replaceChildren(
    el("p", { class: "muted" }, "Review what opted-in users confirmed. Check the item really matches the text before approving."),
    pending, live);
}

function renderPlatforms() {
  const sum = summarizePlatforms(state.platforms);
  const byUid = new Map(state.profiles.map((p) => [p.uid, p]));
  const rows = state.platforms;
  const exportBtn = el("button", { class: "secondary", onclick: () => download("platforms.csv", toCsv(rows, [
    { label: "Item", get: (r) => r.itemKey }, { label: "Name", get: (r) => r.itemName },
    { label: "Platform", get: (r) => platformLabel(r.platform) }, { label: "Company", get: (r) => r.company },
    { label: "User", get: (r) => byUid.get(r.uid)?.email || r.uid }, { label: "Updated", get: (r) => fmtTime(r.updatedMs) },
  ])) }, "Export CSV");
  const bars = barList(`Platforms (${sum.total} choices)`, sum.byPlatform);
  const companies = el("div", { class: "panel" }, el("h3", {}, `"Other" companies typed by users (${sum.otherCompanies.length})`),
    sum.otherCompanies.length === 0 ? el("div", { class: "muted" }, "None yet.") :
      el("table", {}, el("thead", {}, el("tr", {}, ["Company", "Choices", "Users"].map((h) => el("th", {}, h)))),
        el("tbody", {}, sum.otherCompanies.map((c) => el("tr", {}, el("td", {}, c.name), el("td", {}, c.count), el("td", {}, c.userCount))))));
  const list = el("div", { class: "panel" }, el("h3", {}, "Latest choices"), exportBtn,
    rows.length === 0 ? el("div", { class: "muted" }, "Nothing yet. Users appear here only after they switch on contributing.") :
      el("table", {}, el("thead", {}, el("tr", {}, ["Item", "Name", "Platform", "Company", "User", "When"].map((h) => el("th", {}, h)))),
        el("tbody", {}, rows.slice(0, 300).map((r) => el("tr", {}, el("td", {}, r.itemKey), el("td", {}, r.itemName),
          el("td", {}, platformLabel(r.platform)), el("td", {}, r.company),
          el("td", {}, byUid.get(r.uid)?.email || r.uid), el("td", {}, fmtTime(r.updatedMs)))))));
  $("tab-platforms").replaceChildren(bars, companies, list);
}

function download(name, text) {
  const url = URL.createObjectURL(new Blob([text], { type: "text/csv;charset=utf-8" }));
  const a = el("a", { href: url, download: name });
  document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
