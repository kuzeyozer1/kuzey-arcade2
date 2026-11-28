# Unstable SMP: Free Play

A **fan-made** Fabric mod for Minecraft **1.21.11** that turns any world into an Unstable SMP-style
free play server: factions, land and wars, wanted stars and jail, coins and shops, item powers,
bosses, daily quests and a story.

> Not made by, and not linked to, the Unstable SMP or its members. All code, buildings and textures
> in this mod are original.

## Install
1. Install **Fabric Loader** for Minecraft 1.21.11 and **Fabric API**.
2. Put `unstable-freeplay-1.0.0.jar` in the `mods` folder (on the server, or on your own computer for single player).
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
| **HUD** | Faction, rank, coins and stars on the action bar and in the tab list. |

## Commands
Players: `/freeplay` (menu), `/faction`, `/fc`, `/coins`, `/pay`, `/bank`, `/bounty`, `/bribe`, `/bail`,
`/wanted`, `/quests`, `/guide`, `/claim`, `/unclaim`, `/land`, `/war`, `/peace`, `/freeplay warp <place>`.

Admins (op): `/freeplay build|setspot|delspot|npc|boss|worldboss|coins|points|wanted|jail|release|setfaction|autobuild|crimes|save`.

## Build it yourself
```
./gradlew build
```
The jar is in `build/libs/`.

## License
MIT. See `LICENSE`.
