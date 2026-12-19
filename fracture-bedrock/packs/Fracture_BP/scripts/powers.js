// Gem, glitch and element powers. Use the power item for ability 1, sneak + use for ability 2.
import { EntityDamageCause, ItemStack, system, world } from "@minecraft/server";
import { ELEMENTS, GEMS, GLITCHES } from "./data.js";
import { addCoins, progress } from "./economy.js";
import { gemId, ID, isGem } from "./items.js";
import { G, profile } from "./store.js";
import { add, bad, bar, count, dist, flatDir, give, inv, now, particle, pick, rand, scale, sound, soundAt, tell, title } from "./util.js";

const on = (m) => G().modes.includes(m);
const cooldowns = new Map(); // player id -> { key: until }
const history = new Map(); // player id -> last positions (for Rewind)
const clones = new Map(); // player id -> [wolf ids]

// ---------------------------------------------------------------- helpers
/** Mutual trust or same clan: these players are friends and powers skip them. */
export function friends(a, b) {
  if (!a || !b || a.id === b.id) return a?.id === b?.id;
  const pa = profile(a), pb = profile(b);
  if (pa.clan && pa.clan === pb.clan) return true;
  return pa.trusts.includes(b.id) && pb.trusts.includes(a.id);
}
const SKIP = ["minecraft:item", "minecraft:xp_orb", "minecraft:arrow", "minecraft:tnt", "minecraft:lightning_bolt", "minecraft:armor_stand", "minecraft:painting", "minecraft:fireworks_rocket", "minecraft:area_effect_cloud", "minecraft:ender_pearl", "minecraft:wind_charge_projectile", "minecraft:snowball", "minecraft:egg", "minecraft:thrown_trident"];
export function foes(p, r, center = p.location) {
  const list = [];
  for (const e of p.dimension.getEntities({ location: center, maxDistance: r, excludeTypes: SKIP })) {
    if (e.id === p.id || !e.isValid) continue;
    if (!e.getComponent("minecraft:health")) continue;
    if (e.typeId === "minecraft:player") {
      if (friends(p, e)) continue;
      try { if (e.getGameMode?.() === "Spectator" || e.getGameMode?.() === "spectator") continue; } catch {}
    }
    const tame = e.getComponent("minecraft:tameable");
    if (tame?.tamedToPlayerId === p.id) continue;
    list.push(e);
  }
  return list;
}
export function hurt(p, e, dmg) {
  try { e.applyDamage(dmg, { cause: EntityDamageCause.entityAttack, damagingEntity: p }); } catch {}
}
export function knock(e, dir, h, v) {
  try { e.applyKnockback({ x: dir.x * h, z: dir.z * h }, v); return; } catch {}
  try { e.applyKnockback(dir.x, dir.z, h, v); } catch {}
}
export function away(from, e) {
  const dx = e.location.x - from.x, dz = e.location.z - from.z;
  const l = Math.hypot(dx, dz) || 1;
  return { x: dx / l, z: dz / l };
}
export function effect(e, id, sec, amp = 0) {
  try { e.addEffect(id, Math.round(sec * 20), { amplifier: amp, showParticles: true }); } catch {}
}
function heal(e, n) {
  const h = e.getComponent("minecraft:health");
  if (h) h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + n));
}
function ring(p, id, r, n = 16) {
  for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2;
    particle(p.dimension, id, { x: p.location.x + Math.cos(a) * r, y: p.location.y + 0.4, z: p.location.z + Math.sin(a) * r });
  }
}
function line(p, id, len, step = 1) {
  const eye = p.getHeadLocation(), v = p.getViewDirection();
  for (let d = 1; d <= len; d += step) particle(p.dimension, id, add(eye, scale(v, d)));
}
function aimed(p, max = 25) {
  try {
    for (const hit of p.getEntitiesFromViewDirection({ maxDistance: max })) {
      const e = hit.entity;
      if (e.id !== p.id && e.getComponent("minecraft:health") && !(e.typeId === "minecraft:player" && friends(p, e))) return e;
    }
  } catch {}
  return undefined;
}
function aimedSpot(p, max = 30) {
  try {
    const hit = p.getBlockFromViewDirection({ maxDistance: max });
    if (hit) return { x: hit.block.location.x + 0.5, y: hit.block.location.y + 1, z: hit.block.location.z + 0.5 };
  } catch {}
  return add(p.location, scale(p.getViewDirection(), max));
}
/** Teleports up to n blocks where the player looks, stopping before walls. */
export function blink(p, n) {
  const v = p.getViewDirection();
  let d = n;
  try {
    const hit = p.getBlockFromViewDirection({ maxDistance: n });
    if (hit) d = Math.max(0, dist(p.getHeadLocation(), hit.block.location) - 1.5);
  } catch {}
  const to = add(p.location, scale(v, d));
  to.y = Math.max(to.y, p.dimension.heightRange.min + 1);
  particle(p.dimension, "minecraft:portal_reverse_particle", p.location);
  p.teleport(to, { keepVelocity: false });
  particle(p.dimension, "minecraft:portal_reverse_particle", to);
  soundAt(p.dimension, to, "mob.endermen.portal");
}
function dash(p, h, v) {
  knock(p, flatDir(p), h, v);
}

