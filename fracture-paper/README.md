# Fracture SMP — Paper plugin

The Fracture SMP server as a **Paper plugin** for Minecraft **1.21.11**.
Players join with **plain Minecraft**: no mods and no Fabric needed.

Website: https://kuzeyarcade.fun/fracture/ · Mod version: [`../fracture-smp`](../fracture-smp)

## Install

1. Run a [Paper](https://papermc.io/downloads/paper) server for 1.21.11 with Java 21.
2. Download `fracture-paper-*.jar` from the **Fracture SMP Paper plugin (newest)** release
   (tag `fracture-paper-latest`).
3. Put it in the server's `plugins/` folder and restart.
4. Join, type **`/fracture`** (or `/menu`), and an operator picks the modes or a preset.

Settings are in `plugins/FractureSMP/config.yml`. Player data, claims, clans and auctions
are saved in `plugins/FractureSMP/data.json`. Custom kits go in `kits.yml`.

## Controls

| Key / command | What it does |
|---|---|
| `/fracture` | The main menu (a chest menu with every feature) |
| **F** (swap hands) | Ability 1 of your power |
| **Sneak + F** | Ability 2 |
| `/ability 1` · `/ability 2` | The same, for people who use F for swapping hands |
| Right-click a legendary | Its special ability (Tidecaller: sneak + right-click) |

F can be turned off for yourself in the menu (Settings).

## What's in it

- **12 SMP modes** you can mix: Lifesteal, Last Life, One Heart, Gem Powers, Glitch Powers,
  Elemental SMP, Orbital Wars, Mace Wars, Bounty Hunters, Random Items, Manhunt, Trust Teams.
- **6 presets**: `lifesteal`, `gems`, `chaos`, `elements`, `hardcore`, `off`.
- **Powers**: 7 gems, 6 glitches and 6 elements, each with two abilities and passives.
- **Economy**: coins, a shop, daily rewards with a 7-day streak, 3 daily quests,
  12 achievements, bounties and leaderboards.
- **18 kits** plus `/kit create <name>` for your own. Kit rules (ops, in the Kits menu or by command):
  `/kit everyone on|off` (off = only ops can claim kits), `/kit replace on|off` (on by default: a kit clears your
  inventory, armour and offhand first; the ender chest stays). Ops never wait for kit cooldowns.
- **13 server plugins** an operator can switch on and off: Legendary Weapons, Land Claims,
  Clans, Auction House, Crates, Vein Miner, Timber, Player Heads, Dragon Egg Power, Sit,
  Portable Ender Chest, Kits, Homes & TPA.
- **6 legendary weapons** (one of each per server): Stormcaller, Frostbite, Voidreaver,
  Sunforge, Tidecaller, Shadowfang. Forge them with `/forge`.
- **Recipe Journal**: 23 special crafting recipes (Heart Crystal, Revive Beacon,
  Energy Shard, Orbital Core, Reroll Token and more), with the 3×3 grid in the menu.
- **Orbital Core**: right-click to call an orbital TNT strike where you look.

## Commands

Players: `/fracture` `/kit` `/shop` `/daily` `/quests` `/coins` `/pay` `/bounty` `/ability`
`/powers` `/withdraw` `/revive` `/trust` `/untrust` `/claim` `/unclaim` `/clan` `/cc` `/ah`
`/crate` `/forge` `/legendary` `/journal` `/ec` `/sit` `/sethome` `/home` `/delhome` `/homes`
`/spawn` `/tpa` `/tpaccept` `/tpdeny`

Operators: `/mode <mode> [on|off]` `/preset <name>` `/plugin <name> [on|off]`
`/coins give|take|set <player> <amount>` `/manhunt <runner>` `/fgive <item> [player]`
`/setspawn` `/legendary free <weapon>` `/fracture reload|save`

Staff (ops): `/mute <player> [10m|2h|7d] [reason]` `/unmute` `/tempban <player> <1d> [reason]` `/freeze <player>`
`/vanish` (`/v`) `/staff` (vanish + spectator, and back where you started) `/grief here|near|player <name>|rollback <name> <minutes>`.
The **Staff Tools** button in `/fracture` (ops only) has vanish, staff mode, the wand, undo/redo, the grief log and
a head for every player: left-click mutes for 10 minutes, right-click freezes, shift-click bans for a day.

World Edit (ops): `//wand` (left-click and right-click two corners) `//pos1` `//pos2` `//set <block>` `//walls`
`//outline` `//replace <from> <to>` `//sphere <block> <r>` `//hsphere` `//copy` `//cut` `//paste [-a]` `//rotate`
`//undo` `//redo` `//size` `//desel`. Chests keep their items. Change the limit in `config.yml` (`world-edit.max-blocks`).

## Differences from the mod

The Fabric mod can add new textures and its own screens; a plain-Minecraft plugin can't. So:

- Menus are chest menus instead of the M screen.
- Abilities use F / Sneak+F instead of R / V.
- Special items are vanilla items with a glint and a custom name.
- The named PvP bots, army battles and the 7 orbital cannon blocks are only in the mod.

## Build

```
./gradlew build      # → build/libs/fracture-paper-<version>.jar
```
