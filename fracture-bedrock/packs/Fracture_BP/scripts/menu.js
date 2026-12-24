// The Fracture menu: Bedrock forms that work on phones, tablets, consoles and PC.
import { world } from "@minecraft/server";
import { ActionFormData, MessageFormData, ModalFormData } from "@minecraft/server-ui";
import { ACHIEVEMENTS, CRATES, DAILY, ELEMENTS, GEMS, GLITCHES, KITS, MODES, PLUGINS, PRESETS, QUESTS, RECIPES, SHOP, WEAPONS } from "./data.js";
import { addCoins, buy, claimDaily, dailyWait, placeBounty, quests, send, top } from "./economy.js";
import { ahBuy, ahCancel, ahSell, AH_MAX, forge, freeKey, freeKeyWait, freeWeapon, openCrate } from "./extras.js";
import { anyElimination, maxHearts, on, preset, revive, setRunner, toggle, withdraw } from "./modes.js";
import { cdLeft, setElement } from "./powers.js";
import { auctionsData, clansData, G, idByName, profile, profiles } from "./store.js";
import {
  claim, claimLimit, claimMap, clanBank, clanCreate, clanSay, clanDisband, clanInvite, clanJoin, clanKick, clanLeave, delHome, goHome, goSpawn,
  kitWait, claimKit, myClan, ownedCount, pluginOn, setHome, setSpawn, showBorder, togglePlugin, tpaAnswer, tpaAsk, tpaPending, trustClaims, unclaim, unclaimAll, CHUNK_PRICE,
} from "./world.js";
import { bad, COIN, count, fmtTime, good, isOp, pretty, show, take } from "./util.js";

const UI = (id) => "textures/fracture/ui/" + id;
const IT = (id) => "textures/items/" + id;
const BACK = "§8« Back";

/** Runs an action that returns an error string (or null), then reopens a page. */
function act(p, fn, reopen) {
  let err;
  try { err = fn(); } catch (e) { err = "Something went wrong: " + e; }
  if (err) bad(p, err);
  if (reopen) reopen(p);
}

/** A list menu: items = [{ text, icon, run }]. Adds a Back button that goes to back(p). */
async function list(p, title, body, items, back = main) {
  const f = new ActionFormData().title(title).body(body);
  for (const it of items) f.button(it.text, it.icon);
  if (back) f.button(BACK, IT("arrow"));
  const r = await show(p, f);
  if (r.canceled) return;
  if (r.selection === items.length) return back(p);
  await items[r.selection]?.run?.(p);
}
async function ask(p, title, fields) {
  const f = new ModalFormData().title(title);
  for (const fl of fields) {
    if (fl.type === "text") f.textField(fl.label, fl.hint ?? "", { defaultValue: fl.value ?? "" });
    else if (fl.type === "drop") f.dropdown(fl.label, fl.options, { defaultValueIndex: fl.value ?? 0 });
    else if (fl.type === "slider") f.slider(fl.label, fl.min, fl.max, { valueStep: fl.step ?? 1, defaultValue: fl.value ?? fl.min });
    else if (fl.type === "toggle") f.toggle(fl.label, { defaultValue: !!fl.value });
  }
  const r = await show(p, f);
  return r.canceled ? undefined : r.formValues;
}
async function confirm(p, title, body) {
  const r = await show(p, new MessageFormData().title(title).body(body).button1("§aYes").button2("§cNo"));
  return !r.canceled && r.selection === 0;
}