// ---------------------------------------------------------------- abilities
const GEM_ABILITY = {
  ember: [
    (p) => { dash(p, 2.4, 0.3); system.runTimeout(() => { for (const e of foes(p, 3.5)) { e.setOnFire(4, true); hurt(p, e, 4); } ring(p, "minecraft:basic_flame_particle", 1.5); }, 6); sound(p, "mob.blaze.shoot"); },
    (p) => { for (const e of foes(p, 6)) { e.setOnFire(6, true); hurt(p, e, 5); } ring(p, "minecraft:basic_flame_particle", 3); ring(p, "minecraft:basic_flame_particle", 5, 24); sound(p, "mob.ghast.fireball"); },
  ],
  gale: [
    (p) => { knock(p, { x: 0, z: 0 }, 0, 1.5); effect(p, "slow_falling", 6); particle(p.dimension, "minecraft:wind_explosion_emitter", p.location); sound(p, "wind_charge.burst"); },
    (p) => { for (const e of foes(p, 7)) { knock(e, away(p.location, e), 2.6, 0.6); hurt(p, e, 2); } particle(p.dimension, "minecraft:breeze_wind_explosion_emitter", p.location); sound(p, "wind_charge.burst"); },
  ],
  vital: [
    (p) => { heal(p, 8); effect(p, "regeneration", 5, 1); particle(p.dimension, "minecraft:heart_particle", add(p.location, { x: 0, y: 2, z: 0 })); sound(p, "random.levelup", 1.6); },
    (p) => { let n = 0; for (const e of foes(p, 6)) { hurt(p, e, 4); n++; } heal(p, 2 * n); ring(p, "minecraft:villager_happy", 3); sound(p, "mob.witch.drink"); },
  ],
  stone: [
    (p) => { effect(p, "resistance", 8, 2); effect(p, "slowness", 8, 0); ring(p, "minecraft:critical_hit_emitter", 1.2); sound(p, "random.anvil_land", 0.8, 0.6); },
    (p) => { for (const e of foes(p, 6)) { hurt(p, e, 5); effect(e, "slowness", 4, 2); knock(e, away(p.location, e), 0.4, 0.5); } ring(p, "minecraft:huge_explosion_emitter", 3, 6); sound(p, "random.explode", 0.6, 0.7); },
  ],
  tide: [
    (p) => { dash(p, 3.2, 0.25); effect(p, "water_breathing", 30); particle(p.dimension, "minecraft:water_evaporation_bucket_emitter", p.location); sound(p, "item.trident.riptide_1"); },
    (p) => { for (const e of foes(p, 8)) { const d = away(p.location, e); knock(e, { x: -d.x, z: -d.z }, 1.6, 0.2); effect(e, "slowness", 4, 1); hurt(p, e, 3); } ring(p, "minecraft:water_evaporation_bucket_emitter", 4, 12); sound(p, "bucket.empty_water"); },
  ],
  fortune: [
    (p) => { effect(p, "haste", 30, 2); effect(p, "village_hero", 60); sound(p, "random.orb", 1.4); },
    (p) => { const r = pick([["diamond", 2], ["emerald", 4], ["gold_ingot", 6], ["iron_ingot", 8], null]); if (r) give(p, new ItemStack("minecraft:" + r[0], r[1])); else addCoins(p, 50, "Jackpot!"); title(p, "§6JACKPOT", r ? `§e${r[1]}x ${r[0].replace("_", " ")}` : "§e+50 coins"); sound(p, "random.levelup"); },
  ],
  shadow: [
    (p) => { effect(p, "invisibility", 8); effect(p, "speed", 8, 1); particle(p.dimension, "minecraft:sculk_soul_particle", p.location); sound(p, "mob.endermen.portal", 0.6); },
    (p) => { const t = aimed(p, 20); if (!t) return bad(p, "Look at someone within 20 blocks."), false; const v = t.getViewDirection(); const to = { x: t.location.x - v.x * 1.5, y: t.location.y, z: t.location.z - v.z * 1.5 }; p.teleport(to, { facingLocation: t.location }); effect(t, "blindness", 2); sound(p, "mob.endermen.portal"); },
  ],
};

