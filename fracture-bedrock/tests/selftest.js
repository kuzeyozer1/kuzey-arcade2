import { world, system, ItemStack, EntityDamageCause } from "@minecraft/server";
import { spawnSimulatedPlayer } from "@minecraft/server-gametest";
import * as modes from "./modes.js"; import * as wld from "./world.js"; import * as eco from "./economy.js";
import * as ex from "./extras.js"; import * as pw from "./powers.js"; import * as st from "./store.js"; import * as u from "./util.js";
import { ID } from "./items.js";
const L = (m) => console.warn("TEST " + m);
const ok = (c, m) => L((c ? "PASS " : "FAIL ") + m);
const wait = (t) => new Promise((r) => system.runTimeout(r, t));
const hp = (p) => p.getComponent("minecraft:health");
system.afterEvents.scriptEventReceive.subscribe(async (ev) => {
  if (ev.id !== "ftest:go") return;
  const dim = world.getDimension("overworld");
  dim.runCommand("fill -8 99 -8 40 99 8 stone"); dim.runCommand("fill -8 100 -8 40 110 8 air");
  const A = spawnSimulatedPlayer({ dimension: dim, x: 0, y: 100, z: 0 }, "Alice");
  const Bp = spawnSimulatedPlayer({ dimension: dim, x: 2, y: 100, z: 0 }, "Bob");
  await wait(60);
  try {
    ok(u.count(A, ID.menu) === 1, "menu given on join (" + u.count(A, ID.menu) + ")");
    ok(st.profile(A).coins === 100, "start coins 100"); ok(hp(A).effectiveMax === 20, "join hp 20 (" + hp(A).effectiveMax + ")");
    L(modes.preset("lifesteal") ?? "preset ok");
    await wait(5);
    ok(hp(A).effectiveMax === 20, "10 hearts = 20 hp (" + hp(A).effectiveMax + ")");
    A.applyDamage(1000, { cause: EntityDamageCause.entityAttack, damagingEntity: Bp });
    await wait(10);
    ok(st.profile(A).hearts === 9 && st.profile(Bp).hearts === 11, "lifesteal hearts A=" + st.profile(A).hearts + " B=" + st.profile(Bp).hearts);
    ok(hp(Bp).effectiveMax === 22, "B max hp 22 (" + hp(Bp).effectiveMax + ")");
    ok(st.profile(Bp).coins >= 125, "kill reward coins " + st.profile(Bp).coins);
    try { A.respawn(); } catch (e) { L("respawn " + e); }
    await wait(40);
    ok(hp(A).effectiveMax === 18, "A respawned with 18 hp (" + hp(A)?.effectiveMax + ")");
    ok(u.count(A, ID.menu) === 1, "menu kept after death (" + u.count(A, ID.menu) + ")");
    // withdraw / heart
    L("withdraw " + modes.withdraw(Bp, 1)); ok(u.count(Bp, ID.heart) === 1 && st.profile(Bp).hearts === 10, "withdraw heart");
    ok(modes.useHeart(Bp) && st.profile(Bp).hearts === 11, "use heart");
    // claims
    L("claim " + wld.claim(A)); ok(wld.claimAt(A.dimension, A.location)?.owner === A.id || !!wld.claimAt(A.dimension, A.location), "claimed chunk");
    A.teleport({ x: 20, y: 100, z: 0 }); await wait(5);
    L("claim2 " + wld.claim(A));
    ok(!wld.allowed(Bp, dim, { x: 20, y: 100, z: 0 }) && wld.allowed(A, dim, { x: 20, y: 100, z: 0 }), "claim protection");
    L("map\n" + wld.claimMap(A));
    // kits
    L("kit " + wld.claimKit(A, "starter")); ok(u.count(A, "minecraft:stone_sword") === 1, "starter kit");
    ok(typeof wld.claimKit(A, "starter") === "string", "kit only once");
    // shop & daily
    st.profile(A).coins += 500; const c0 = st.profile(A).coins; L("buy " + eco.buy(A, "gapple", 1)); ok(u.count(A, "minecraft:golden_apple") === 4 || st.profile(A).coins < c0, "shop buy coins " + c0 + "->" + st.profile(A).coins);
    L("daily " + eco.claimDaily(A)); ok(typeof eco.claimDaily(A) === "string", "daily once");
    // powers
    modes.toggle("gems", true); await wait(5);
    const gem = st.profile(A).gem; ok(!!gem && u.count(A, "fracture:gem_" + gem) === 1, "gem given: " + gem);
    pw.use(A, 1); ok(pw.cdLeft(A, "gem", gem, 1) > 0, "gem ability 1 cooldown");
    pw.use(A, 2); ok(pw.cdLeft(A, "gem", gem, 2) > 0, "gem ability 2 cooldown");
    modes.toggle("gems", false); modes.toggle("glitch", true); await wait(5);
    ok(!!st.profile(A).glitch && u.count(A, ID.glitch) === 1, "glitch: " + st.profile(A).glitch);
    pw.use(A, 1); pw.use(A, 2);
    modes.toggle("glitch", false); modes.toggle("elemental", true); await wait(5);
    for (const el of ["fire", "water", "earth", "air", "lightning", "ice"]) { try { pw.setElement(A, el); } catch (e) { L("FAIL setElement " + el + " " + e); continue; } pw.use(A, 1); pw.use(A, 2); }
    ok(u.count(A, ID.element) === 1, "element orb");
    modes.toggle("elemental", false);
    // clans
    st.profile(A).coins += 1000;
    L("clan " + wld.clanCreate(A, "Owls", "OWL")); ok(st.profile(A).clan === "Owls", "clan created");
    L("inv " + wld.clanInvite(A, "Bob") + " join " + wld.clanJoin(Bp, "Owls")); ok(st.profile(Bp).clan === "Owls", "clan join");
    ok(!modes.allowDamage(A, Bp), "no friendly fire");
    L("leave " + wld.clanLeave(Bp));
    // crates
    L("crate " + ex.openCrate(A, "common", true)); await wait(200);
    // forge
    for (const [it, n] of [["netherite_sword", 1], ["lightning_rod", 16], ["copper_block", 16], ["heart_of_the_sea", 1]]) u.give(A, new ItemStack("minecraft:" + it, n));
    L("forge " + ex.forge(A, "stormcaller")); ok(u.count(A, "fracture:stormcaller") === 1, "forged stormcaller");
    ok(typeof ex.forge(A, "stormcaller") === "string", "only one stormcaller");
    // auction
    u.setHeld(A, new ItemStack("minecraft:diamond", 5)); L("sell " + ex.ahSell(A, 50));
    const lst = st.auctionsData().list; ok(lst.length === 1, "listed");
    st.profile(Bp).coins += 100; L("buy " + ex.ahBuy(Bp, lst[0]?.id)); ok(u.count(Bp, "minecraft:diamond") === 5, "bought diamonds");
    // homes
    L("sethome " + wld.setHome(A, "base")); ok(!!st.profile(A).homes.base, "home set");
    // orbital
    A.teleport({ x: 5, y: 101, z: 0 }, { rotation: { x: 89, y: 0 } }); await wait(5);
    L("orbital " + ex.orbitalStrike(A));
    // modes all on
    for (const m of ["last_life", "one_heart", "orbital", "mace", "bounty", "random", "manhunt", "trust"]) modes.toggle(m, true);
    await wait(100);
    for (const m of ["last_life", "one_heart", "orbital", "mace", "bounty", "random", "manhunt", "trust", "lifesteal"]) modes.toggle(m, false); await wait(5); ok(hp(Bp).effectiveMax === 20, "back to 20 hp after modes off (" + hp(Bp).effectiveMax + ")"); L("elim A=" + st.profile(A).elim + " gm=" + A.getGameMode());
    st.save(); ok(world.getDynamicPropertyIds().length > 0, "saved props " + world.getDynamicPropertyIds().length);
  } catch (e) { L("FAIL exception " + e + "\n" + e.stack); }
  L("DONE");
});
import * as menu from "./menu.js";
system.afterEvents.scriptEventReceive.subscribe(async (ev) => {
  if (ev.id !== "ftest:menu") return;
  const dim = world.getDimension("overworld");
  const A = spawnSimulatedPlayer({ dimension: dim, x: 0, y: 100, z: 0 }, "Alice");
  await wait(40);
  A.setOp?.(true);
  for (const [name, fn] of Object.entries(menu)) {
    const args = name === "auction" ? [A, 0, false] : name === "shopCat" ? [A, "Combat"] : name === "crateInfo" ? [A, "common"] : [A];
    try {
      const r = await Promise.race([fn(...args).then(() => "resolved", (e) => "REJECT " + e), wait(30).then(() => "pending")]);
      L("menu " + name + ": " + r);
    } catch (e) { L("FAIL menu " + name + " " + e); }
  }
  L("MENU DONE");
});
system.afterEvents.scriptEventReceive.subscribe(async (ev) => {
  if (ev.id !== "ftest:ask") return;
  const A = spawnSimulatedPlayer({ dimension: world.getDimension("overworld"), x: 0, y: 100, z: 0 }, "Alice");
  await wait(40);
  const t = async (n, pr) => L("ask " + n + ": " + await Promise.race([pr.then(() => "resolved", (e) => "REJECT " + e), wait(30).then(() => "pending")]));
  await t("text", menu.ask(A, "T", [{ type: "text", label: "a", hint: "b", value: "c" }]));
  await t("drop", menu.ask(A, "T", [{ type: "drop", label: "a", options: ["x", "y"] }]));
  await t("slider", menu.ask(A, "T", [{ type: "slider", label: "a", min: 1, max: 16, value: 1 }]));
  await t("toggle", menu.ask(A, "T", [{ type: "toggle", label: "a" }]));
  await t("confirm", menu.confirm(A, "T", "body"));
  L("ASK DONE");
});
system.afterEvents.scriptEventReceive.subscribe(async (ev) => {
  if (ev.id !== "ftest:cmd") return;
  const A = spawnSimulatedPlayer({ dimension: world.getDimension("overworld"), x: 0, y: 100, z: 0 }, "Carl");
  await wait(40);
  for (const c of ["fracture coins", "fracture daily", "fracture key", "fracture sethome", "fracture mode lifesteal on", "fm"]) {
    try { const r = A.runCommand(c); L("cmd " + c + " -> " + r.successCount); } catch (e) { L("cmd " + c + " ERR " + e); }
  }
  await wait(10);
  L("carl keys " + JSON.stringify(st.profile(A).keys) + " homes " + Object.keys(st.profile(A).homes) + " modes " + st.G().modes);
  L("CMD DONE");
});