// ================================================================ main menu
export async function main(p) {
  const pr = profile(p);
  const modes = G().modes.map((m) => MODES[m].name).join(", ") || "none";
  const body = `§6${pr.coins} ${COIN}   §c${maxHearts(p)} ❤${on("last_life") ? `   §a${pr.lives} lives` : ""}\n§7Active modes: §f${modes}`;
  const items = [
    { text: "§lProfile & Stats", icon: IT("name_tag"), run: profilePage },
    { text: "§lPowers", icon: UI("gem_shadow"), run: powers },
    { text: "§lKits", icon: IT("iron_sword"), run: kits },
    { text: "§lShop", icon: IT("emerald"), run: shop },
    { text: "§lDaily & Quests", icon: IT("clock_item"), run: daily },
    { text: "§lAchievements", icon: IT("nether_star"), run: achievements },
    { text: "§lBounties", icon: IT("gold_ingot"), run: bounties },
    { text: "§lLeaderboards", icon: IT("diamond"), run: boards },
    { text: "§lLand Claims", icon: "textures/blocks/grass_side_carried", run: claims },
    { text: "§lClans", icon: IT("banner_pattern"), run: clans },
    { text: "§lAuction House", icon: IT("emerald"), run: (q) => auction(q, 0, false) },
    { text: "§lCrates", icon: UI("crate_key"), run: crates },
    { text: "§lLegendary Forge", icon: UI("stormcaller"), run: forgePage },
    { text: "§lRecipe Book", icon: IT("book_normal"), run: recipes },
    { text: "§lHomes & Teleport", icon: IT("bed_red"), run: homes },
    { text: "§lTrust", icon: IT("carrot_golden"), run: trust },
  ];
  if (anyElimination()) items.push({ text: "§lRevive a Player", icon: UI("revive_beacon"), run: reviveMenu });
  items.push({ text: "§lHow to Play", icon: IT("book_writable"), run: info });
  if (isOp(p)) items.push({ text: "§c§lAdmin", icon: IT("redstone_dust"), run: admin });
  await list(p, "§5§lFRACTURE SMP", body, items, null);
}

// ================================================================ profile
async function profilePage(p) {
  const pr = profile(p);
  const lines = [
    `§6Coins: §f${pr.coins} ${COIN}`,
    `§cHearts: §f${maxHearts(p)}` + (on("last_life") ? `   §aLives: §f${pr.lives}` : ""),
    `§7Title: §f${pr.title || "-"}   §7Clan: §f${pr.clan || "-"}`,
    `§7Kills: §f${pr.kills}   §7Deaths: §f${pr.deaths}   §7Mobs: §f${pr.mobKills}`,
    `§7Blocks mined: §f${pr.mined}   §7Daily streak: §f${pr.streak}`,
    `§7Bounty on you: §6${pr.bounty} ${COIN}`,
    `§7Achievements: §f${pr.ach.length}/${Object.keys(ACHIEVEMENTS).length}`,
  ];
  if (pr.gem) lines.push(`§7Gem: ${GEMS[pr.gem].color}${GEMS[pr.gem].name} §7(energy ${pr.energy}/5)`);
  if (pr.glitch) lines.push(`§7Glitch: §d${GLITCHES[pr.glitch].name}`);
  if (pr.element) lines.push(`§7Element: ${ELEMENTS[pr.element].color}${ELEMENTS[pr.element].name}`);
  const items = [{ text: "Send coins", icon: IT("gold_ingot"), run: payMenu }];
  if (on("lifesteal")) items.push({ text: "Withdraw a heart", icon: UI("heart_crystal"), run: (q) => act(q, () => withdraw(q, 1), profilePage) });
  await list(p, "§lProfile", lines.join("\n"), items);
}
async function payMenu(p) {
  const names = profiles().map(([, x]) => x.name).filter((n) => n !== p.name);
  if (!names.length) return bad(p, "Nobody else has played yet."), profilePage(p);
  const v = await ask(p, "Send coins", [{ type: "drop", label: "To", options: names }, { type: "text", label: "Amount", hint: "100" }]);
  if (v) act(p, () => send(p, names[v[0]], Number(v[1])), profilePage);
}

// ================================================================ powers
async function powers(p) {
  const pr = profile(p);
  const lines = [];
  const show = (kind, key, def) => {
    const c1 = cdLeft(p, kind, key, 1), c2 = cdLeft(p, kind, key, 2);
    lines.push(`${def.color ?? "§d"}§l${def.name}§r`);
    if (def.passive) lines.push(`§7Passive: §f${def.passive}`);
    lines.push(`§fUse: §e${def.a1} §7(${c1 ? fmtTime(c1) : "ready"})`);
    lines.push(`§fSneak + use: §e${def.a2} §7(${c2 ? fmtTime(c2) : "ready"})`);
  };
  if (on("gems") && pr.gem) { show("gem", pr.gem, GEMS[pr.gem]); lines.push(`§7Energy: §d${"◆".repeat(pr.energy)}§8${"◆".repeat(5 - pr.energy)}`); }
  if (on("glitch") && pr.glitch) show("glitch", pr.glitch, GLITCHES[pr.glitch]);
  if (on("elemental") && pr.element) show("element", pr.element, ELEMENTS[pr.element]);
  if (!lines.length) lines.push("§7No power mode is on. An admin can turn on Gem Powers, Glitch Powers or Elemental SMP.");
  lines.push("", "§7Hold your power item and use it. Phones: tap and hold the screen.");
  const items = [];
  if (on("elemental")) items.push({ text: "Choose element", icon: UI("element_orb"), run: chooseElement });
  await list(p, "§lPowers", lines.join("\n"), items);
}
export async function chooseElement(p) {
  const keys = Object.keys(ELEMENTS);
  await list(p, "§lChoose your element", "§7Each element has a passive and two abilities.", keys.map((k) => {
    const e = ELEMENTS[k];
    return { text: `${e.color}§l${e.name}§r\n§8${e.a1} · ${e.a2}`, icon: UI("element_orb"), run: (q) => setElement(q, k) };
  }), powers);
}

