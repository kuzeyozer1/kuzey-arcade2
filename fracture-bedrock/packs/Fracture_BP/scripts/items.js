// Turns item specs from data.js into real items, and knows the Fracture item ids.
import { EnchantmentTypes, ItemStack, ItemTypes } from "@minecraft/server";
import { give } from "./util.js";

export const ID = {
  menu: "fracture:menu",
  heart: "fracture:heart_crystal",
  revive: "fracture:revive_beacon",
  shard: "fracture:energy_shard",
  reroll: "fracture:reroll_token",
  core: "fracture:orbital_core",
  key: "fracture:crate_key",
  glitch: "fracture:glitch_shard",
  element: "fracture:element_orb",
};
export const gemId = (g) => "fracture:gem_" + g;
export const isGem = (id) => id?.startsWith("fracture:gem_");
export const isPowerItem = (id) => isGem(id) || id === ID.glitch || id === ID.element;

/** spec: [id, count, {enchant: level}, name] */
export function makeStack(spec) {
  const [id, n = 1, ench, name] = spec;
  const s = new ItemStack(id.includes(":") ? id : "minecraft:" + id, n);
  if (name) s.nameTag = name;
  if (ench) {
    const comp = s.getComponent("minecraft:enchantable");
    for (const [e, lvl] of Object.entries(ench)) {
      try {
        const type = EnchantmentTypes.get(e);
        if (type && comp) comp.addEnchantment({ type, level: Math.min(lvl, type.maxLevel) });
      } catch {}
    }
  }
  return s;
}

/** Gives a list of specs; {cmd} entries run a give command (used for potions). */
export function grant(p, specs) {
  for (const spec of specs) {
    if (spec.cmd) { try { p.runCommand(spec.cmd); } catch {} continue; }
    try { give(p, makeStack(spec)); } catch (e) { console.warn("Fracture: could not give " + spec[0] + ": " + e); }
  }
}

const BAD = /spawn_egg|command|structure|barrier|jigsaw|light_block|debug|allow|deny|border|bedrock|portal|unknown|info_update|reserved|moving|camera|agent|npc|_wall_sign|element_|chemistry|compound|lab_table|underwater|hard_|colored_torch|sparkler|glow_stick|balloon|medicine|bleach|ice_bomb|chalkboard|board|client_request|frosted_ice|fire$|^minecraft:air|piston_arm|lit_|unlit|double_|_double|item\.|trial_spawner|vault|end_gateway|end_portal|bubble_column|invisible|light$/;
let pool;
export function randomItem() {
  if (!pool) {
    pool = ItemTypes.getAll().map((t) => t.id).filter((id) => id.startsWith("minecraft:") && !BAD.test(id));
  }
  const id = pool[Math.floor(Math.random() * pool.length)];
  const s = new ItemStack(id, 1);
  const max = s.maxAmount;
  if (max > 1) s.amount = 1 + Math.floor(Math.random() * Math.min(max, 16));
  return s;
}
