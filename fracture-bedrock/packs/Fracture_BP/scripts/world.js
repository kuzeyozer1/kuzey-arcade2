// Land claims, clans, kits, homes/TPA, vein miner, timber and player heads.
import { ItemStack, system, world } from "@minecraft/server";
import { KITS } from "./data.js";
import { addCoins, pay, progress, unlock } from "./economy.js";
import { grant, randomItem } from "./items.js";
import { setBuildCheck } from "./powers.js";
import { clansData, claimsData, G, idByName, profile } from "./store.js";
import { all, bad, bar, COIN, fmtTime, give, good, isOp, locStr, now, parseLoc, particle, sound, tell, title } from "./util.js";

export const pluginOn = (id) => !G().pluginsOff.includes(id);
export function togglePlugin(id, state) {
  const g = G();
  const was = !g.pluginsOff.includes(id);
  const want = state ?? !was;
  g.pluginsOff = g.pluginsOff.filter((x) => x !== id);
  if (!want) g.pluginsOff.push(id);
  return want;
}

// ================================================================ claims
export const FREE_CHUNKS = 9;
export const CHUNK_PRICE = 300;
const dimName = (d) => d.id.replace("minecraft:", "");
export function chunkKey(dim, loc) {
  return `${dimName(dim)}|${Math.floor(loc.x) >> 4}|${Math.floor(loc.z) >> 4}`;
}
export function claimAt(dim, loc) {
  return claimsData()[chunkKey(dim, loc)];
}
export function ownedCount(id) {
  return Object.values(claimsData()).filter((c) => c.owner === id).length;
}
export function claimLimit(p) {
  return FREE_CHUNKS + profile(p).extraClaims;
}
function nearSpawn(dim, loc) {
  const s = G().spawn;
  if (!s) return false;
  const sp = parseLoc(s);
  return sp.dimension.id === dim.id && Math.abs((Math.floor(loc.x) >> 4) - (Math.floor(sp.x) >> 4)) <= 1 && Math.abs((Math.floor(loc.z) >> 4) - (Math.floor(sp.z) >> 4)) <= 1;
}
/** Can this player build/break/open here? */
export function allowed(p, dim, loc) {
  if (!pluginOn("claims")) return true;
  if (isOp(p) && p.isSneaking) return true;
  if (nearSpawn(dim, loc) && !isOp(p)) return false;
  const c = claimAt(dim, loc);
  if (!c || c.owner === p.id || c.trusted.includes(p.id)) return true;
  const mine = profile(p).clan;
  return !!mine && mine === profile(c.owner).clan;
}
export function claim(p, loc = p.location, dim = p.dimension) {
  if (!pluginOn("claims")) return "Land Claims is turned off.";
  const key = chunkKey(dim, loc);
  const c = claimsData()[key];
  if (c) return c.owner === p.id ? "You already own this chunk." : "This chunk belongs to " + c.ownerName + ".";
  if (nearSpawn(dim, loc)) return "You can't claim next to spawn.";
  if (ownedCount(p.id) >= claimLimit(p)) return `You own ${claimLimit(p)} chunks, your limit. Buy more in the shop (${CHUNK_PRICE} ${COIN}).`;
  claimsData()[key] = { owner: p.id, ownerName: p.name, since: now(), trusted: [] };
  if (ownedCount(p.id) >= 9) unlock(p, "landlord");
  good(p, `Chunk claimed! (${ownedCount(p.id)}/${claimLimit(p)})`);
  sound(p, "random.levelup", 1.5);
  showBorder(p, key);
  return null;
}
export function unclaim(p, loc = p.location, dim = p.dimension) {
  const key = chunkKey(dim, loc);
  const c = claimsData()[key];
  if (!c) return "This chunk isn't claimed.";
  if (c.owner !== p.id && !isOp(p)) return "This isn't your chunk.";
  delete claimsData()[key];
  good(p, "Chunk unclaimed.");
  return null;
}
export function unclaimAll(p) {
  const d = claimsData();
  let n = 0;
  for (const k of Object.keys(d)) if (d[k].owner === p.id) { delete d[k]; n++; }
  return n;
}
export function trustClaims(p, name, state) {
  const id = idByName(name);
  if (!id) return "Nobody called " + name + " has played here.";
  for (const c of Object.values(claimsData())) if (c.owner === p.id) {
    c.trusted = c.trusted.filter((x) => x !== id);
    if (state) c.trusted.push(id);
  }
  good(p, state ? `${name} can now build in your land.` : `${name} can't build in your land any more.`);
  return null;
}
export function showBorder(p, key = chunkKey(p.dimension, p.location)) {
  const [, cx, cz] = key.split("|").map(Number);
  const y = p.location.y + 1;
  let n = 0;
  const run = system.runInterval(() => {
    if (!p.isValid || n++ > 10) return system.clearRun(run);
    for (let i = 0; i <= 16; i += 2) {
      for (const [x, z] of [[cx * 16 + i, cz * 16], [cx * 16 + i, cz * 16 + 16], [cx * 16, cz * 16 + i], [cx * 16 + 16, cz * 16 + i]]) particle(p.dimension, "minecraft:villager_happy", { x, y, z });
    }
  }, 20);
}
/** Text map of nearby chunks for the menu (north is up). */
export function claimMap(p) {
  const cx = Math.floor(p.location.x) >> 4, cz = Math.floor(p.location.z) >> 4;
  const d = claimsData();
  const rows = [];
  for (let z = cz - 3; z <= cz + 3; z++) {
    let row = "";
    for (let x = cx - 4; x <= cx + 4; x++) {
      const c = d[`${dimName(p.dimension)}|${x}|${z}`];
      const me = x === cx && z === cz;
      const ch = me ? "◆" : "■";
      row += (c ? (c.owner === p.id ? "§a" : c.trusted.includes(p.id) ? "§b" : "§c") : "§8") + ch;
    }
    rows.push(row);
  }
  return rows.join("\n") + "\n§a■ yours §b■ trusted §c■ others §8■ free §f◆ you";
}