// ================================================================ kits
async function kits(p) {
  if (!pluginOn("kits")) return bad(p, "Kits are turned off."), main(p);
  await list(p, "§lKits", "§7Tap a kit to claim it.", KITS.map((k) => {
    const w = kitWait(p, k);
    const status = w === Infinity ? "§8used" : w > 0 ? "§c" + fmtTime(w) : "§aready";
    return { text: `§l${k.name}§r ${status}\n§8${k.desc.slice(0, 38)}`, icon: k.icon, run: (q) => act(q, () => claimKit(q, k.id), kits) };
  }));
}

// ================================================================ shop
async function shop(p) {
  const cats = [...new Set(SHOP.map((s) => s.cat))];
  await list(p, "§lShop", `§6You have ${profile(p).coins} ${COIN}`, cats.map((c) => ({ text: `§l${c}`, icon: SHOP.find((s) => s.cat === c).icon, run: (q) => shopCat(q, c) })));
}
async function shopCat(p, cat) {
  await list(p, "§l" + cat, `§6You have ${profile(p).coins} ${COIN}`, SHOP.filter((s) => s.cat === cat).map((s) => ({
    text: `§l${s.name}\n§6${s.price} ${COIN}`, icon: s.icon,
    run: async (q) => {
      const v = await ask(q, s.name, [{ type: "slider", label: `How many? (${s.price} ${COIN} each)`, min: 1, max: 16, value: 1 }]);
      if (v) act(q, () => buy(q, s.id, v[0]), (r) => shopCat(r, cat));
    },
  })), shop);
}

// ================================================================ daily, quests, achievements
async function daily(p) {
  const pr = profile(p);
  const w = dailyWait(p);
  const lines = [`§7Streak: §f${pr.streak} days`, "§7Rewards: " + DAILY.map((c, i) => (i === pr.streak % 7 ? "§e§l" : "§7") + c + "§r").join(" §8· "), "", "§lToday's quests"];
  for (const q of quests(p)) {
    const t = QUESTS[q.id];
    lines.push(`${q.done ? "§a✔" : "§7•"} §f${t.text.replace("%d", t.goal)} §7(${q.n}/${t.goal}) §6+${t.reward}`);
  }
  await list(p, "§lDaily & Quests", lines.join("\n"), [
    { text: w ? `§8Daily reward in ${fmtTime(w)}` : "§a§lClaim daily reward!", icon: IT("clock_item"), run: (q) => act(q, () => claimDaily(q), daily) },
  ]);
}
async function achievements(p) {
  const pr = profile(p);
  const lines = Object.entries(ACHIEVEMENTS).map(([id, a]) => `${pr.ach.includes(id) ? "§a✔ §f" : "§8✖ §7"}${a.name} §8- ${a.desc} §6+${a.reward}`);
  await list(p, "§lAchievements", lines.join("\n"), []);
}

