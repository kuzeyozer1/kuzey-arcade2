// Auction house, crates, legendary weapons and orbital strikes.
import { EnchantmentTypes, EntityDamageCause, ItemStack, system, world } from "@minecraft/server";
import { CRATES, WEAPONS } from "./data.js";
import { addCoins, pay, progress, unlock } from "./economy.js";
import { grant, ID, isPowerItem } from "./items.js";
import { effect, foes, hurt, knock, away, blink } from "./powers.js";
import { allowed, pluginOn } from "./world.js";
import { auctionsData, G, profile } from "./store.js";
import { add, all, bad, bar, COIN, count, fmtTime, give, good, held, now, particle, pick, scale, setHeld, sound, soundAt, take, tell, title } from "./util.js";

// ================================================================ auction house
const AH_DAYS = 3;
export const AH_MAX = 6;
export function pack(s) {
  const o = { id: s.typeId, n: s.amount };
  if (s.nameTag) o.name = s.nameTag;
  const lore = s.getLore();
  if (lore?.length) o.lore = lore;
  try { const e = s.getComponent("minecraft:enchantable")?.getEnchantments(); if (e?.length) o.ench = e.map((x) => [x.type.id, x.level]); } catch {}
  try { const d = s.getComponent("minecraft:durability"); if (d?.damage) o.dmg = d.damage; } catch {}
  return o;
}
export function unpack(o) {
  const s = new ItemStack(o.id, o.n);
  if (o.name) s.nameTag = o.name;
  if (o.lore) s.setLore(o.lore);
  if (o.ench) { const c = s.getComponent("minecraft:enchantable"); for (const [id, lvl] of o.ench) try { c.addEnchantment({ type: EnchantmentTypes.get(id), level: lvl }); } catch {} }
  if (o.dmg) try { s.getComponent("minecraft:durability").damage = o.dmg; } catch {}
  return s;
}
export function ahSell(p, price) {
  if (!pluginOn("auction")) return "The Auction House is turned off.";
  price = Math.floor(price);
  if (!(price >= 1 && price <= 1000000)) return "Pick a price from 1 to 1,000,000.";
  const s = held(p);
  if (!s) return "Hold the item you want to sell.";
  if (isPowerItem(s.typeId) || s.typeId === ID.menu || WEAPONS[s.typeId.replace("fracture:", "")]) return "You can't sell that item.";
  const ah = auctionsData();
  if (ah.list.filter((l) => l.seller === p.id).length >= AH_MAX) return `You can have ${AH_MAX} listings at once.`;
  const id = G().aSeq++;
  ah.list.push({ id, seller: p.id, sellerName: p.name, item: pack(s), price, time: now() });
  setHeld(p, undefined);
  unlock(p, "merchant");
  all(`§a${p.name} is selling §f${s.amount}x ${s.nameTag ?? s.typeId.replace(/^\w+:/, "").replace(/_/g, " ")} §afor §6${price} ${COIN}§a on the Auction House.`);
  return null;
}
export function ahBuy(p, id) {
  const ah = auctionsData();
  const l = ah.list.find((x) => x.id === id);
  if (!l) return "That listing is gone.";
  if (l.seller === p.id) return "That's your own listing. Cancel it instead.";
  if (!pay(p, l.price)) return `You need ${l.price} ${COIN}.`;
  ah.list = ah.list.filter((x) => x.id !== id);
  give(p, unpack(l.item));
  const tax = Math.floor(l.price * 0.05);
  addCoins(l.seller, l.price - tax);
  const seller = world.getAllPlayers().find((x) => x.id === l.seller);
  if (seller) tell(seller, `§a${p.name} bought your item for ${l.price} ${COIN} (you got ${l.price - tax} after 5% tax).`);
  good(p, "Bought it!");
  sound(p, "random.orb");
  return null;
}
export function ahCancel(p, id) {
  const ah = auctionsData();
  const l = ah.list.find((x) => x.id === id);
  if (!l || l.seller !== p.id) return "That isn't your listing.";
  ah.list = ah.list.filter((x) => x.id !== id);
  give(p, unpack(l.item));
  good(p, "Listing cancelled. The item is back.");
  return null;
}
export function ahExpire() {
  const ah = auctionsData();
  const old = ah.list.filter((l) => now() - l.time > AH_DAYS * 86400000);
  if (!old.length) return;
  ah.list = ah.list.filter((l) => !old.includes(l));
  for (const l of old) profile(l.seller).mail.push(l.item);
}
export function deliverMail(p) {
  const pr = profile(p);
  if (!pr.mail.length) return;
  for (const o of pr.mail) give(p, unpack(o));
  tell(p, `§eYou got ${pr.mail.length} item(s) back from expired auctions.`);
  pr.mail = [];
}