function registerClaims() {
  setBuildCheck((p, loc) => allowed(p, p.dimension, loc));
  world.beforeEvents.playerBreakBlock.subscribe((ev) => {
    if (!allowed(ev.player, ev.block.dimension, ev.block.location)) {
      ev.cancel = true;
      const p = ev.player;
      system.run(() => bar(p, "§cThis land is protected."));
    }
  });
  world.beforeEvents.playerInteractWithBlock.subscribe((ev) => {
    if (!ev.isFirstEvent) return;
    if (!allowed(ev.player, ev.block.dimension, ev.block.location)) {
      ev.cancel = true;
      const p = ev.player;
      system.run(() => bar(p, "§cThis land is protected."));
    }
  });
  world.beforeEvents.playerInteractWithEntity.subscribe((ev) => {
    const t = ev.target;
    if (t.typeId === "minecraft:player") return;
    if (!allowed(ev.player, t.dimension, t.location)) ev.cancel = true;
  });
  world.beforeEvents.explosion.subscribe((ev) => {
    if (!pluginOn("claims")) return;
    const d = claimsData();
    const dim = ev.dimension;
    const keep = ev.getImpactedBlocks().filter((b) => !d[chunkKey(dim, b.location)] && !nearSpawn(dim, b.location));
    ev.setImpactedBlocks(keep);
  });
  // "Entering X's land" messages
  const last = new Map();
  system.runInterval(() => {
    if (!pluginOn("claims")) return;
    for (const p of world.getAllPlayers()) {
      const c = claimAt(p.dimension, p.location);
      const who = c ? c.ownerName : "";
      if (last.get(p.id) !== who) {
        if (last.has(p.id)) bar(p, c ? (c.owner === p.id ? "§aYour land" : `§eEntering §f${c.ownerName}§e's land`) : "§7Wilderness");
        last.set(p.id, who);
      }
    }
  }, 10);
}