// ================================================================ bounties & boards
async function bounties(p) {
  const list2 = profiles().map(([, x]) => x).filter((x) => x.bounty > 0).sort((a, b) => b.bounty - a.bounty).slice(0, 10);
  const pr = profile(p);
  let body = list2.length ? list2.map((x, i) => `§7${i + 1}. §f${x.name} §6${x.bounty} ${COIN}`).join("\n") : "§7No bounties right now.";
  if (on("bounty") && pr.target) body += `\n\n§cYour secret target: §f${profile(pr.target).name}`;
  await list(p, "§lBounties", body, [{ text: "Place a bounty", icon: IT("gold_ingot"), run: async (q) => {
    const names = profiles().map(([, x]) => x.name).filter((n) => n !== q.name);
    if (!names.length) return bad(q, "Nobody else has played yet."), bounties(q);
    const v = await ask(q, "Place a bounty", [{ type: "drop", label: "On", options: names }, { type: "text", label: `Coins (at least 50 ${COIN})`, hint: "100" }]);
    if (v) act(q, () => placeBounty(q, names[v[0]], Number(v[1])), bounties);
  } }]);
}
async function boards(p) {
  const fmt = (field, label) => "§l" + label + "§r\n" + top(field, 5).map((x, i) => `§7${i + 1}. §f${x.name} §e${x[field]}`).join("\n");
  const clanTop = Object.values(clansData()).sort((a, b) => b.bank - a.bank).slice(0, 5).map((c, i) => `§7${i + 1}. ${c.color}[${c.tag}] §f${c.name} §6${c.bank}`).join("\n") || "§7none";
  await list(p, "§lLeaderboards", [fmt("coins", "Richest"), fmt("kills", "Most kills"), fmt("mobKills", "Monster slayers"), fmt("mined", "Miners"), "§lTop clans§r\n" + clanTop].join("\n\n"), []);
}

// ================================================================ claims
async function claims(p) {
  if (!pluginOn("claims")) return bad(p, "Land Claims is turned off."), main(p);
  const body = `§7You own §f${ownedCount(p.id)}/${claimLimit(p)}§7 chunks. Extra chunks: ${CHUNK_PRICE} ${COIN} in the shop.\n\n` + claimMap(p);
  await list(p, "§lLand Claims", body, [
    { text: "§aClaim this chunk", icon: "textures/blocks/grass_side_carried", run: (q) => act(q, () => claim(q), claims) },
    { text: "§cUnclaim this chunk", icon: "textures/blocks/dirt", run: (q) => act(q, () => unclaim(q), claims) },
    { text: "Show chunk border", icon: IT("glowstone_dust"), run: (q) => showBorder(q) },
    { text: "Trust a player in my land", icon: IT("carrot_golden"), run: (q) => pickPlayer(q, "Trust in my land", (n) => trustClaims(q, n, true), claims) },
    { text: "Untrust a player", icon: IT("rotten_flesh"), run: (q) => pickPlayer(q, "Untrust", (n) => trustClaims(q, n, false), claims) },
    { text: "§4Unclaim ALL my land", icon: IT("tnt"), run: async (q) => { if (await confirm(q, "Unclaim all?", "This removes protection from all your chunks.")) good(q, `Unclaimed ${unclaimAll(q)} chunks.`); claims(q); } },
  ]);
}
async function pickPlayer(p, title, fn, back) {
  const names = profiles().map(([, x]) => x.name).filter((n) => n !== p.name);
  if (!names.length) return bad(p, "Nobody else has played yet."), back(p);
  const v = await ask(p, title, [{ type: "drop", label: "Player", options: names }]);
  if (v) act(p, () => fn(names[v[0]]), back);
}