// ================================================================ crates
const FREE_KEY_MS = 20 * 3600000;
export function freeKeyWait(p) {
  return Math.max(0, profile(p).lastKey + FREE_KEY_MS - now());
}
export function freeKey(p) {
  const w = freeKeyWait(p);
  if (w > 0) return "Your free key is ready in " + fmtTime(w) + ".";
  const pr = profile(p);
  pr.lastKey = now();
  pr.keys.common++;
  good(p, "Free Common key added!");
  return null;
}
const spinning = new Set();
function roll(c) {
  const total = c.prizes.reduce((a, x) => a + x[1], 0);
  let n = Math.random() * total;
  for (const x of c.prizes) { n -= x[1]; if (n < 0) return x; }
  return c.prizes[0];
}
/** Opens a crate with a key, or buys one if buy is true. Shows a spinning reel on screen. */
export function openCrate(p, id, buy) {
  if (!pluginOn("crates")) return "Crates are turned off.";
  const c = CRATES[id];
  if (!c) return "No crate called " + id + ".";
  if (spinning.has(p.id)) return "Wait for the spin to finish.";
  const pr = profile(p);
  if (buy) { if (!pay(p, c.price)) return `A ${c.name} costs ${c.price} ${COIN}.`; }
  else if (pr.keys[id] > 0) pr.keys[id]--;
  else if (count(p, ID.key) > 0 && id === "common") take(p, ID.key, 1);
  else return `You have no ${c.name} key.`;
  const win = roll(c);
  spinning.add(p.id);
  progress(p, "crate");
  let step = 0;
  const steps = 22;
  const spin = () => {
    if (!p.isValid) { spinning.delete(p.id); return; }
    if (step < steps) {
      const show = step === steps - 1 ? win : pick(c.prizes);
      const prev = pick(c.prizes), next = pick(c.prizes);
      p.onScreenDisplay.setTitle(`${c.color}${c.name}`, { subtitle: `§8${prev[0]}  §f§l» ${show[5] ? "§d" : "§e"}${show[0]} §r§f«  §8${next[0]}`, fadeInDuration: 0, stayDuration: 40, fadeOutDuration: 0 });
      sound(p, "random.click", 0.8 + step / steps);
      step++;
      system.runTimeout(spin, 2 + Math.floor(step * step / 40));
      return;
    }
    spinning.delete(p.id);
    const [name, , items, coins, key, epic] = win;
    if (items) grant(p, items);
    if (coins) addCoins(p, coins);
    if (key) pr.keys[key]++;
    title(p, epic ? "§d§lEPIC!" : "§aYou won", (epic ? "§d" : "§f") + name);
    sound(p, epic ? "random.totem" : "random.levelup");
    if (epic) { all(`§d✦ ${p.name} won §f${name} §dfrom a ${c.name}!`); unlock(p, "lucky"); }
  };
  spin();
  return null;
}

