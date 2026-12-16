---
name: kuzey-minecraft-datapack-maker
description: "Use when the user wants something added to Minecraft Java without mods: a data pack, resource pack, custom items, mobs, worlds, commands or command blocks, or help with a Minecraft crash."
---

# Minecraft data-pack maker (Java, no mods)

Use for adding things to **Minecraft Java without mods**: data packs, resource packs, custom items/mobs/worlds, commands, command blocks, or crash help.

1. Ask which **Minecraft Java version** they're on (pack format depends on it).
2. **Data pack:** build the correct structure — `pack.mcmeta` with the right `pack_format`, then `data/<namespace>/function/…`, `recipe/`, `loot_table/`, `advancement/`, `tags/` as needed. Give exact file paths and contents.
3. **Resource pack:** correct `pack.mcmeta` + `assets/…`; use only the user's own/original textures, not copied assets.
4. **Commands / command blocks:** give the exact command, say where to put it (chat vs command block, impulse/chain/repeat), and explain each part.
5. **Install steps:** tell them exactly where to drop the pack and how to `/reload` or enable it.
6. **Crash help:** read the crash log, find the cause, and give a clear fix.

Make everything **unofficial, original fan content** — no Mojang assets, no "official" claims. Reply in the user's language and keep it beginner-friendly.
