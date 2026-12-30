import { world, system } from "@minecraft/server";
import { spawnSimulatedPlayer } from "@minecraft/server-gametest";
import * as wld from "./world.js"; import * as st from "./store.js"; import * as u from "./util.js";
const L = (m) => console.warn("KTEST " + m);
const ok = (c, m) => L((c ? "PASS " : "FAIL ") + m);
const wait = (t) => new Promise((r) => system.runTimeout(r, t));
system.afterEvents.scriptEventReceive.subscribe(async (ev) => {
  if (ev.id !== "ftest:kits") return;
  const dim = world.getDimension("overworld");
  dim.runCommand("fill -8 99 -8 8 99 8 stone"); dim.runCommand("fill -8 100 -8 8 104 8 air");
  const C = spawnSimulatedPlayer({ dimension: dim, x: 0, y: 100, z: 0 }, "Carl");
  await wait(60);
  try {
    const setOp = (v) => { try { C.commandPermissionLevel = v ? 2 : 0; } catch (e) { L("perm " + e); } try { C.playerPermissionLevel = v ? 2 : 1; } catch {} };
    setOp(false); L("isOp after deop: " + u.isOp(C));
    delete st.profile(C).kitUsed.sword;
    const inv = C.getComponent("minecraft:inventory").container;
    dim.runCommand("give Carl dirt 5"); await wait(2);
    st.G().kitsEveryone = false;
    const r1 = wld.claimKit(C, "sword"); L("ops only: " + r1);
    ok(typeof r1 === "string" && r1.includes("only for operators") && u.count(C, "minecraft:dirt") === 5, "non-op blocked when kits are ops only");
    st.G().kitsEveryone = true;
    dim.runCommand("replaceitem entity Carl slot.armor.head 0 leather_helmet"); await wait(2);
    const r2 = wld.claimKit(C, "sword"); L("claim: " + r2);
    const eq = C.getComponent("minecraft:equippable");
    ok(r2 == null && u.count(C, "minecraft:dirt") === 0, "kit replaced inventory (dirt " + u.count(C, "minecraft:dirt") + ")");
    ok(eq.getEquipment("Head")?.typeId !== "minecraft:leather_helmet", "old helmet gone (" + eq.getEquipment("Head")?.typeId + ")");
    ok(u.count(C, "minecraft:diamond_sword") + (eq.getEquipment("Mainhand")?.typeId === "minecraft:diamond_sword" ? 0 : 0) >= 1, "got the sword");
    const r3 = wld.claimKit(C, "sword"); L("again non-op: " + r3); ok(typeof r3 === "string", "non-op has cooldown");
    setOp(true); L("isOp after op: " + u.isOp(C));
    const r4 = wld.claimKit(C, "sword"); L("again op: " + r4); ok(r4 == null, "op has no cooldown");
    st.G().kitsReplace = false; dim.runCommand("give Carl dirt 2"); await wait(2);
    wld.claimKit(C, "sword"); ok(u.count(C, "minecraft:dirt") === 2, "replace off keeps items"); st.G().kitsReplace = true;
  } catch (e) { L("FAIL error " + e + " " + e.stack); }
  L("DONE"); C.disconnect();
});