// ================================================================ legendary weapons
const wid = (s) => s?.typeId?.startsWith("fracture:") && WEAPONS[s.typeId.slice(9)] ? s.typeId.slice(9) : undefined;
const wcd = new Map();
export function forge(p, id) {
  if (!pluginOn("legendary")) return "Legendary weapons are turned off.";
  const w = WEAPONS[id];
  if (!w) return "No weapon called " + id + ".";
  const g = G();
  if (g.legendary[id]) return `${w.name} was already forged by ${g.legendary[id]}. Only one exists.`;
  for (const [item, n] of w.cost) if (count(p, "minecraft:" + item) < n) return `You need ${n}x ${item.replace(/_/g, " ")}.`;
  for (const [item, n] of w.cost) take(p, "minecraft:" + item, n);
  const s = new ItemStack("fracture:" + id, 1);
  s.setLore([`§7${w.ability}: ${w.desc}`, `§7On hit: ${w.hit}`, `§7While held: ${w.passive}`, "§8Only one exists on this server."]);
  try { s.getComponent("minecraft:enchantable").addEnchantment({ type: EnchantmentTypes.get("sharpness"), level: 5 }); } catch {}
  give(p, s);
  g.legendary[id] = p.name;
  unlock(p, "legend");
  all(`§6⚔ ${p.name} forged the legendary ${w.color}${w.name}§6!`);
  for (const x of world.getAllPlayers()) { title(x, w.color + w.name, "§7was forged by " + p.name); sound(x, "mob.enderdragon.growl", 1, 0.6); }
  return null;
}
export function freeWeapon(id) {
  if (!G().legendary[id]) return WEAPONS[id] ? WEAPONS[id].name + " isn't forged yet." : "No such weapon.";
  delete G().legendary[id];
  return null;
}
export function weaponUse(p, stack) {
  const id = wid(stack);
  if (!id) return false;
  const w = WEAPONS[id];
  if (id === "tidecaller" && !p.isSneaking) return true;
  const left = (wcd.get(p.id + id) ?? 0) - now();
  if (left > 0) { bar(p, `§c${w.ability} §7ready in §f${Math.ceil(left / 1000)}s`); return true; }
  wcd.set(p.id + id, now() + w.cd * 1000);
  bar(p, w.color + "⚔ " + w.ability);
  const dim = p.dimension;
  if (id === "stormcaller") {
    let at;
    try { const h = p.getBlockFromViewDirection({ maxDistance: 40 }); if (h) at = h.block.location; } catch {}
    at ??= add(p.location, scale(p.getViewDirection(), 20));
    for (let i = 0; i < 4; i++) system.runTimeout(() => { const l = { x: at.x + Math.random() * 6 - 3, y: at.y + 1, z: at.z + Math.random() * 6 - 3 }; try { dim.spawnEntity("minecraft:lightning_bolt", l); } catch {} for (const e of foes(p, 3, l)) hurt(p, e, 6); }, i * 6);
  } else if (id === "frostbite") {
    for (const e of foes(p, 7)) { hurt(p, e, 6); effect(e, "slowness", 5, 3); }
    for (let i = 0; i < 24; i++) { const a = i / 24 * Math.PI * 2; particle(dim, "minecraft:snowflake_particle", { x: p.location.x + Math.cos(a) * 4, y: p.location.y + 1, z: p.location.z + Math.sin(a) * 4 }); }
    sound(p, "random.glass", 0.6);
  } else if (id === "voidreaver") {
    blink(p, 14);
  } else if (id === "sunforge") {
    for (const e of foes(p, 6)) { knock(e, away(p.location, e), 1.2, 1.1); e.setOnFire(6, true); hurt(p, e, 7); }
    particle(dim, "minecraft:huge_explosion_emitter", p.location);
    soundAt(dim, p.location, "random.explode");
  } else if (id === "tidecaller") {
    const v = p.getViewDirection();
    knock(p, { x: v.x, z: v.z }, 3, 0.4);
    system.runTimeout(() => { for (const e of foes(p, 4)) { knock(e, away(p.location, e), 2.5, 0.6); hurt(p, e, 6); } particle(dim, "minecraft:water_evaporation_bucket_emitter", p.location); }, 8);
    sound(p, "item.trident.riptide_3");
  } else if (id === "shadowfang") {
    effect(p, "invisibility", 6); effect(p, "speed", 6, 2);
    shadowReady.add(p.id);
    sound(p, "mob.endermen.portal", 0.5);
  }
  return true;
}
const shadowReady = new Set();
export function weaponHit(p, target) {
  const id = wid(held(p));
  if (!id) return;
  if (id === "stormcaller" && Math.random() < 0.2) { try { target.dimension.spawnEntity("minecraft:lightning_bolt", target.location); } catch {} }
  else if (id === "frostbite") effect(target, "slowness", 2, 2);
  else if (id === "voidreaver") { const h = p.getComponent("minecraft:health"); h?.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + 2)); }
  else if (id === "sunforge") target.setOnFire(4, true);
  else if (id === "tidecaller" && (p.isInWater || p.dimension.getWeather?.() !== "Clear")) hurt(p, target, 3);
  else if (id === "shadowfang") { effect(target, "blindness", 2); if (shadowReady.delete(p.id)) { hurt(p, target, 6); p.removeEffect("invisibility"); } }
}
export function weaponPassives() {
  for (const p of world.getAllPlayers()) {
    const id = wid(held(p));
    if (!id) continue;
    if (id === "stormcaller") effect(p, "speed", 3);
    else if (id === "frostbite") effect(p, "resistance", 3);
    else if (id === "voidreaver") effect(p, "night_vision", 12);
    else if (id === "sunforge") effect(p, "fire_resistance", 3);
    else if (id === "tidecaller") { effect(p, "water_breathing", 3); effect(p, "conduit_power", 3); }
    else if (id === "shadowfang") { const t = world.getTimeOfDay(); if (t > 13000 && t < 23000) effect(p, "speed", 3); }
  }
}

// ================================================================ orbital strike
export function orbitalStrike(p) {
  let hit;
  try { hit = p.getBlockFromViewDirection({ maxDistance: 120 }); } catch {}
  if (!hit) return bad(p, "Look at a block (up to 120 blocks away)."), false;
  const c = hit.block.location;
  if (!allowed(p, p.dimension, c)) return bad(p, "That land is protected."), false;
  const dim = p.dimension;
  all(`§6☄ ${p.name} called an orbital strike!`);
  progress(p, "strike");
  for (let y = 0; y < 30; y += 2) particle(dim, "minecraft:endrod", { x: c.x + 0.5, y: c.y + 1 + y, z: c.z + 0.5 });
  soundAt(dim, c, "beacon.activate");
  let beam = 0;
  const run = system.runInterval(() => {
    if (beam++ > 6) return system.clearRun(run);
    for (let y = 0; y < 40; y += 2) particle(dim, "minecraft:endrod", { x: c.x + 0.5, y: c.y + 1 + y, z: c.z + 0.5 });
  }, 5);
  system.runTimeout(() => {
    const rings = [[0, 1], [3, 8], [6, 14], [9, 20]];
    for (const [r, n] of rings) for (let i = 0; i < n; i++) {
      const a = (i / n) * Math.PI * 2;
      const l = { x: c.x + 0.5 + Math.cos(a) * r, y: c.y + 30, z: c.z + 0.5 + Math.sin(a) * r };
      try { dim.spawnEntity("minecraft:tnt", l); } catch {}
    }
    soundAt(dim, c, "ambient.weather.thunder");
  }, 30);
  return true;
}

