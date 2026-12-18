// The 12 SMP modes: hearts, lives, elimination, revives and the timed modes.
import { GameMode, ItemStack, system, world } from "@minecraft/server";
import { MODES, PRESETS } from "./data.js";
import { addCoins, onPlayerKill, progress } from "./economy.js";
import { ID, isPowerItem, randomItem } from "./items.js";
import { ensurePowers, friends, refreshItems, rollGlitch } from "./powers.js";
import { G, idByName, profile } from "./store.js";
import { all, bad, bar, COIN, count, give, good, now, pick, quiet, sound, tell, title, titleAll } from "./util.js";

export const on = (m) => G().modes.includes(m);

// ---------------------------------------------------------------- hearts
export function maxHearts(p) {
  const pr = profile(p);
  if (on("one_heart")) return 1;
  if (on("lifesteal")) return Math.max(1, Math.min(40, pr.hearts));
  return 10;
}
/** Applies the player's max hearts with the player.json component groups. */
export function applyHearts(p) {
  const n = maxHearts(p);
  try {
    const h = p.getComponent("minecraft:health");
    const cur = h?.currentValue ?? 20;
    p.triggerEvent("fracture:hearts_" + n);
    system.run(() => { try { const h2 = p.getComponent("minecraft:health"); h2.setCurrentValue(Math.min(h2.effectiveMax, Math.max(1, cur))); } catch {} });
  } catch (e) { console.warn("Fracture hearts: " + e); }
}

// ---------------------------------------------------------------- toggling
export function toggle(mode, state) {
  const g = G();
  const was = g.modes.includes(mode);
  const want = state ?? !was;
  if (want === was) return;
  if (want) g.modes.push(mode); else g.modes = g.modes.filter((m) => m !== mode);
  const m = MODES[mode];
  all(`${want ? "§a▶ Mode ON" : "§c■ Mode OFF"}: §f${m.name}`);
  if (want) all("§7" + m.desc);
  for (const p of world.getAllPlayers()) setup(p);
}
export function preset(id) {
  const pr = PRESETS.find((x) => x.id === id);
  if (!pr) return "Presets: " + PRESETS.map((x) => x.id).join(", ");
  G().modes = [...pr.modes];
  all(`§d★ Preset: §f${pr.name} §7${pr.desc}`);
  titleAll("§d" + pr.name, "§7" + pr.modes.map((m) => MODES[m].name).join(" · "));
  for (const p of world.getAllPlayers()) setup(p);
  return null;
}

/** Brings a player in line with the active modes (on join, respawn and mode change). */
export function setup(p) {
  const pr = profile(p);
  applyHearts(p);
  if (on("last_life")) lifeColor(p);
  else clearLifeColor(p);
  if (pr.elim && anyElimination()) {
    try { p.setGameMode(GameMode.Spectator); } catch {}
    return;
  }
  if (pr.elim && !anyElimination()) { pr.elim = false; try { p.setGameMode(GameMode.Survival); } catch {} }
  ensurePowers(p);
  if (on("mace") && count(p, "minecraft:mace") === 0 && !pr.gotMace) { give(p, "minecraft:mace"); give(p, new ItemStack("minecraft:wind_charge", 8)); pr.gotMace = true; }
}
export const anyElimination = () => on("lifesteal") || on("last_life") || on("one_heart");

function lifeColor(p) {
  const l = profile(p).lives;
  const c = l >= 3 ? "§a" : l === 2 ? "§e" : l === 1 ? "§c" : "§7";
  const tag = profile(p).clanTag ? `§7[${profile(p).clanTag}§7] ` : "";
  p.nameTag = tag + c + p.name;
}
function clearLifeColor(p) {
  const tag = profile(p).clanTag;
  p.nameTag = tag ? `§7[${tag}§7] §f${p.name}` : p.name;
}

// ---------------------------------------------------------------- damage rules
/** Returns false when this player-vs-player damage should be undone (trusted friends). */
export function allowDamage(attacker, victim) {
  if (!attacker || attacker.typeId !== "minecraft:player" || victim.typeId !== "minecraft:player") return true;
  if (on("trust") && friends(attacker, victim) && !profile(attacker).clan) return false;
  const ca = profile(attacker).clan;
  if (ca && ca === profile(victim).clan) return false;
  return true;
}