const GLITCH_ABILITY = {
  blink: [
    (p) => blink(p, 8),
    (p) => { const h = history.get(p.id); if (!h || h.length < 5) return bad(p, "Nothing to rewind to yet."), false; const to = h[0]; p.teleport(to, { dimension: world.getDimension(to.dim) }); particle(p.dimension, "minecraft:portal_reverse_particle", to); sound(p, "mob.endermen.portal", 0.5); },
  ],
  lag: [
    (p) => { for (const e of foes(p, 7)) { effect(e, "slowness", 3, 10); effect(e, "mining_fatigue", 3, 3); effect(e, "weakness", 3, 1); } ring(p, "minecraft:electric_spark_particle", 4, 20); sound(p, "random.click", 0.5); },
    (p) => { const spot = { ...p.location }, dim = p.dimension; tell(p, "§dRubber band set. You snap back in 4 seconds."); system.runTimeout(() => { if (p.isValid) { p.teleport(spot, { dimension: dim }); heal(p, 4); sound(p, "random.click", 1.8); } }, 80); },
  ],
  clone: [
    (p) => {
      despawnClones(p);
      const ids = [];
      for (let i = 0; i < 2; i++) {
        try {
          const w = p.dimension.spawnEntity("minecraft:wolf", add(p.location, { x: i ? 1 : -1, y: 0, z: 1 }));
          w.getComponent("minecraft:tameable")?.tame(p);
          w.nameTag = "§d" + p.name;
          effect(w, "strength", 20, 1); effect(w, "speed", 20, 1);
          ids.push(w.id);
        } catch {}
      }
      clones.set(p.id, ids);
      system.runTimeout(() => despawnClones(p), 400);
      sound(p, "mob.wolf.bark");
    },
    (p) => {
      const ids = clones.get(p.id) ?? [];
      const w = ids.map((id) => world.getEntity(id)).find((e) => e?.isValid);
      const other = w ?? aimed(p, 20);
      if (!other) return bad(p, "No clone or target to swap with."), false;
      const a = { ...p.location }, b = { ...other.location };
      p.teleport(b); other.teleport(a);
      sound(p, "mob.endermen.portal");
    },
  ],
  gravity: [
    (p) => { for (const e of foes(p, 7)) effect(e, "levitation", 3, 1); sound(p, "mob.shulker.shoot"); },
    (p) => { const list = foes(p, 7); for (const e of list) knock(e, { x: 0, z: 0 }, 0, 1.2); system.runTimeout(() => { for (const e of list) if (e.isValid) { knock(e, { x: 0, z: 0 }, 0, -3); hurt(p, e, 4); } }, 14); sound(p, "mob.shulker.shoot", 0.6); },
  ],
  packet: [
    (p) => { for (const e of foes(p, 8)) { effect(e, "blindness", 5); effect(e, "nausea", 6); effect(e, "darkness", 5); } sound(p, "random.fizz"); },
    (p) => { effect(p, "invisibility", 4); const a = Math.random() * Math.PI * 2; p.teleport(add(p.location, { x: Math.cos(a) * 4, y: 0.2, z: Math.sin(a) * 4 })); sound(p, "random.fizz", 1.6); },
  ],
  corrupt: [
    (p) => { const t = aimed(p, 12); if (!t) return bad(p, "Look at someone within 12 blocks."), false; effect(t, "wither", 6, 1); hurt(p, t, 4); line(p, "minecraft:sculk_soul_particle", dist(p.location, t.location)); sound(p, "mob.wither.shoot"); },
    (p) => { for (const e of foes(p, 6)) { effect(e, "wither", 8); effect(e, "weakness", 8); effect(e, "poison", 4); } ring(p, "minecraft:sculk_soul_particle", 3, 20); sound(p, "mob.wither.ambient"); },
  ],
};