// ================================================================ clans
const COLORS = ["§c", "§6", "§e", "§a", "§2", "§b", "§3", "§9", "§d", "§5", "§f", "§7"];
export function myClan(p) {
  const n = profile(p).clan;
  return n ? clansData()[n] : undefined;
}
export function refreshTag(p) {
  const pr = profile(p);
  const c = pr.clan ? clansData()[pr.clan] : undefined;
  pr.clanTag = c ? c.color + c.tag : "";
  p.nameTag = c ? `§7[${c.color}${c.tag}§7] §f${p.name}` : p.name;
}
export function clanCreate(p, name, tag) {
  if (!pluginOn("clans")) return "Clans are turned off.";
  name = String(name || "").trim(); tag = String(tag || "").trim().toUpperCase();
  if (profile(p).clan) return "Leave your clan first.";
  if (!/^[A-Za-z0-9 _-]{3,16}$/.test(name)) return "Clan names are 3-16 letters or numbers.";
  if (!/^[A-Z0-9]{2,5}$/.test(tag)) return "Tags are 2-5 letters or numbers.";
  const d = clansData();
  if (Object.keys(d).some((k) => k.toLowerCase() === name.toLowerCase())) return "That name is taken.";
  if (Object.values(d).some((c) => c.tag === tag)) return "That tag is taken.";
  if (!pay(p, 250)) return `Making a clan costs 250 ${COIN}.`;
  d[name] = { name, tag, color: COLORS[Math.floor(Math.random() * COLORS.length)], leader: p.id, members: [p.id], invites: [], bank: 0, created: now() };
  profile(p).clan = name;
  refreshTag(p);
  unlock(p, "clan");
  all(`§b${p.name} founded the clan §f${name} §7[${tag}]`);
  return null;
}
export function clanInvite(p, name) {
  const c = myClan(p);
  if (!c) return "You're not in a clan.";
  if (c.leader !== p.id) return "Only the leader can invite.";
  if (c.members.length >= 10) return "Clans can have 10 members.";
  const id = idByName(name);
  if (!id) return "Nobody called " + name + " has played here.";
  if (!c.invites.includes(id)) c.invites.push(id);
  const t = world.getAllPlayers().find((x) => x.id === id);
  if (t) tell(t, `§b${p.name} invited you to the clan ${c.name}. Open the menu > Clans to join.`);
  good(p, "Invited " + name + ".");
  return null;
}
export function clanJoin(p, name) {
  if (profile(p).clan) return "Leave your clan first.";
  const c = clansData()[name];
  if (!c || !c.invites.includes(p.id)) return "You don't have an invite to " + name + ".";
  if (c.members.length >= 10) return "That clan is full.";
  c.invites = c.invites.filter((x) => x !== p.id);
  c.members.push(p.id);
  profile(p).clan = c.name;
  refreshTag(p);
  unlock(p, "clan");
  clanSay(c, `§a${p.name} joined the clan!`);
  return null;
}
export function clanLeave(p) {
  const c = myClan(p);
  if (!c) return "You're not in a clan.";
  if (c.leader === p.id) return clanDisband(p);
  c.members = c.members.filter((x) => x !== p.id);
  profile(p).clan = "";
  refreshTag(p);
  clanSay(c, `§c${p.name} left the clan.`);
  good(p, "You left " + c.name + ".");
  return null;
}
export function clanKick(p, name) {
  const c = myClan(p);
  if (!c || c.leader !== p.id) return "Only the leader can kick.";
  const id = idByName(name);
  if (!id || !c.members.includes(id) || id === p.id) return name + " isn't in your clan.";
  c.members = c.members.filter((x) => x !== id);
  profile(id).clan = "";
  const t = world.getAllPlayers().find((x) => x.id === id);
  if (t) { refreshTag(t); tell(t, "§cYou were kicked from " + c.name + "."); }
  clanSay(c, `§c${name} was kicked.`);
  return null;
}
export function clanDisband(p) {
  const c = myClan(p);
  if (!c || c.leader !== p.id) return "Only the leader can disband.";
  for (const id of c.members) {
    profile(id).clan = "";
    const t = world.getAllPlayers().find((x) => x.id === id);
    if (t) refreshTag(t);
  }
  if (c.bank > 0) addCoins(p, c.bank, "clan bank returned");
  delete clansData()[c.name];
  all(`§7The clan ${c.name} was disbanded.`);
  return null;
}
export function clanBank(p, n) {
  const c = myClan(p);
  if (!c) return "You're not in a clan.";
  n = Math.floor(n);
  if (n > 0) { if (!pay(p, n)) return "You don't have " + n + " " + COIN + "."; c.bank += n; clanSay(c, `§6${p.name} put ${n} ${COIN} in the clan bank (${c.bank}).`); }
  else if (n < 0) {
    if (c.leader !== p.id) return "Only the leader can take from the bank.";
    if (c.bank < -n) return "The bank only has " + c.bank + " " + COIN + ".";
    c.bank += n; addCoins(p, -n, "from the clan bank");
  }
  return null;
}
export function clanSay(c, msg) {
  for (const p of world.getAllPlayers()) if (c.members.includes(p.id)) p.sendMessage(`§7[${c.color}${c.tag}§7] §r${msg}`);
}