// ================================================================ clans
async function clans(p) {
  if (!pluginOn("clans")) return bad(p, "Clans are turned off."), main(p);
  const c = myClan(p);
  if (!c) {
    const invites = Object.values(clansData()).filter((x) => x.invites.includes(p.id));
    const items = [{ text: `§aCreate a clan §6(250 ${COIN})`, icon: IT("banner_pattern"), run: async (q) => {
      const v = await ask(q, "Create a clan", [{ type: "text", label: "Clan name (3-16)", hint: "Night Owls" }, { type: "text", label: "Tag (2-5 letters)", hint: "OWL" }]);
      if (v) act(q, () => clanCreate(q, v[0], v[1]), clans);
    } }];
    for (const x of invites) items.push({ text: `§bJoin ${x.name} §7[${x.tag}]`, icon: IT("name_tag"), run: (q) => act(q, () => clanJoin(q, x.name), clans) });
    return list(p, "§lClans", "§7You're not in a clan. Clan members can't hurt each other, share land and see a tag over each other's heads.", items);
  }
  const lead = c.leader === p.id;
  const members = c.members.map((id) => (id === c.leader ? "§6♛ " : "§7• ") + profile(id).name).join("\n");
  const items = [
    { text: "Clan chat message", icon: IT("paper"), run: async (q) => { const v = await ask(q, "Clan chat", [{ type: "text", label: "Message" }]); if (v?.[0]) clanSay(c, `§f${q.name}: §7${v[0]}`); clans(q); } },
    { text: `Deposit to bank §6(${c.bank} ${COIN})`, icon: IT("gold_ingot"), run: async (q) => { const v = await ask(q, "Deposit", [{ type: "text", label: "Coins", hint: "100" }]); if (v) act(q, () => clanBank(q, Number(v[0])), clans); } },
  ];
  if (lead) {
    items.push({ text: "Invite a player", icon: IT("name_tag"), run: (q) => pickPlayer(q, "Invite", (n) => clanInvite(q, n), clans) });
    items.push({ text: "Kick a member", icon: IT("iron_sword"), run: async (q) => {
      const names = c.members.filter((id) => id !== q.id).map((id) => profile(id).name);
      if (!names.length) return bad(q, "Nobody to kick."), clans(q);
      const v = await ask(q, "Kick", [{ type: "drop", label: "Member", options: names }]);
      if (v) act(q, () => clanKick(q, names[v[0]]), clans);
    } });
    items.push({ text: "Withdraw from bank", icon: IT("gold_nugget"), run: async (q) => { const v = await ask(q, "Withdraw", [{ type: "text", label: "Coins", hint: "100" }]); if (v) act(q, () => clanBank(q, -Number(v[0])), clans); } });
    items.push({ text: "§4Disband clan", icon: IT("tnt"), run: async (q) => { if (await confirm(q, "Disband?", "Everyone leaves and the bank goes to you.")) act(q, () => clanDisband(q)); } });
  } else items.push({ text: "§cLeave clan", icon: IT("rotten_flesh"), run: async (q) => { if (await confirm(q, "Leave?", "Leave " + c.name + "?")) act(q, () => clanLeave(q)); } });
  await list(p, `${c.color}§l[${c.tag}] ${c.name}`, `§7Bank: §6${c.bank} ${COIN}\n§7Members (${c.members.length}/10):\n${members}`, items);
}

// ================================================================ auction house
async function auction(p, page, mine) {
  if (!pluginOn("auction")) return bad(p, "The Auction House is turned off."), main(p);
  const all = auctionsData().list.filter((l) => (mine ? l.seller === p.id : true)).sort((a, b) => b.time - a.time);
  const per = 8, pages = Math.max(1, Math.ceil(all.length / per));
  page = Math.min(page, pages - 1);
  const shown = all.slice(page * per, page * per + per);
  const items = shown.map((l) => ({
    text: `§l${l.item.name ?? pretty(l.item.id)} x${l.item.n}\n§6${l.price} ${COIN} §8· ${l.sellerName}`,
    icon: l.item.id.startsWith("fracture:") ? UI(l.item.id.slice(9)) : IT(l.item.id.replace("minecraft:", "")),
    run: async (q) => {
      if (l.seller === q.id) { if (await confirm(q, "Cancel listing?", "Take your item back?")) act(q, () => ahCancel(q, l.id), (r) => auction(r, page, mine)); return; }
      if (await confirm(q, "Buy?", `Buy ${l.item.name ?? pretty(l.item.id)} x${l.item.n} for ${l.price} ${COIN}?`)) act(q, () => ahBuy(q, l.id), (r) => auction(r, page, mine));
    },
  }));
  items.push({ text: "§aSell the item in my hand", icon: IT("emerald"), run: async (q) => {
    const v = await ask(q, "Sell", [{ type: "text", label: `Price in ${COIN} (5% tax, max ${AH_MAX} listings)`, hint: "500" }]);
    if (v) act(q, () => ahSell(q, Number(v[0])), (r) => auction(r, 0, true));
  } });
  items.push({ text: mine ? "Show all listings" : "Show my listings", icon: IT("book_normal"), run: (q) => auction(q, 0, !mine) });
  if (page > 0) items.push({ text: "« Previous page", icon: IT("arrow"), run: (q) => auction(q, page - 1, mine) });
  if (page < pages - 1) items.push({ text: "Next page »", icon: IT("arrow"), run: (q) => auction(q, page + 1, mine) });
  await list(p, `§lAuction House §r§8(${page + 1}/${pages})`, all.length ? `§6You have ${profile(p).coins} ${COIN}` : "§7Nothing for sale yet. Hold an item and sell it!", items);
}