const ELEMENT_ABILITY = {
  fire: [
    (p) => { const t = aimed(p, 25); line(p, "minecraft:basic_flame_particle", t ? dist(p.location, t.location) : 25, 0.7); if (t) { t.setOnFire(5, true); hurt(p, t, 6); } sound(p, "mob.blaze.shoot"); },
    (p) => { for (const e of foes(p, 8)) { e.setOnFire(8, true); hurt(p, e, 4); } ring(p, "minecraft:basic_flame_particle", 4, 20); ring(p, "minecraft:lava_particle", 6, 12); sound(p, "mob.ghast.fireball"); },
  ],
  water: [
    (p) => { const v = flatDir(p); for (const e of foes(p, 8)) { const d = away(p.location, e); if (d.x * v.x + d.z * v.z > 0.3) { knock(e, d, 3, 0.4); hurt(p, e, 2); e.extinguishFire?.(); } } line(p, "minecraft:water_evaporation_bucket_emitter", 8, 2); sound(p, "bucket.empty_water"); },
    (p) => { for (const e of [p, ...p.dimension.getPlayers({ location: p.location, maxDistance: 8 }).filter((x) => x.id !== p.id && friends(p, x))]) { effect(e, "regeneration", 8, 1); e.extinguishFire?.(); } ring(p, "minecraft:water_evaporation_bucket_emitter", 4, 12); sound(p, "ambient.weather.rain", 1.2); },
  ],
  earth: [
    (p) => rockWall(p),
    (p) => { for (const e of foes(p, 8)) { hurt(p, e, 6); effect(e, "slowness", 4, 1); knock(e, away(p.location, e), 0.5, 0.7); } ring(p, "minecraft:huge_explosion_emitter", 4, 6); sound(p, "random.explode", 0.5, 0.8); },
  ],
  air: [
    (p) => { dash(p, 1.6, 1.4); effect(p, "slow_falling", 5); particle(p.dimension, "minecraft:wind_explosion_emitter", p.location); sound(p, "wind_charge.burst"); },
    (p) => { for (const e of foes(p, 7)) { effect(e, "levitation", 2, 2); knock(e, away(p.location, e), 2, 0.4); hurt(p, e, 3); } ring(p, "minecraft:breeze_wind_explosion_emitter", 3, 8); sound(p, "wind_charge.burst", 0.7); },
  ],
  lightning: [
    (p) => { const t = aimed(p, 30); const at = t ? t.location : aimedSpot(p, 30); bolt(p, at); },
    (p) => { let n = 0; const run = system.runInterval(() => { if (!p.isValid || n++ >= 6) return system.clearRun(run); const list = foes(p, 10); const at = list.length ? pick(list).location : add(p.location, { x: rand(16) - 8, y: 0, z: rand(16) - 8 }); bolt(p, at); }, 10); },
  ],
  ice: [
    (p) => { const t = aimed(p, 25); line(p, "minecraft:snowflake_particle", t ? dist(p.location, t.location) : 25, 0.7); if (t) { effect(t, "slowness", 4, 3); hurt(p, t, 5); } sound(p, "random.glass", 1.4); },
    (p) => { const list = foes(p, 8); for (const e of list) { effect(e, "slowness", 6, 2); effect(e, "mining_fatigue", 6, 1); } let n = 0; const run = system.runInterval(() => { if (n++ >= 3) return system.clearRun(run); for (const e of list) if (e.isValid) hurt(p, e, 3); ring(p, "minecraft:snowflake_particle", 5, 24); }, 20); sound(p, "random.glass", 0.6); },
  ],
};

function bolt(p, at) {
  try { p.dimension.spawnEntity("minecraft:lightning_bolt", at); } catch {}
  for (const e of foes(p, 3, at)) hurt(p, e, 5);
}

function rockWall(p) {
  const v = flatDir(p);
  const side = { x: -v.z, z: v.x };
  const base = add(p.location, scale(v, 3));
  const placed = [];
  for (let s = -2; s <= 2; s++) for (let h = 0; h < 3; h++) {
    const loc = { x: Math.floor(base.x + side.x * s), y: Math.floor(base.y) + h, z: Math.floor(base.z + side.z * s) };
    try {
      const b = p.dimension.getBlock(loc);
      if (b && b.isAir && canBuild(p, loc)) { b.setType("minecraft:cobblestone"); placed.push(loc); }
    } catch {}
  }
  sound(p, "dig.stone");
  system.runTimeout(() => {
    for (const loc of placed) try { const b = p.dimension.getBlock(loc); if (b?.typeId === "minecraft:cobblestone") b.setType("minecraft:air"); } catch {}
  }, 200);
}
// set by claims.js so powers can't build in someone else's land
let canBuild = () => true;
export function setBuildCheck(fn) { canBuild = fn; }