// ================================================================ kits
// Kit rules: ops switch them in Admin → Kit rules. Missing = on.
export const kitsForEveryone = () => G().kitsEveryone !== false;
export const kitsReplace = () => G().kitsReplace !== false;
export function kitWait(p, kit) {
  if (isOp(p)) return 0; // operators never wait for kits
  if (kit.cd < 0) return profile(p).kitUsed[kit.id] ? Infinity : 0;
  return Math.max(0, (profile(p).kitUsed[kit.id] ?? 0) + kit.cd * 60000 - now());
}
export function claimKit(p, id) {
  if (!pluginOn("kits")) return "Kits are turned off.";
  const kit = KITS.find((k) => k.id === id);
  if (!kit) return "There's no kit called " + id + ".";
  if (!kitsForEveryone() && !isOp(p)) return "Kits are only for operators on this server.";
  const w = kitWait(p, kit);
  if (w === Infinity) return "You can only get the " + kit.name + " kit once.";
  if (w > 0) return kit.name + " kit is ready in " + fmtTime(w) + ".";
  profile(p).kitUsed[kit.id] = now();
  if (kitsReplace()) clearAll(p); // the kit replaces the whole inventory (the ender chest stays)
  if (kit.random) for (let i = 0; i < kit.random; i++) give(p, randomItem());
  else grant(p, kit.items);
  equipArmor(p);
  progress(p, "kit");
  good(p, "Got the " + kit.name + " kit!");
  sound(p, "random.pop");
  return null;
}
function clearAll(p) {
  const c = p.getComponent("minecraft:inventory").container;
  for (let i = 0; i < c.size; i++) c.setItem(i, undefined);
  const eq = p.getComponent("minecraft:equippable");
  for (const s of ["Head", "Chest", "Legs", "Feet", "Offhand"]) try { eq.setEquipment(s, undefined); } catch {}
}
function equipArmor(p) {
  const slots = { helmet: "Head", chestplate: "Chest", leggings: "Legs", boots: "Feet" };
  const eq = p.getComponent("minecraft:equippable");
  const c = p.getComponent("minecraft:inventory").container;
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (!s) continue;
    const part = Object.keys(slots).find((k) => s.typeId.endsWith("_" + k) || s.typeId === "minecraft:turtle_helmet" && k === "helmet");
    if (!part) continue;
    try { if (!eq.getEquipment(slots[part])) { eq.setEquipment(slots[part], s); c.setItem(i, undefined); } } catch {}
  }
}

// ================================================================ homes & tpa
const MAX_HOMES = 3;
const tpa = new Map(); // target id -> { from, until }
export function setHome(p, name = "home") {
  if (!pluginOn("homes")) return "Homes are turned off.";
  name = String(name || "home").toLowerCase().slice(0, 16);
  const h = profile(p).homes;
  if (!h[name] && Object.keys(h).length >= MAX_HOMES) return `You can have ${MAX_HOMES} homes. Delete one first.`;
  h[name] = locStr(p.location, p.dimension.id);
  good(p, `Home "${name}" set.`);
  return null;
}
export function delHome(p, name) {
  const h = profile(p).homes;
  if (!h[name]) return "No home called " + name + ".";
  delete h[name];
  good(p, `Home "${name}" deleted.`);
  return null;
}
export function goHome(p, name = "home") {
  if (!pluginOn("homes")) return "Homes are turned off.";
  const h = profile(p).homes;
  const k = h[name] ? name : Object.keys(h)[0];
  if (!k) return "You have no homes. Set one in the menu.";
  warmup(p, parseLoc(h[k]), `home "${k}"`);
  return null;
}
export function goSpawn(p) {
  const s = G().spawn;
  if (s) warmup(p, parseLoc(s), "spawn");
  else { const sp = world.getDefaultSpawnLocation(); warmup(p, { dimension: world.getDimension("overworld"), x: sp.x + 0.5, y: sp.y > 300 ? 100 : sp.y, z: sp.z + 0.5 }, "spawn"); }
  return null;
}
export function setSpawn(p) {
  G().spawn = locStr(p.location, p.dimension.id);
  good(p, "Spawn set here. The 3x3 chunks around it are protected.");
  return null;
}
function warmup(p, to, what) {
  const start = { ...p.location };
  tell(p, `§7Teleporting to ${what} in 3 seconds. Don't move!`);
  let n = 3;
  const run = system.runInterval(() => {
    if (!p.isValid) return system.clearRun(run);
    if (Math.hypot(p.location.x - start.x, p.location.z - start.z) > 0.6) { system.clearRun(run); return bad(p, "Teleport cancelled: you moved."); }
    if (--n > 0) return bar(p, "§eTeleporting in " + n + "...");
    system.clearRun(run);
    try { p.teleport({ x: to.x, y: to.y, z: to.z }, { dimension: to.dimension }); sound(p, "mob.endermen.portal"); } catch (e) { bad(p, "Teleport failed."); }
  }, 20);
}
export function tpaAsk(p, name) {
  if (!pluginOn("homes")) return "TPA is turned off.";
  const t = world.getAllPlayers().find((x) => x.name.toLowerCase() === String(name).toLowerCase());
  if (!t || t.id === p.id) return "That player isn't online.";
  tpa.set(t.id, { from: p.id, until: now() + 60000 });
  tell(t, `§e${p.name} wants to teleport to you. Open the menu > Homes to accept (60s).`);
  good(p, "Request sent to " + t.name + ".");
  return null;
}
export function tpaPending(p) {
  const r = tpa.get(p.id);
  if (!r || r.until < now()) return undefined;
  return world.getAllPlayers().find((x) => x.id === r.from);
}
export function tpaAnswer(p, yes) {
  const from = tpaPending(p);
  tpa.delete(p.id);
  if (!from) return "No teleport request.";
  if (!yes) { tell(from, "§c" + p.name + " said no."); return null; }
  tell(from, "§a" + p.name + " accepted!");
  warmup(from, { dimension: p.dimension, ...p.location }, p.name);
  return null;
}