// ---------------------------------------------------------------- deaths
export function onPlayerDeath(victim, killer) {
  const v = profile(victim);
  const isKill = killer && killer.typeId === "minecraft:player" && killer.id !== victim.id;
  if (isKill) {
    const k = profile(killer);
    const mace = (() => { try { return killer.getComponent("minecraft:equippable").getEquipment("Mainhand")?.typeId === "minecraft:mace"; } catch { return false; } })();
    onPlayerKill(killer, victim, mace);
    // betrayal
    if (on("trust") && v.trusts.includes(killer.id) && k.trusts.includes(victim.id)) {
      k.bounty += 300;
      all(`§4☠ ${killer.name} BETRAYED ${victim.name}! §cTraitor bounty: §6${k.bounty} ${COIN}`);
      k.trusts = k.trusts.filter((x) => x !== victim.id);
      v.trusts = v.trusts.filter((x) => x !== killer.id);
    }
    if (on("lifesteal") && !on("one_heart")) {
      if (k.hearts < 20) { k.hearts++; applyHearts(killer); tell(killer, `§c+1 ❤ §7You stole a heart from ${victim.name} (${k.hearts} hearts)`); }
      else { give(killer, ID.heart); tell(killer, "§cYou are at 20 hearts, so the stolen heart dropped as a Heart Crystal."); }
    }
    if (on("last_life") && k.lives === 1) { k.lives++; tell(killer, "§aYou won a life back! §7Lives: " + k.lives); lifeColor(killer); }
    if (on("orbital")) give(killer, ID.core);
  }
  v.deaths += isKill ? 0 : 1;
  if (on("lifesteal") && !on("one_heart") && isKill) {
    v.hearts--;
    if (v.hearts <= 0) eliminate(victim, "ran out of hearts");
  }
  if (on("last_life")) {
    v.lives--;
    if (v.lives <= 0) eliminate(victim, "lost their last life");
  }
  if (on("one_heart")) eliminate(victim, "fell in One Heart mode");
  if (on("gems") && v.energy > 0) { v.energy--; }
  if (on("glitch")) system.runTimeout(() => victim.isValid && rollGlitch(victim, "you died, so your glitch changed"), 40);
  // keep power items: remove dropped copies; they come back on respawn
  system.run(() => {
    try {
      for (const e of victim.dimension.getEntities({ location: victim.location, maxDistance: 6, type: "minecraft:item" })) {
        const s = e.getComponent("minecraft:item")?.itemStack;
        if (s && (isPowerItem(s.typeId) || s.typeId === ID.menu)) e.remove();
      }
    } catch {}
  });
}

export function eliminate(p, why) {
  const pr = profile(p);
  if (pr.elim) return;
  pr.elim = true;
  all(`§4☠ ${p.name} ${why} and is eliminated! §7A Revive Beacon can bring them back.`);
  titleAll("§4ELIMINATED", "§f" + p.name);
  for (const x of world.getAllPlayers()) sound(x, "mob.wither.spawn", 1, 0.5);
}

export function afterRespawn(p) {
  const pr = profile(p);
  if (pr.elim) {
    try { p.setGameMode(GameMode.Spectator); } catch {}
    title(p, "§4Eliminated", "§7Wait for a Revive Beacon");
    return;
  }
  setup(p);
  if (count(p, ID.menu) === 0) give(p, ID.menu);
}

export function revive(by, name) {
  const id = idByName(name);
  if (!id) return "Nobody called " + name + " has played here.";
  const pr = profile(id);
  if (!pr.elim) return name + " isn't eliminated.";
  pr.elim = false;
  pr.hearts = Math.max(pr.hearts, 3);
  pr.lives = Math.max(pr.lives, 1);
  const t = world.getAllPlayers().find((x) => x.id === id);
  if (t) {
    try { t.setGameMode(GameMode.Survival); } catch {}
    try { t.teleport(by.location, { dimension: by.dimension }); } catch {}
    setup(t);
    title(t, "§bREVIVED", "§7by " + by.name);
  }
  all(`§b✚ ${by.name} revived ${pr.name}!`);
  for (const x of world.getAllPlayers()) sound(x, "beacon.activate");
  return null;
}

