// Coins, shop, daily rewards, quests, achievements, bounties and leaderboards.
import { world } from "@minecraft/server";
import { ACHIEVEMENTS, DAILY, QUESTS, SHOP } from "./data.js";
import { grant, ID } from "./items.js";
import { G, idByName, profile, profiles } from "./store.js";
import { all, bad, COIN, fmtTime, give, good, now, sound, tell, title } from "./util.js";

export function coins(p) {
  return profile(p).coins;
}
/** Adds (or with a negative amount, takes) coins. Works for offline players by id. */
export function addCoins(p, n, why) {
  const pr = profile(p);
  pr.coins = Math.max(0, pr.coins + n);
  if (typeof p !== "string" && why) tell(p, (n >= 0 ? "§6+" : "§c") + n + " " + COIN + " §7" + why);
  if (typeof p !== "string") checkAchievements(p);
  return pr.coins;
}
export function pay(p, n) {
  const pr = profile(p);
  if (pr.coins < n) return false;
  pr.coins -= n;
  return true;
}
export function send(from, toName, n) {
  n = Math.floor(n);
  if (!(n > 0)) return "Pay at least 1 coin.";
  const id = idByName(toName);
  if (!id) return "Nobody called " + toName + " has played here.";
  if (id === from.id) return "You can't pay yourself.";
  if (!pay(from, n)) return "You don't have " + n + " " + COIN + ".";
  addCoins(id, n);
  const to = world.getAllPlayers().find((x) => x.id === id);
  if (to) tell(to, `§a${from.name} sent you §6${n} ${COIN}§a.`);
  good(from, `Sent ${n} ${COIN} to ${toName}.`);
  return null;
}

// ---------------------------------------------------------------- shop
export function buy(p, id, times = 1) {
  const s = SHOP.find((x) => x.id === id);
  if (!s) return "That item isn't in the shop.";
  const cost = s.price * times;
  if (!pay(p, cost)) return `You need ${cost} ${COIN}. You have ${coins(p)}.`;
  for (let i = 0; i < times; i++) {
    if (s.claim) profile(p).extraClaims++;
    else grant(p, s.give);
  }
  progress(p, "shop", times);
  good(p, `Bought ${s.name}${times > 1 ? " x" + times : ""} for ${cost} ${COIN}.`);
  sound(p, "random.orb");
  return null;
}

// ---------------------------------------------------------------- daily
const DAY = 86400000;
export function dailyWait(p) {
  const pr = profile(p);
  return Math.max(0, pr.lastDaily + 20 * 3600000 - now());
}
export function claimDaily(p) {
  const pr = profile(p);
  const wait = dailyWait(p);
  if (wait > 0) return "Your next daily reward is in " + fmtTime(wait) + ".";
  if (now() - pr.lastDaily > 2 * DAY) pr.streak = 0;
  const day = pr.streak % 7;
  const reward = DAILY[day];
  pr.streak++;
  pr.lastDaily = now();
  addCoins(p, reward, "daily reward (day " + (day + 1) + ")");
  if (day === 6) { give(p, ID.shard); tell(p, "§dDay 7 bonus: an Energy Shard!"); }
  title(p, "§6Daily Reward", `§e+${reward} ${COIN} · streak ${pr.streak}`);
  sound(p, "random.levelup");
  checkAchievements(p);
  return null;
}

// ---------------------------------------------------------------- quests
const today = () => new Date().toISOString().slice(0, 10);
function seeded(seed) {
  let h = 2166136261;
  for (const c of seed) h = Math.imul(h ^ c.charCodeAt(0), 16777619);
  return () => ((h = Math.imul(h ^ (h >>> 15), 2246822507) >>> 0) % 100000) / 100000;
}
export function quests(p) {
  const pr = profile(p);
  if (pr.qDay !== today()) {
    pr.qDay = today();
    const r = seeded(p.id + pr.qDay);
    const pool = Object.keys(QUESTS).sort(() => r() - 0.5);
    pr.quests = pool.slice(0, 3).map((id) => ({ id, n: 0, done: false }));
  }
  return pr.quests;
}
export function progress(p, id, amount = 1) {
  if (typeof p === "string") return;
  for (const q of quests(p)) {
    if (q.id !== id || q.done) continue;
    const t = QUESTS[id];
    q.n = Math.min(t.goal, q.n + amount);
    if (q.n >= t.goal) {
      q.done = true;
      addCoins(p, t.reward, "quest done: " + t.text.replace("%d", t.goal));
      title(p, "§aQuest complete!", "§6+" + t.reward + " " + COIN);
      sound(p, "random.levelup");
    }
  }
}

// ---------------------------------------------------------------- achievements
export function unlock(p, id) {
  const pr = profile(p);
  if (pr.ach.includes(id)) return;
  const a = ACHIEVEMENTS[id];
  if (!a) return;
  pr.ach.push(id);
  pr.coins += a.reward;
  pr.title = pr.title || a.name;
  all(`§e★ ${p.name} unlocked §6${a.name}§e!`);
  tell(p, `§6Achievement: ${a.name} §7(${a.desc}) §6+${a.reward} ${COIN}`);
  sound(p, "random.levelup", 1.4);
}
export function checkAchievements(p) {
  const pr = profile(p);
  if (pr.kills >= 1) unlock(p, "first_blood");
  if (pr.kills >= 10) unlock(p, "hunter");
  if (pr.mobKills >= 500) unlock(p, "slayer");
  if (pr.mined >= 5000) unlock(p, "miner");
  if (pr.coins >= 5000) unlock(p, "rich");
  if (pr.streak >= 7) unlock(p, "loyal");
  if (pr.hearts >= 20) unlock(p, "hearty");
}

// ---------------------------------------------------------------- bounties
export function addBounty(id, n) {
  profile(id).bounty += n;
}
export function placeBounty(p, name, n) {
  n = Math.floor(n);
  if (!(n >= 50)) return "A bounty must be at least 50 " + COIN + ".";
  const id = idByName(name);
  if (!id) return "Nobody called " + name + " has played here.";
  if (id === p.id) return "You can't put a bounty on yourself.";
  if (!pay(p, n)) return "You don't have " + n + " " + COIN + ".";
  addBounty(id, n);
  all(`§c☠ ${p.name} put a §6${n} ${COIN}§c bounty on §f${profile(id).name}§c! Total: §6${profile(id).bounty}`);
  return null;
}

/** Coins and bounties for a player kill. Called by modes.js. */
export function onPlayerKill(killer, victim, mace) {
  const k = profile(killer), v = profile(victim);
  k.kills++;
  k.streak2++;
  v.deaths++;
  v.streak2 = 0;
  let reward = 25;
  if (mace && G().modes.includes("mace")) reward *= 2;
  addCoins(killer, reward, "for defeating " + victim.name);
  if (v.bounty > 0) {
    addCoins(killer, v.bounty, "bounty on " + victim.name);
    all(`§6${killer.name} claimed the ${v.bounty} ${COIN} bounty on ${victim.name}!`);
    v.bounty = 0;
  }
  if (k.target === victim.id) {
    addCoins(killer, 150, "you got your target!");
    k.target = "";
  }
  if (k.streak2 >= 3 && G().modes.includes("bounty")) {
    k.bounty += 75;
    all(`§c${killer.name} is on a ${k.streak2}-kill streak! Bounty is now §6${k.bounty} ${COIN}`);
  }
  progress(killer, "kill_player");
  checkAchievements(killer);
}

export function top(field, n = 10) {
  return profiles().map(([, pr]) => pr).sort((a, b) => (b[field] ?? 0) - (a[field] ?? 0)).slice(0, n);
}
