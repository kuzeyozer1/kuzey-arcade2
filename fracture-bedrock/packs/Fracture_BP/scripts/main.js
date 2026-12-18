// Fracture SMP for Bedrock — entry point: wires events and timers to the modules.
import { system, world } from "@minecraft/server";
import { registerCommands } from "./commands.js";
import { ELEMENTS, GEMS, GLITCHES } from "./data.js";
import { progress } from "./economy.js";
import { ahExpire, deliverMail, orbitalStrike, weaponHit, weaponPassives, weaponUse } from "./extras.js";
import { ID, isGem } from "./items.js";
import { chooseElement, main } from "./menu.js";
import { afterRespawn, allowDamage, maxHearts, on, onMobKill, onPlayerDeath, secondTick, setup, useHeart } from "./modes.js";
import { cdLeft, onHit, onHurt, passives, reroll, use, useShard } from "./powers.js";
import { profile } from "./store.js";
import { dropHead, refreshTag, registerWorld } from "./world.js";
import { COIN, count, give, quiet, tell, useOne } from "./util.js";

system.beforeEvents.startup.subscribe((startup) => registerCommands(startup));
registerWorld();

// ---------------------------------------------------------------- using items
world.afterEvents.itemUse.subscribe(({ source: p, itemStack: s }) => {
  if (p?.typeId !== "minecraft:player" || !s) return;
  const id = s.typeId;
  if (!id.startsWith("fracture:")) return;
  if (id === ID.menu) return void main(p);
  if (isGem(id) || id === ID.glitch) return use(p, p.isSneaking ? 2 : 1, s);
  if (id === ID.element) {
    if (!profile(p).element) return void chooseElement(p);
    return use(p, p.isSneaking ? 2 : 1, s);
  }
  if (id === ID.heart) { if (useHeart(p)) useOne(p); return; }
  if (id === ID.shard) { if (useShard(p)) useOne(p); return; }
  if (id === ID.reroll) { if (reroll(p)) useOne(p); else tell(p, "§cTurn on Gems, Glitch or Elemental mode to reroll."); return; }
  if (id === ID.core) { if (orbitalStrike(p) !== false) useOne(p); return; }
  if (id === ID.revive) return void main(p);
  weaponUse(p, s);
});

// ---------------------------------------------------------------- deaths
world.afterEvents.entityDie.subscribe(({ deadEntity: dead, damageSource }) => {
  let killer = damageSource?.damagingEntity;
  if (killer?.typeId === "minecraft:wolf") { try { killer = killer.getComponent("minecraft:tameable")?.tamedToPlayer ?? killer; } catch {} }
  if (dead.typeId === "minecraft:player") {
    onPlayerDeath(dead, killer);
    if (killer?.typeId === "minecraft:player" && killer.id !== dead.id) dropHead(dead, killer);
  } else if (killer?.typeId === "minecraft:player") onMobKill(killer, dead);
});

// ---------------------------------------------------------------- joining and respawning
world.afterEvents.playerSpawn.subscribe(({ player: p, initialSpawn }) => {
  system.runTimeout(() => {
    if (!p.isValid) return;
    if (!initialSpawn) return afterRespawn(p);
    const pr = profile(p);
    pr.name = p.name;
    const first = !pr.seen;
    pr.seen = Date.now();
    setup(p);
    if (count(p, ID.menu) === 0) give(p, ID.menu);
    refreshTag(p);
    deliverMail(p);
    tell(p, first
      ? "§5§lWelcome to Fracture SMP!§r §7Use the §dFracture Menu§7 item (or type §f/fracture menu§7) to see modes, kits, the shop and more."
      : `§7Welcome back, §f${p.name}§7! §6${pr.coins} ${COIN}`);
  }, 20);
});

// ---------------------------------------------------------------- damage
world.afterEvents.entityHurt.subscribe((ev) => {
  const v = ev.hurtEntity;
  const a = ev.damageSource?.damagingEntity;
  if (v?.typeId === "minecraft:player" && a && !allowDamage(a, v)) {
    try { const h = v.getComponent("minecraft:health"); h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + ev.damage)); } catch {}
    return;
  }
  try { onHurt(ev); } catch {}
});
world.afterEvents.entityHitEntity.subscribe(({ damagingEntity: a, hitEntity: t }) => {
  if (a?.typeId !== "minecraft:player" || !t?.isValid) return;
  if (t.typeId === "minecraft:player" && !allowDamage(a, t)) return;
  try { weaponHit(a, t); } catch {}
  try { onHit(a, t); } catch {}
});

// ---------------------------------------------------------------- timers
const last = new Map();
function hud(p) {
  if (quiet(p)) return;
  const pr = profile(p);
  const parts = [`§6${pr.coins} ${COIN}`];
  if (on("lifesteal") || on("one_heart")) parts.push(`§c${maxHearts(p)} ❤`);
  if (on("last_life")) parts.push(`§a${pr.lives} lives`);
  const cds = (kind, key, def) => {
    const a = cdLeft(p, kind, key, 1), b = cdLeft(p, kind, key, 2);
    parts.push(`${def.color ?? "§d"}${def.name} §f${a ? Math.ceil(a / 1000) + "s" : "§a✔"}§7/${b ? "§f" + Math.ceil(b / 1000) + "s" : "§a✔"}`);
  };
  if (on("gems") && pr.gem) { cds("gem", pr.gem, GEMS[pr.gem]); parts.push(`§d${pr.energy}◆`); }
  if (on("glitch") && pr.glitch) cds("glitch", pr.glitch, GLITCHES[pr.glitch]);
  if (on("elemental") && pr.element) cds("element", pr.element, ELEMENTS[pr.element]);
  if (pr.bounty) parts.push(`§e☠ ${pr.bounty}`);
  p.onScreenDisplay.setActionBar(parts.join(" §8| "));
}
let t = 0;
system.runInterval(() => {
  t++;
  try { secondTick(); } catch (e) { console.warn("Fracture tick: " + e); }
  for (const p of world.getAllPlayers()) {
    try {
      hud(p);
      const l = p.location, prev = last.get(p.id);
      if (prev && prev.d === p.dimension.id) {
        const d = Math.hypot(l.x - prev.x, l.z - prev.z);
        if (d > 0.5 && d < 30) { const pr = profile(p); pr.walked += d; prev.acc = (prev.acc ?? 0) + d; if (prev.acc >= 100) { progress(p, "walk", Math.floor(prev.acc / 100) * 100); prev.acc %= 100; } }
      }
      last.set(p.id, { x: l.x, z: l.z, d: p.dimension.id, acc: prev?.acc ?? 0 });
    } catch {}
  }
  if (t % 2 === 0) { try { passives(); } catch (e) { console.warn("Fracture passives: " + e); } try { weaponPassives(); } catch {} }
  if (t % 60 === 0) try { ahExpire(); } catch {}
}, 20);
world.afterEvents.playerLeave.subscribe(({ playerId }) => last.delete(playerId));

console.warn("[Fracture] Fracture SMP for Bedrock loaded.");