/** Hearts → Heart Crystal items. */
export function withdraw(p, n = 1) {
  if (!on("lifesteal")) return "Lifesteal is off.";
  const pr = profile(p);
  if (pr.hearts - n < 1) return "You need to keep at least 1 heart.";
  pr.hearts -= n;
  applyHearts(p);
  give(p, new ItemStack(ID.heart, n));
  good(p, `Withdrew ${n} ❤ into Heart Crystals. You have ${pr.hearts} hearts.`);
  return null;
}
export function useHeart(p) {
  if (!on("lifesteal")) return bad(p, "Heart Crystals only work in Lifesteal mode."), false;
  const pr = profile(p);
  if (pr.hearts >= 20) return bad(p, "You already have 20 hearts."), false;
  pr.hearts++;
  applyHearts(p);
  title(p, "§c+1 ❤", `§7${pr.hearts} hearts`);
  sound(p, "random.levelup", 1.2);
  return true;
}

// ---------------------------------------------------------------- the 1-second tick
let tick = 0;
export function secondTick() {
  tick++;
  const players = world.getAllPlayers();
  const g = G();
  if (on("random") && tick % 60 === 0) {
    for (const p of players) if (!profile(p).elim) { const s = randomItem(); give(p, s); bar(p, "§d🎲 Random item: §f" + s.typeId.replace("minecraft:", "").replace(/_/g, " ")); }
  }
  if (on("mace") && tick % 90 === 0) for (const p of players) if (!profile(p).elim) give(p, new ItemStack("minecraft:wind_charge", 4));
  if (on("orbital") && tick % 600 === 0) {
    for (const p of players) if (!profile(p).elim) give(p, ID.core);
    all("§6☄ Everyone got an Orbital Core!");
  }
  if (on("bounty") && tick % 900 === 5) {
    const alive = players.filter((p) => !profile(p).elim);
    for (const p of alive) {
      const others = alive.filter((x) => x.id !== p.id && !friends(p, x));
      if (!others.length) continue;
      const t = pick(others);
      profile(p).target = t.id;
      title(p, "§cNew target", "§f" + t.name + " §6(150 " + COIN + ")");
    }
  }
  if (on("manhunt")) manhuntTick(players, g);
  if (tick % 10 === 0) for (const p of players) if (profile(p).elim && anyElimination()) { try { if (p.getGameMode() !== GameMode.Spectator) p.setGameMode(GameMode.Spectator); } catch {} }
}

function manhuntTick(players, g) {
  const runners = players.filter((p) => g.runners.includes(p.id));
  for (const p of players) {
    if (g.runners.includes(p.id) || !runners.length || quiet(p)) continue;
    let best, bd = 1e9;
    for (const r of runners) {
      if (r.dimension.id !== p.dimension.id) continue;
      const d = Math.hypot(r.location.x - p.location.x, r.location.z - p.location.z);
      if (d < bd) { bd = d; best = r; }
    }
    if (!best) { p.onScreenDisplay.setActionBar("§cRunner is in another dimension"); continue; }
    const want = Math.atan2(-(best.location.x - p.location.x), best.location.z - p.location.z) * 180 / Math.PI;
    let diff = ((want - p.getRotation().y) % 360 + 540) % 360 - 180;
    const arrows = ["⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉"];
    const a = arrows[Math.round(((diff + 360) % 360) / 45) % 8];
    p.onScreenDisplay.setActionBar(`§c${a} §f${best.name} §7${Math.round(bd)}m`);
  }
}
export function setRunner(name, state) {
  const id = idByName(name);
  if (!id) return "Nobody called " + name + " has played here.";
  const g = G();
  g.runners = g.runners.filter((x) => x !== id);
  if (state) g.runners.push(id);
  all(state ? `§c🏃 ${profile(id).name} is a runner! Hunters, track them.` : `§7${profile(id).name} is no longer a runner.`);
  return null;
}

export function onMobKill(p, mob) {
  const pr = profile(p);
  const hostile = mob.matches?.({ families: ["monster"] });
  if (!hostile) return;
  pr.mobKills++;
  if (Math.random() < 0.5) addCoins(p, 1);
  progress(p, "kill_mob");
}
export { refreshItems };