// ================================================================ crates
async function crates(p) {
  if (!pluginOn("crates")) return bad(p, "Crates are turned off."), main(p);
  const pr = profile(p);
  const w = freeKeyWait(p);
  const items = [{ text: w ? `§8Free key in ${fmtTime(w)}` : "§a§lGet your free Common key!", icon: UI("crate_key"), run: (q) => act(q, () => freeKey(q), crates) }];
  for (const [id, c] of Object.entries(CRATES)) {
    items.push({ text: `${c.color}§l${c.name}\n§8keys: ${pr.keys[id]} · or ${c.price} ${COIN}`, icon: c.icon, run: (q) => crateInfo(q, id) });
  }
  await list(p, "§lCrates", "§7Open a crate with a key, or buy one with coins.", items);
}
async function crateInfo(p, id) {
  const c = CRATES[id];
  const total = c.prizes.reduce((a, x) => a + x[1], 0);
  const body = c.prizes.map((x) => `${x[5] ? "§d" : "§f"}${x[0]} §8${Math.round((x[1] * 100) / total)}%`).join("\n");
  await list(p, c.color + c.name, body, [
    { text: `§aOpen with a key §8(${profile(p).keys[id]})`, icon: UI("crate_key"), run: (q) => act(q, () => openCrate(q, id, false)) },
    { text: `§eBuy & open §6(${c.price} ${COIN})`, icon: IT("gold_ingot"), run: (q) => act(q, () => openCrate(q, id, true)) },
  ], crates);
}

// ================================================================ forge
async function forgePage(p) {
  if (!pluginOn("legendary")) return bad(p, "Legendary weapons are turned off."), main(p);
  const g = G();
  await list(p, "§lLegendary Forge", "§7Only ONE of each weapon can exist. They drop when you die, so the holder is everyone's target.", Object.entries(WEAPONS).map(([id, w]) => ({
    text: `${w.color}§l${w.name}§r ${g.legendary[id] ? "§8owned by " + g.legendary[id] : "§aavailable"}`,
    icon: UI(id),
    run: async (q) => {
      const cost = w.cost.map(([it, n]) => `§7• §f${n}x ${it.replace(/_/g, " ")}`).join("\n");
      const body = `§e${w.ability}§7 (${w.cd}s): ${w.desc}${id === "tidecaller" ? "" : " §8(use the weapon)"}\n§7On hit: §f${w.hit}\n§7While held: §f${w.passive}\n\n§lCost§r\n${cost}`;
      if (g.legendary[id]) return list(q, w.color + w.name, body + `\n\n§cAlready forged by ${g.legendary[id]}.`, [], forgePage);
      await list(q, w.color + w.name, body, [{ text: "§6§lForge it!", icon: UI(id), run: (r) => act(r, () => forge(r, id), forgePage) }], forgePage);
    },
  })));
}

// ================================================================ recipes
async function recipes(p) {
  await list(p, "§lRecipe Book", "§7Special Fracture items. Craft them in a crafting table.", RECIPES.map((r) => ({
    text: "§l" + r.name, icon: r.icon,
    run: (q) => {
      const cell = (s) => (s ? s.slice(0, 10).padEnd(10, " ") : "    -     ");
      const g = r.grid;
      const grid = [0, 3, 6].map((i) => `§f[${cell(g[i])}] [${cell(g[i + 1])}] [${cell(g[i + 2])}]`).join("\n");
      return list(q, "§l" + r.name, `${grid}\n\n§7${r.use}`, [], recipes);
    },
  })));
}

// ================================================================ homes & tpa
async function homes(p) {
  if (!pluginOn("homes")) return bad(p, "Homes are turned off."), main(p);
  const h = profile(p).homes;
  const items = Object.keys(h).map((n) => ({ text: `§l${n}§r\n§8${h[n].split("|").slice(1).join(", ")}`, icon: IT("bed_red"), run: (q) => act(q, () => goHome(q, n)) }));
  items.push({ text: "§aSet a home here", icon: IT("bed_red"), run: async (q) => { const v = await ask(q, "Set home", [{ type: "text", label: "Name", hint: "home", value: "home" }]); if (v) act(q, () => setHome(q, v[0] || "home"), homes); } });
  if (items.length > 1) items.push({ text: "§cDelete a home", icon: IT("rotten_flesh"), run: async (q) => { const names = Object.keys(h); const v = await ask(q, "Delete home", [{ type: "drop", label: "Home", options: names }]); if (v) act(q, () => delHome(q, names[v[0]]), homes); } });
  items.push({ text: "Go to spawn", icon: IT("compass_item"), run: (q) => act(q, () => goSpawn(q)) });
  items.push({ text: "Ask to teleport to a player", icon: IT("ender_pearl"), run: async (q) => {
    const names = world.getAllPlayers().filter((x) => x.id !== q.id).map((x) => x.name);
    if (!names.length) return bad(q, "Nobody else is online."), homes(q);
    const v = await ask(q, "Teleport request", [{ type: "drop", label: "To", options: names }]);
    if (v) act(q, () => tpaAsk(q, names[v[0]]), homes);
  } });
  const from = tpaPending(p);
  if (from) {
    items.unshift({ text: `§c✖ Deny ${from.name}`, icon: IT("rotten_flesh"), run: (q) => act(q, () => tpaAnswer(q, false), homes) });
    items.unshift({ text: `§a✔ Accept ${from.name}'s request`, icon: IT("ender_pearl"), run: (q) => act(q, () => tpaAnswer(q, true)) });
  }
  await list(p, "§lHomes & Teleport", `§7Homes: ${Object.keys(h).length}/3. Teleports take 3 seconds; don't move.`, items);
}