// ================================================================ vein miner, timber, heads
let busy = false;
const ORES = /_ore$|ancient_debris|^minecraft:quartz_ore/;
const LOGS = /_log$|_stem$/;
function breakConnected(p, start, test, max, quest) {
  busy = true;
  const dim = p.dimension;
  const seen = new Set();
  const queue = [start];
  let n = 0;
  while (queue.length && n < max) {
    const l = queue.shift();
    for (let dx = -1; dx <= 1; dx++) for (let dy = -1; dy <= 1; dy++) for (let dz = -1; dz <= 1; dz++) {
      const q = { x: l.x + dx, y: l.y + dy, z: l.z + dz };
      const k = q.x + "," + q.y + "," + q.z;
      if (seen.has(k)) continue;
      seen.add(k);
      let b;
      try { b = dim.getBlock(q); } catch { continue; }
      if (!b || !test(b.typeId) || !allowed(p, dim, q)) continue;
      try { dim.runCommand(`setblock ${q.x} ${q.y} ${q.z} air destroy`); n++; queue.push(q); } catch {}
      if (n >= max) break;
    }
  }
  busy = false;
  if (n) progress(p, quest, n);
  return n;
}
function registerGameplay() {
  world.afterEvents.playerBreakBlock.subscribe((ev) => {
    const p = ev.player;
    profile(p).mined++;
    progress(p, "mine");
    if (busy) return;
    const id = ev.brokenBlockPermutation.type.id;
    const tool = ev.itemStackBeforeBreak?.typeId ?? "";
    if (pluginOn("vein") && p.isSneaking && ORES.test(id) && tool.endsWith("_pickaxe")) {
      const n = breakConnected(p, ev.block.location, (t) => t === id || t === id.replace("deepslate_", "") || t === "minecraft:deepslate_" + id.replace("minecraft:", ""), 64, "vein");
      if (n) bar(p, `§b⛏ Vein Miner: ${n + 1} ores`);
    } else if (pluginOn("timber") && !p.isSneaking && LOGS.test(id) && tool.endsWith("_axe")) {
      const up = ev.block.dimension.getBlock({ ...ev.block.location, y: ev.block.location.y + 1 });
      if (up && LOGS.test(up.typeId)) {
        const n = breakConnected(p, ev.block.location, (t) => LOGS.test(t), 160, "timber");
        if (n) bar(p, `§a🪓 Timber: ${n + 1} logs`);
      }
    }
  });
}
export function dropHead(victim, killer) {
  if (!pluginOn("heads")) return;
  try {
    const s = new ItemStack("minecraft:player_head", 1);
    s.nameTag = `§e${victim.name}'s Head`;
    s.setLore([`§7Taken by ${killer.name}`, `§8${new Date().toISOString().slice(0, 10)}`]);
    victim.dimension.spawnItem(s, victim.location);
  } catch {}
}

export function registerWorld() {
  registerClaims();
  registerGameplay();
}