function despawnClones(p) {
  for (const id of clones.get(p.id) ?? []) try { world.getEntity(id)?.remove(); } catch {}
  clones.delete(p.id);
}

// ---------------------------------------------------------------- using powers
export function which(p, stack) {
  const id = stack?.typeId;
  const pr = profile(p);
  if (isGem(id)) return { kind: "gem", key: id.slice("fracture:gem_".length) };
  if (id === ID.glitch && pr.glitch) return { kind: "glitch", key: pr.glitch };
  if (id === ID.element && pr.element) return { kind: "element", key: pr.element };
  // /fracture ability without the item in hand: use what they own
  if (!stack) {
    if (on("gems") && pr.gem) return { kind: "gem", key: pr.gem };
    if (on("glitch") && pr.glitch) return { kind: "glitch", key: pr.glitch };
    if (on("elemental") && pr.element) return { kind: "element", key: pr.element };
  }
  return undefined;
}
function info(kind, key) {
  return kind === "gem" ? GEMS[key] : kind === "glitch" ? GLITCHES[key] : ELEMENTS[key];
}
function table(kind) {
  return kind === "gem" ? GEM_ABILITY : kind === "glitch" ? GLITCH_ABILITY : ELEMENT_ABILITY;
}
export function cdLeft(p, kind, key, slot) {
  const until = cooldowns.get(p.id)?.[`${kind}:${key}:${slot}`] ?? 0;
  return Math.max(0, until - now());
}

export function use(p, slot, stack) {
  const w = which(p, stack);
  if (!w) return bad(p, "You don't have a power item. Turn on a power mode, or pick one in the menu.");
  const def = info(w.kind, w.key);
  if (!def) return;
  if (w.kind === "gem" && profile(p).energy <= 0) return bad(p, "Your gem has no energy. Use an Energy Shard to charge it.");
  const left = cdLeft(p, w.kind, w.key, slot);
  if (left > 0) return bar(p, `§c${slot === 1 ? def.a1 : def.a2} §7ready in §f${Math.ceil(left / 1000)}s`);
  const fn = table(w.kind)[w.key][slot - 1];
  let ok;
  try { ok = fn(p); } catch (e) { console.warn("Fracture power error: " + e); }
  if (ok === false) return;
  const cd = (cooldowns.get(p.id) ?? {});
  cd[`${w.kind}:${w.key}:${slot}`] = now() + def.cd[slot - 1] * 1000;
  cooldowns.set(p.id, cd);
  bar(p, `${def.color ?? "§d"}✦ ${slot === 1 ? def.a1 : def.a2}`);
  progress(p, "ability");
}