// ================================================================ trust
async function trust(p) {
  const pr = profile(p);
  const lines = pr.trusts.map((id) => `§7• §f${profile(id).name}${profile(id).trusts.includes(p.id) ? " §a(trusts you back)" : " §8(not back yet)"}`);
  const body = (on("trust") ? "§aTrust Teams is ON: " : "§7") + "players who trust each other can't hurt each other, and powers skip them.\n\n" + (lines.join("\n") || "§7You don't trust anyone yet.");
  await list(p, "§lTrust", body, [
    { text: "§aTrust a player", icon: IT("carrot_golden"), run: (q) => pickPlayer(q, "Trust", (n) => { const id = idByName(n); if (!pr.trusts.includes(id)) pr.trusts.push(id); good(q, "You trust " + n + "."); return null; }, trust) },
    { text: "§cUntrust a player", icon: IT("rotten_flesh"), run: async (q) => {
      if (!pr.trusts.length) return bad(q, "You don't trust anyone."), trust(q);
      const names = pr.trusts.map((id) => profile(id).name);
      const v = await ask(q, "Untrust", [{ type: "drop", label: "Player", options: names }]);
      if (v) { pr.trusts.splice(v[0], 1); good(q, "You no longer trust " + names[v[0]] + "."); trust(q); }
    } },
  ]);
}

// ================================================================ revive
async function reviveMenu(p) {
  const out = profiles().filter(([, x]) => x.elim).map(([, x]) => x.name);
  const has = count(p, "fracture:revive_beacon") > 0;
  await list(p, "§lRevive", out.length ? `§7Eliminated: §f${out.join(", ")}\n§7Reviving uses one Revive Beacon${isOp(p) ? " (admins don't need one)" : ""}.` : "§7Nobody is eliminated.", out.map((n) => ({
    text: "§b✚ Revive " + n, icon: UI("revive_beacon"),
    run: async (q) => {
      if (!has && !isOp(q)) return bad(q, "You need a Revive Beacon (craft it or buy it in the shop)."), reviveMenu(q);
      const err = revive(q, n);
      if (err) return bad(q, err);
      if (!isOp(q)) take(q, "fracture:revive_beacon", 1);
    },
  })));
}

// ================================================================ info
async function info(p) {
  const body = [
    "§5§lFracture SMP§r §7for Bedrock, by Kuzey Arcade.",
    "",
    "§fOpen this menu with the §dFracture Menu§f item (everyone gets one).",
    "§fPowers: hold your gem, Glitch Shard or Element Orb and §euse§f it. §eSneak + use§f for ability 2.",
    "§fSpecial items: Heart Crystal, Revive Beacon, Energy Shard, Reroll Token, Orbital Core. Use them by holding and using.",
    "§fLegendary weapons: use them for their ability (Tidecaller: sneak + use).",
    "§fVein Miner: sneak while mining an ore with a pickaxe. Timber: chop a tree's bottom log with an axe.",
    "",
    "§7Commands (optional): /fracture menu, /fracture ability 1|2, /fracture claim, /fracture spawn, /fracture home",
    "§7Website: kuzeyarcade.fun/fracture",
  ].join("\n");
  await list(p, "§lHow to Play", body, []);
}

