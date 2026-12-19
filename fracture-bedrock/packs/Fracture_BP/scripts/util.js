// Small helpers used everywhere.
import { CommandPermissionLevel, EquipmentSlot, ItemStack, system, world } from "@minecraft/server";

export const NS = "fracture";
export const PREFIX = "§5Fracture §8» §r";
export const COIN = "⛃";

export const now = () => Date.now();
export const rand = (n) => Math.floor(Math.random() * n);
export const pick = (list) => list[rand(list.length)];
export const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

export function tell(p, msg) {
  try { p.sendMessage(PREFIX + msg); } catch {}
}
export const good = (p, msg) => tell(p, "§a" + msg);
export const bad = (p, msg) => { tell(p, "§c" + msg); sound(p, "note.bass", 0.8); };
export function all(msg) {
  world.sendMessage(PREFIX + msg);
}

const quietUntil = new Map();
/** Action bar message that the HUD will not overwrite for a moment. */
export function bar(p, msg, ms = 2500) {
  try { p.onScreenDisplay.setActionBar(msg); } catch {}
  quietUntil.set(p.id, now() + ms);
}
export const quiet = (p) => (quietUntil.get(p.id) ?? 0) > now();

export function title(p, t, sub = "", stay = 50) {
  try { p.onScreenDisplay.setTitle(t, { subtitle: sub, fadeInDuration: 5, stayDuration: stay, fadeOutDuration: 10 }); } catch {}
}
export function titleAll(t, sub) {
  for (const p of world.getAllPlayers()) title(p, t, sub);
}
export function sound(p, id, pitch = 1, volume = 1) {
  try { p.playSound(id, { pitch, volume }); } catch {}
}
export function soundAt(dim, loc, id) {
  try { dim.playSound(id, loc); } catch {}
}
export function particle(dim, id, loc) {
  try { dim.spawnParticle(id, loc); } catch {}
}

export function fmtTime(ms) {
  ms = Math.max(0, ms);
  const s = Math.ceil(ms / 1000);
  if (s < 60) return s + "s";
  const m = Math.floor(s / 60);
  if (m < 60) return m + "m " + (s % 60) + "s";
  const h = Math.floor(m / 60);
  return h + "h " + (m % 60) + "m";
}
export function pretty(id) {
  return id.replace(/^[a-z_]+:/, "").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}

export function isOp(p) {
  if (!p || p.typeId !== "minecraft:player") return true; // console / command blocks
  try { if (p.playerPermissionLevel >= 2) return true; } catch {}
  try { return p.commandPermissionLevel >= CommandPermissionLevel.GameDirectors; } catch { return false; }
}

export const online = () => world.getAllPlayers();
export function byName(name) {
  if (!name) return undefined;
  name = String(name).toLowerCase();
  return online().find((p) => p.name.toLowerCase() === name);
}

// ---------------------------------------------------------------- items
export function inv(p) {
  return p.getComponent("minecraft:inventory").container;
}
export function give(p, stack) {
  if (typeof stack === "string") stack = new ItemStack(stack, 1);
  try {
    const left = inv(p).addItem(stack);
    if (left) p.dimension.spawnItem(left, p.location);
  } catch {
    try { p.dimension.spawnItem(stack, p.location); } catch {}
  }
}
export function item(id, amount = 1, name, lore) {
  const s = new ItemStack(id.includes(":") ? id : "minecraft:" + id, amount);
  if (name) s.nameTag = name;
  if (lore) s.setLore(lore);
  return s;
}
export function count(p, id) {
  const c = inv(p);
  let n = 0;
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (s && s.typeId === id) n += s.amount;
  }
  return n;
}
export function take(p, id, amount) {
  const c = inv(p);
  for (let i = 0; i < c.size && amount > 0; i++) {
    const s = c.getItem(i);
    if (!s || s.typeId !== id) continue;
    const n = Math.min(amount, s.amount);
    amount -= n;
    if (n === s.amount) c.setItem(i, undefined);
    else { s.amount -= n; c.setItem(i, s); }
  }
  return amount === 0;
}
export function held(p) {
  try { return p.getComponent("minecraft:equippable").getEquipment(EquipmentSlot.Mainhand); } catch { return undefined; }
}
export function setHeld(p, stack) {
  try { p.getComponent("minecraft:equippable").setEquipment(EquipmentSlot.Mainhand, stack); } catch {}
}
export function useOne(p, stack) {
  if (!stack) return;
  const c = inv(p);
  const slot = p.selectedSlotIndex;
  const cur = c.getItem(slot);
  if (!cur || cur.typeId !== stack.typeId) { take(p, stack.typeId, 1); return; }
  if (cur.amount <= 1) c.setItem(slot, undefined);
  else { cur.amount--; c.setItem(slot, cur); }
}

// ---------------------------------------------------------------- vectors
export const add = (a, b) => ({ x: a.x + b.x, y: a.y + b.y, z: a.z + b.z });
export const scale = (a, k) => ({ x: a.x * k, y: a.y * k, z: a.z * k });
export const dist = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
export function flatDir(p) {
  const v = p.getViewDirection();
  const l = Math.hypot(v.x, v.z) || 1;
  return { x: v.x / l, y: 0, z: v.z / l };
}
export function locStr(l, dim = "overworld") {
  return `${dim.replace("minecraft:", "")}|${Math.floor(l.x)}|${Math.floor(l.y)}|${Math.floor(l.z)}`;
}
export function parseLoc(s) {
  const [d, x, y, z] = s.split("|");
  return { dimension: world.getDimension(d), x: +x + 0.5, y: +y, z: +z + 0.5 };
}

/** Shows a form; waits while the player has chat or another screen open. */
export async function show(p, form, tries = 20) {
  for (let i = 0; i < tries; i++) {
    const r = await form.show(p);
    if (r.canceled && r.cancelationReason === "UserBusy") {
      await new Promise((res) => system.runTimeout(res, 10));
      continue;
    }
    return r;
  }
  return { canceled: true };
}