// ---------------------------------------------------------------- giving and rolling powers
export function ensurePowers(p) {
  const pr = profile(p);
  if (pr.elim) return;
  if (on("gems")) {
    if (!pr.gem) pr.gem = pick(Object.keys(GEMS));
    if (count(p, gemId(pr.gem)) === 0) { give(p, gemItem(pr)); tell(p, `${GEMS[pr.gem].color}You carry the ${GEMS[pr.gem].name} Gem. §7Use it, or sneak + use it.`); }
  }
  if (on("glitch")) {
    if (!pr.glitch) { pr.glitch = pick(Object.keys(GLITCHES)); pr.glitchAt = now(); }
    if (count(p, ID.glitch) === 0) give(p, glitchItem(pr));
  }
  if (on("elemental")) {
    if (count(p, ID.element) === 0) give(p, elementItem(pr));
  }
}
function gemItem(pr) {
  const g = GEMS[pr.gem];
  const s = new ItemStack(gemId(pr.gem), 1);
  s.setLore([`§7Passive: ${g.passive}`, `§fUse: §e${g.a1}`, `§fSneak + use: §e${g.a2}`]);
  return s;
}
function glitchItem(pr) {
  const g = GLITCHES[pr.glitch];
  const s = new ItemStack(ID.glitch, 1);
  s.nameTag = `§d${g.name} Glitch`;
  s.setLore([`§fUse: §e${g.a1}`, `§fSneak + use: §e${g.a2}`, "§7Re-rolls when you die and every 30 min."]);
  return s;
}
function elementItem(pr) {
  const s = new ItemStack(ID.element, 1);
  if (pr.element) {
    const e = ELEMENTS[pr.element];
    s.nameTag = `${e.color}${e.name} Orb`;
    s.setLore([`§7Passive: ${e.passive}`, `§fUse: §e${e.a1}`, `§fSneak + use: §e${e.a2}`]);
  } else s.setLore(["§7Use it to choose your element."]);
  return s;
}
/** Replaces the player's power items with fresh ones (after a change). */
export function refreshItems(p) {
  const c = inv(p), pr = profile(p);
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (!s) continue;
    if (s.typeId === ID.glitch && pr.glitch) c.setItem(i, glitchItem(pr));
    else if (s.typeId === ID.element) c.setItem(i, elementItem(pr));
    else if (isGem(s.typeId) && pr.gem && s.typeId !== gemId(pr.gem)) c.setItem(i, gemItem(pr));
  }
  ensurePowers(p);
}
export function setElement(p, el) {
  profile(p).element = el;
  refreshItems(p);
  title(p, ELEMENTS[el].color + ELEMENTS[el].name, "§7is your element now");
  sound(p, "random.levelup");
}
export function rollGlitch(p, why) {
  const pr = profile(p);
  const old = pr.glitch;
  const keys = Object.keys(GLITCHES).filter((k) => k !== old);
  pr.glitch = pick(keys);
  pr.glitchAt = now();
  refreshItems(p);
  title(p, "§d" + GLITCHES[pr.glitch].name, "§7" + why);
}
export function reroll(p) {
  const pr = profile(p);
  if (on("gems")) {
    pr.gem = pick(Object.keys(GEMS).filter((g) => g !== pr.gem));
    removeGems(p);
    pr.energy = Math.max(pr.energy, 3);
    ensurePowers(p);
    title(p, GEMS[pr.gem].color + GEMS[pr.gem].name + " Gem", "§7your new gem");
    return true;
  }
  if (on("glitch")) { rollGlitch(p, "rerolled"); return true; }
  if (on("elemental")) { pr.element = ""; refreshItems(p); tell(p, "§bUse your Element Orb to pick a new element."); return true; }
  return false;
}
export function useShard(p) {
  const pr = profile(p);
  if (pr.energy >= 5) return bad(p, "Your gem is already full (5/5)."), false;
  pr.energy++;
  good2(p, `Gem energy: ${pr.energy}/5`);
  return true;
}
const good2 = (p, m) => { tell(p, "§d" + m); sound(p, "random.orb", 1.4); };

export function removeGems(p) {
  const c = inv(p);
  for (let i = 0; i < c.size; i++) { const s = c.getItem(i); if (s && (isGem(s.typeId) || s.typeId === ID.glitch || s.typeId === ID.element)) c.setItem(i, undefined); }
}

// ---------------------------------------------------------------- passives (every 2 seconds)
export function passives() {
  for (const p of world.getAllPlayers()) {
    const pr = profile(p);
    if (pr.elim) continue;
    // remember positions for Rewind
    const h = history.get(p.id) ?? [];
    h.push({ x: p.location.x, y: p.location.y, z: p.location.z, dim: p.dimension.id });
    if (h.length > 3) h.shift(); // 3 samples * 2s = about 5 seconds back
    history.set(p.id, h);

    if (on("gems") && pr.gem && pr.energy > 0 && count(p, gemId(pr.gem)) > 0) {
      const g = GEMS[pr.gem];
      if (g.effect) effect(p, g.effect[0], 3, g.effect[1]);
      if (pr.gem === "vital" && Math.random() < 0.34) effect(p, "regeneration", 2, 0);
      if (pr.gem === "tide" && p.isInWater) effect(p, "conduit_power", 3);
    }
    if (on("elemental") && pr.element && count(p, ID.element) > 0) {
      const e = ELEMENTS[pr.element];
      if (e.effect) effect(p, e.effect[0], 3, e.effect[1]);
    }
    if (on("glitch") && pr.glitch && now() - (pr.glitchAt ?? 0) > 30 * 60000) rollGlitch(p, "your glitch shifted (every 30 min)");
  }
}

/** Element passives that react to damage and hits. */
export function onHurt(ev) {
  const e = ev.hurtEntity;
  if (e.typeId !== "minecraft:player" || !on("elemental")) return;
  const pr = profile(e);
  if (pr.element === "air" && ev.damageSource.cause === "fall") heal(e, ev.damage);
}
export function onHit(attacker, target) {
  if (attacker.typeId !== "minecraft:player" || !on("elemental")) return;
  const pr = profile(attacker);
  if (pr.element === "ice") effect(target, "slowness", 2, 1);
}
