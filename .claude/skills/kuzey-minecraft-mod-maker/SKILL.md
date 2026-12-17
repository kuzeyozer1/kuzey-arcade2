---
name: "kuzey-minecraft-mod-maker"
description: "Use when the user wants a real Minecraft Java mod (.jar) built for what they describe: new items, blocks, mobs, biomes, bosses or mechanics, with Fabric or NeoForge, compiled and tested."
---

# Minecraft mod maker

Goal: turn the user's idea into a working, original Minecraft Java mod they can drop into their mods folder.

## 1. Understand the idea
- Restate the mod idea in 2-3 lines: what it adds, how the player gets it, what it does.
- Find out the Minecraft version and loader. If unknown, ask once; default to Fabric for the version the user plays. Every API, mapping and file format must match that exact version.
- If the idea is huge, propose a first version (3-6 features) and list the rest as later updates.
- Make everything original: own names, textures, mobs and story. Do not copy other mods' code or art, or characters and logos from other games or shows.

## 2. Plan the mod
Write a short design list before coding:
- Mod id and name (lowercase id, e.g. kuzeyend).
- Each feature: registry name, how it is obtained (recipe, loot, spawn, worldgen), behaviour, and numbers (damage, health, durability, spawn weight).
- Files needed: Java classes, assets (models, blockstates, textures, lang en_us + tr_tr), data (recipes, loot tables, tags, worldgen, advancements).

## 3. Set up the project
- Start from the official template for the loader and version (Fabric example mod or NeoForge MDK) with the matching Gradle wrapper, loader, API and mappings versions.
- Check that the build servers (maven.fabricmc.net or maven.neoforged.net, the Minecraft libraries, Gradle) are reachable. If they are blocked here, say so plainly and offer: building on the user's computer if it is linked, a GitHub repository with a GitHub Actions build that produces the jar, or a data pack + resource pack version instead.

## 4. Build it well
- Register everything in clean classes (ModItems, ModBlocks, ModEntities, ModItemGroups) and add a creative tab with all new content.
- Make 16x16 pixel-art textures with a script (consistent palette per feature) and give every item and block a model and an English and Turkish name.
- Add recipes or loot so every feature can be obtained in survival, and advancements for the main goals.
- Balance against vanilla: nothing overpowered early; explain the balance choices in one line each.
- Keep code readable with short comments so the user can learn from it.

## 5. Test before delivering
- Run the Gradle build and fix every compile error.
- Where possible, start a dedicated server or run the loader's game tests to make sure the mod loads without crashing; read the log for errors and missing textures or translations.
- Never claim it works in game if it was not run; say exactly what was and was not tested.

## 6. Deliver
- Send the built .jar and, if useful, the source as a zip or GitHub repository.
- Give short install steps: install the loader for that version, put the jar (and Fabric API if needed) in the mods folder, start the game.
- List the features with how to get each one, and one command to try everything quickly (e.g. /give lines).
- Offer 2-3 ideas for the next update.