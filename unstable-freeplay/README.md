# Unstable SMP: Free Play

A **fan-made** Fabric mod for Minecraft **1.21.11** that turns any world into an Unstable SMP-style
free play server: factions, land and wars, wanted stars and jail, coins and shops, item powers,
bosses, daily quests and a story.

> Not made by, and not linked to, the Unstable SMP or its members. All code, buildings and textures
> in this mod are original.

## Install
1. Install **Fabric Loader** for Minecraft 1.21.11 and **Fabric API**.
2. Put `unstable-freeplay-1.1.0.jar` in the `mods` folder (on the server, or on your own computer for single player).
3. Java 21 or newer.

Everyone who joins needs the same mod and Fabric API on their own computer too, because the mod adds
new items. (Bedrock players joining through Geyser can't use it.)

## Your world
* **A brand-new world**: the mod builds **Free Town** at spawn and, around it,
  the **LAW Headquarters** (with a jail), the **Mafia Hideout** (with a secret basement),
  **Cindercrest Citadel** and the **Boss Colosseum**, about 110 blocks apart.
* **An existing world or a downloaded recreation map**: nothing is built. Stand in each place and use
  `/freeplay setspot <name>`: `town`, `law`, `jail`, `mafia`, `cindercrest`, `arena` or `spawn`
  (any other name makes a custom protected spot). Then place NPCs with `/freeplay npc <role>`.
* Want the builds anyway? `/freeplay build all`, or one at a time with `/freeplay build law here`.

## What's in it
| | |
|---|---|
| **Factions** | The LAW, The Mafia, Cindercrest (or stay Free). Ranks from Recruit to Legend, faction chat (`/fc` or start a message with `!`), coloured name tags, faction banks, perks in your own land. |
| **Land and wars** | `/claim` a chunk for your faction. Captains can `/war <faction>` for 20 minutes; the side with more knockouts wins the pot. |
| **Wanted, jail, bounties** | Knocking out innocent players gives stars. The LAW arrests wanted players (knockout or handcuffs) and sends them to jail. `/bail`, `/bribe` (at the Mafia's Fixer), `/bounty <player> <coins>`. |
| **Coins and shops** | Sell at the Merchant, buy at five shops (some only for one faction or rank), take coins out as items at the Banker. |
| **Powers** | Ember Blade (fire wave), Law Baton (stun pulse), Handcuffs (arrest), Shadow Dagger (blink behind), Smoke Bomb (vanish), Rally Horn (buff your faction), Ember Flask (heal), Unstable Core (surge). |
| **Bosses** | The Ember Tyrant, The Enforcer, The Don and the giant world boss **The Unstable**, each with their own powers and phases. Summon them with sigils in the Colosseum. Everyone who helps gets a reward. |
| **Quests** | 3 daily quests (one for your faction) and a 5-chapter story. |
| **Kits** | 666 kits from the *Unstable Story VexBot Kits* pack. `/kits` to browse by category, preview and buy with coins (faction members pay 25% less for their faction's kits). Add your own in `config/unstablefreeplay/kits` or the server's `vexbot_kits` folder. |
| **Bot fights** | `/duel [kit]`: a paid duel in the Colosseum against a fighter wearing a kit. LAW bounty hunters chase players with 4+ stars. The Don calls hitmen. Admins can put guards at the bases (`/freeplay bots guards`). |
| **Orbitals** | The Orbital Strike Cannon calls TNT down from the sky: Stab, Nuke or Chain (shift + right-click to switch). Uses TNT from your inventory and can't hit towns, bases or another faction's land unless you're at war. |
| **Jobs** *(1.1)* | `/jobs`: Miner, Lumberjack, Farmer or Hunter. Earn coins for mining ores, chopping logs, harvesting grown crops or beating hostile mobs. 10 job levels, each +20% pay. Blocks you placed yourself don't pay. First pick is free; changing costs 100 coins (1 hour wait). |
| **Daily reward** *(1.1)* | `/daily`: 25 coins on day 1 up to 250 coins, a Coin Bag and 10 faction points on day 7. Miss a day and the streak starts again. |
| **Homes** *(1.1)* | `/sethome [name]`, `/home [name]`, `/homes`, `/delhome <name>`. 2 homes, +1 for each rank. Stand still for 3 seconds; you can't go home while wanted or in jail. |
| **Server events** *(1.1)* | Every 20-30 minutes: a **Supply Drop** (a loot chest 150-400 blocks out, with a light beam and its coordinates in chat) or a **Gold Rush** (all jobs pay double for 5 minutes). |
| **Leaderboards** *(1.1)* | `/top`: richest, most knockouts, top officers, boss slayers, quest heroes, best workers, longest daily streak, and how the factions compare. |
| **HUD** | Faction, rank, coins and stars on the action bar and in the tab list. Press **U** to open the menu (change it in Controls). |

## VexBot (optional, recommended)
[VexBot](https://modrinth.com/mod/vexbot) is a separate PvP bot mod by other people. It is **not** included:
download it yourself (Fabric, 1.21.11) and put it in the same `mods` folder.
When it's there, Free Play uses VexBot's API so duelists, LAW hunters, hitmen and guards are real VexBot bots
(they block, crit, pearl, mace and even use orbitals), wearing the kits. Free Play also copies its kits into
`vexbot_kits` so they show up in VexBot's own kit menu (existing files are never overwritten).
Without VexBot, Free Play uses its own "kit champions": mobs dressed in the kit's gear.

## Commands
Players: `/freeplay` (menu), `/faction`, `/fc`, `/coins`, `/pay`, `/bank`, `/bounty`, `/bribe`, `/bail`,
`/wanted`, `/quests`, `/guide`, `/jobs`, `/daily`, `/sethome`, `/home`, `/homes`, `/delhome`, `/top`, `/kits`, `/kit <name>`, `/duel [kit]`, `/claim`, `/unclaim`, `/land`, `/war`, `/peace`, `/freeplay warp <place>`.

Admins (op): `/freeplay build|setspot|delspot|npc|boss|worldboss|kit|bots|orbital|coins|points|wanted|jail|release|setfaction|autobuild|crimes|save`, and `/freeplay event supply|goldrush|on|off` for server events.

## Build it yourself
```
./gradlew build
```
The jar is in `build/libs/`.

## License
MIT. See `LICENSE`.
