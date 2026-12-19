// Saves everything in world dynamic properties as JSON.
// Each player has their own key; shared data has a few keys. Big values are split.
import { system, world } from "@minecraft/server";

const CHUNK = 30000;
const cache = new Map();
const dirty = new Set();

function readRaw(key) {
  const n = world.getDynamicProperty(key + "#n");
  if (typeof n !== "number") {
    const v = world.getDynamicProperty(key);
    return typeof v === "string" ? v : undefined;
  }
  let s = "";
  for (let i = 0; i < n; i++) s += world.getDynamicProperty(key + "#" + i) ?? "";
  return s;
}
function writeRaw(key, str) {
  const old = world.getDynamicProperty(key + "#n");
  const n = Math.max(1, Math.ceil(str.length / CHUNK));
  for (let i = 0; i < n; i++) world.setDynamicProperty(key + "#" + i, str.slice(i * CHUNK, (i + 1) * CHUNK));
  if (typeof old === "number") for (let i = n; i < old; i++) world.setDynamicProperty(key + "#" + i, undefined);
  world.setDynamicProperty(key + "#n", n);
}

/** Returns the stored object for key (created from def() if missing). Mutate it, then call mark(key). */
export function get(key, def) {
  if (cache.has(key)) return cache.get(key);
  let v;
  try { const raw = readRaw(key); if (raw) v = JSON.parse(raw); } catch (e) { console.warn("Fracture: bad data in " + key + ": " + e); }
  if (v === undefined) v = def ? def() : {};
  else if (def) { const d = def(); for (const k in d) if (!(k in v)) v[k] = d[k]; }
  cache.set(key, v);
  return v;
}
export function mark(key) {
  dirty.add(key);
}
export function save() {
  for (const key of dirty) {
    try { writeRaw(key, JSON.stringify(cache.get(key))); } catch (e) { console.warn("Fracture: could not save " + key + ": " + e); }
  }
  dirty.clear();
}
export function keys(prefix) {
  return world.getDynamicPropertyIds().filter((k) => k.startsWith(prefix) && k.endsWith("#n")).map((k) => k.slice(0, -2));
}

// ---------------------------------------------------------------- players
export function newProfile(name) {
  return {
    name, coins: 100, hearts: 10, lives: 3, elim: false,
    gem: "", glitch: "", element: "", energy: 3,
    trusts: [], title: "", clan: "",
    kitUsed: {}, lastDaily: 0, streak: 0, qDay: "", quests: [],
    ach: [], bounty: 0, streak2: 0, kills: 0, deaths: 0, mobKills: 0, mined: 0, walked: 0,
    keys: { common: 0, rare: 0, legendary: 0 }, lastKey: 0, extraClaims: 0,
    homes: {}, mail: [], mailCoins: 0, fkey: true, journal: false, seen: 0,
  };
}
export function profile(p) {
  const key = "p:" + (typeof p === "string" ? p : p.id);
  const pr = get(key, () => newProfile(typeof p === "string" ? "?" : p.name));
  if (typeof p !== "string" && pr.name !== p.name) pr.name = p.name;
  mark(key);
  return pr;
}
/** All saved profiles: [id, profile]. */
export function profiles() {
  return keys("p:").map((k) => [k.slice(2), get(k)]);
}
export function idByName(name) {
  name = String(name).toLowerCase();
  for (const [id, pr] of profiles()) if (pr.name.toLowerCase() === name) return id;
  return undefined;
}

// ---------------------------------------------------------------- shared
export const G = () => {
  const g = get("g:main", () => ({ modes: [], pluginsOff: [], spawn: "", runners: [], legendary: {}, aSeq: 1, setup: false }));
  mark("g:main");
  return g;
};
export const claimsData = () => { mark("g:claims"); return get("g:claims", () => ({})); };
export const clansData = () => { mark("g:clans"); return get("g:clans", () => ({})); };
export const auctionsData = () => { mark("g:ah"); return get("g:ah", () => ({ list: [] })); };

system.runInterval(save, 100);