// ================================================================ admin
async function admin(p) {
  if (!isOp(p)) return;
  await list(p, "§c§lAdmin", "§7Only operators see this.", [
    { text: "§lSMP Modes", icon: UI("gem_ember"), run: modes },
    { text: "§lPresets", icon: IT("nether_star"), run: presets },
    { text: "§lServer Plugins", icon: IT("redstone_dust"), run: plugins },
    { text: "§lKit rules", icon: IT("iron_sword"), run: kitRules },
    { text: "§lManhunt runners", icon: IT("compass_item"), run: manhunt },
    { text: "Set spawn here", icon: IT("compass_item"), run: (q) => act(q, () => setSpawn(q), admin) },
    { text: "Give coins", icon: IT("gold_ingot"), run: async (q) => {
      const names = profiles().map(([, x]) => x.name);
      const v = await ask(q, "Give coins", [{ type: "drop", label: "Player", options: names }, { type: "text", label: "Amount (negative takes)", hint: "500" }]);
      if (v) { const id = idByName(names[v[0]]); addCoins(id, Number(v[1]) || 0); good(q, `${names[v[0]]} now has ${profile(id).coins} ${COIN}.`); admin(q); }
    } },
    { text: "Free a legendary weapon", icon: UI("voidreaver"), run: async (q) => {
      const ids = Object.keys(G().legendary);
      if (!ids.length) return bad(q, "No weapon is forged yet."), admin(q);
      const v = await ask(q, "Free a weapon", [{ type: "drop", label: "Weapon (it can be forged again)", options: ids.map((i) => WEAPONS[i].name) }]);
      if (v) act(q, () => freeWeapon(ids[v[0]]), admin);
    } },
  ]);
}
async function kitRules(p) {
  const g = G(), ev = g.kitsEveryone !== false, rp = g.kitsReplace !== false;
  await list(p, "§lKit rules", "§7Operators never wait for kit cooldowns.", [
    { text: `${ev ? "§a● " : "§8○ "}§lKits for everyone§r\n§8Off = only operators`, icon: IT("iron_sword"), run: (q) => { g.kitsEveryone = !ev; kitRules(q); } },
    { text: `${rp ? "§a● " : "§8○ "}§lKit replaces inventory§r\n§8Clears inventory and armour first`, icon: IT("iron_chestplate"), run: (q) => { g.kitsReplace = !rp; kitRules(q); } },
  ], admin);
}
async function modes(p) {
  await list(p, "§lSMP Modes", "§7Tap to switch. Modes can be mixed.", Object.entries(MODES).map(([id, m]) => ({
    text: `${on(id) ? "§a● " : "§8○ "}§l${m.name}§r\n§8${m.cat}`, icon: m.icon,
    run: async (q) => { if (await confirm(q, m.name, m.desc + `\n\n§7Status: ${on(id) ? "§aON" : "§cOFF"}\n§fTurn it ${on(id) ? "off" : "on"}?`)) toggle(id); modes(q); },
  })), admin);
}
async function presets(p) {
  await list(p, "§lPresets", "§7One tap sets up the whole server.", PRESETS.map((x) => ({
    text: `§l${x.name}§r\n§8${x.modes.map((m) => MODES[m].name).join(", ") || "no modes"}`, icon: IT("nether_star"),
    run: async (q) => { if (await confirm(q, x.name, x.desc + "\n\nUse this preset?")) act(q, () => preset(x.id)); },
  })), admin);
}
async function plugins(p) {
  await list(p, "§lServer Plugins", "§7Tap to switch a plugin on or off.", Object.entries(PLUGINS).map(([id, x]) => ({
    text: `${pluginOn(id) ? "§a● " : "§8○ "}§l${x.name}§r\n§8${x.desc.slice(0, 40)}`, icon: x.icon,
    run: (q) => { const now = togglePlugin(id); good(q, `${x.name} is now ${now ? "ON" : "OFF"}.`); plugins(q); },
  })), admin);
}
async function manhunt(p) {
  const g = G();
  const names = world.getAllPlayers().map((x) => x.name);
  await list(p, "§lManhunt", `§7Runners: §f${g.runners.map((id) => profile(id).name).join(", ") || "none"}\n§7Turn on the Manhunt mode too.`, names.map((n) => {
    const id = idByName(n);
    const is = g.runners.includes(id);
    return { text: `${is ? "§c🏃 " : "§7"}${n}`, icon: IT("compass_item"), run: (q) => act(q, () => setRunner(n, !is), manhunt) };
  }), admin);
}
