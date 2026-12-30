# Fracture SMP

An SMP toolkit mod for **Minecraft Java 1.21.11 (Fabric)**. It adds orbital cannons, PvP bots you can name anything, 12 SMP modes you can mix (Lifesteal, gems, elements, manhunt and more) with one-click presets, **11 server plugins** (land claims, clans, auction house, crates, legendary weapons, vein miner, timber, player heads, dragon egg power, /sit, /ec), a **Recipe Journal** with 17 special crafting recipes, 18 kits plus **664 Unstable kits**, coins with a shop, daily rewards, quests, bounties, cosmetics, server events, homes and teleports, **Unstable SMP structures** you can teleport to (each with its own faction bots and leader), and a 19-tab control menu that opens with **M**.

Website and download: https://kuzeyarcade.fun/fracture/

Everything here is original: names, textures, structures and code.

![Orbitals tab](docs/menu-orbitals.png)
![Bots tab](docs/menu-bots.png)
![Kits tab](docs/menu-kits.png)
![SMP Modes tab](docs/menu-modes.png)
![Daily & Quests tab](docs/menu-quests.png)
![Land Claims](docs/claims.webp)
![Crates](docs/crate-spin.webp)
![Legendary Forge](docs/forge.webp)
![Recipe Journal](docs/recipes.webp)

## Install

1. Install **Fabric Loader 0.18+** for 1.21.11 and **Fabric API**.
2. Put `fracture-smp-2.1.0.jar` in the `mods` folder of the **server and every player's game**. The mod adds new items and mobs, so players without it can't join.
3. Start the game and press **M** in a world. You can change the key in Controls → Fracture SMP.

## The menu (M)

| Tab | What you can do |
|---|---|
| Home | Your stats (kills, K/D, bot kills, strikes, events won, coins), quick buttons, who's online, Far Lands outposts |
| Profiles | Every player's stats, title, hearts/lives and power. Trust / untrust, ask to TP, put a bounty, revive |
| Kits | 18 kits in PvP, Ranged, Survival and Fun, with item previews and cooldowns. **★ Unstable**: 664 kits from the Unstable SMP: Free Play mod, in 6 groups (LAW, Cindercrest, Mafia & Null, Prison Break, PvP & SMP, Everyone else) with pages; items go back to the exact slots the kit maker used (10 min cooldown). Ops: lock, delete, change cooldown, save your inventory as a new kit |
| SMP Modes | Quick presets (Classic Lifesteal, Gem SMP, Chaos SMP, Elemental Wars, Hardcore, Plain Survival). Turn the 12 modes on or off (ops). Hearts, withdraw, revive list, gem/glitch/element info, element picker, manhunt runners and hunter bots |
| Plugins | Switch the 11 server plugins (ops). Land Claims map (click to claim), Clans (create, invite, colour, bank, top clans), Auction House (sell what you hold, buy, cancel), Crates (open with a spinning prize reel, buy keys, free daily key) |
| Recipes | The Recipe Journal: every recipe in a 3×3 grid, and the Legendary Forge with your ingredients and who holds each weapon |
| Bots | 3D preview, name ("?" for a random one), difficulty, weapon, armor, **kit** (press Kit, pick any Fracture or Unstable kit, then USE FOR MY BOTS), skin, team. Summon, squad, duel, bot builders. Live list with health and Here / Follow / Guard / Freeze / ✖ |
| Orbitals | 7 cannons with their own settings, a radar preview of where the TNT lands, cooldown bar, "Link rod" |
| Events | Free-for-all (shrinking storm ring), King of the Hill, Bot Boss Rush (10 waves). Join / leave; ops can open, start and stop |
| Shop | 22 items in Combat, Orbital, Lifesteal and Resources, bought with coins ◆ |
| Daily & Quests | 7-day daily reward, 3 daily quests with progress bars, 15 achievements |
| Bounties | Most wanted list, put coins on a player, your bounty and hunt target |
| Cosmetics | Trails, kill effects, titles and chat colours (coins or achievements), with a chat preview |
| Leaderboards | Kills, bot kills, strikes, events won, deaths |
| Homes & TP | Set / go / delete homes, spawn, back, TPA and TPA-here to any player, accept / deny |
| Structures | Every Unstable SMP build the server owner added. **Visit** teleports you in (the people there leave you alone unless you hit them); **Raid** makes them all fight you. Ops: Scan files, Build |
| Info & Rules | Server name, rules, active modes, how to earn coins, keys |
| Settings | Your server settings (pop-ups, trail, kill effects, bounty alerts, private profile) and game settings (sounds, animations, power HUD) |
| Staff (ops) | Players list with Mute 10m / Unmute, Freeze / Thaw, Kick and Ban 1 day (Kick and Ban ask twice). Vanish switch and Staff mode. World Edit: Wand, Undo, Redo, Clear. Grief log: "Who changed this block?" and "Changes near me". Army battles: 10 vs 10, 20 vs 20, Swords v Bows, Stop |
| Admin (ops) | Every server switch and number (including Kits for everyone, Kit replaces inventory and the Lag stopper, with live tick time),  item bans (click an icon to unban), remove bots, place structures |

## Orbital cannons

Run `/orbital link [cannon]` (or use the Link button) to get a **1-use fishing rod**. Cast it at your target. A beam locks on for 2 seconds, then the strike hits and the rod breaks.

- **Orbital Cannon** – *Stab* drills straight down; *Nuke* drops rings of TNT (1–10 rings).
- **Radar Cannon** – formations: Even, Rings, Double rings, Original (golden spiral), Flower; radius 4–40.
- **Mob Cannon** – drops zombies, skeletons, creepers, spiders, blazes, vindicators, piglin brutes, ravagers … or wardens (op-only by default).
- **Void Pearl Cannon** – sends Void Stalkers that blink behind the target (Expanded = 9).
- **360 Pearl Cannon** – 24 pearls fly out in a ring, then you land at the target.
- **Portal Barrage** – builds Nether portals in the sky and pours TNT minecarts through them. Block damage and "break portals afterwards" can be toggled.
- **Portal Stasis** (Stasis Hook) – hooks a player or mob, pulls them through a portal to you, and can bring guard bots.

Ops get rods for free. Other players pay 1 Fishing Rod + 1 **Orbital Core**: craft it (diamond, TNT, eye of ender) or find it in **Far Lands outposts** 1500+ blocks from spawn.

## SMP modes

Ops turn each one on with the SMP Modes tab or `/mode on <MODE>`. Many can be on at once.

| Group | Mode | What it does |
|---|---|---|
| Hearts & lives | `LIFESTEAL` | Kills steal a heart (max 20). At 0 hearts you spectate until a **Revive Beacon** brings you back. `/withdraw` turns a heart into a **Heart Crystal** |
| | `LAST_LIFE` | 3 lives; name goes green → yellow → red. Red players may attack anyone and win a life back with a kill |
| | `ONE_HEART` | Everyone has 1 heart |
| Powers | `GEM_POWERS` | 7 gems (Ember, Gale, Vital, Stone, Tide, Fortune, Shadow): a passive plus 2 abilities. Energy goes down when you die, up when you kill. **Energy Shards** add energy |
| | `GLITCH_POWERS` | 6 random glitches (Blink, Lag Spike, Clone, Gravity Bug, Packet Loss, Corrupt), rerolled every 30 minutes |
| | `ELEMENTAL` | Pick Fire, Water, Earth, Air, Lightning or Ice with `/element` |
| PvP chaos | `ORBITAL_WARS` | Everyone can use orbital cannons, at half the cooldown |
| | `MACE_WARS` | Everyone gets a mace and wind charges; mace kills pay double coins |
| | `BOUNTY_HUNTERS` | Everyone gets a secret target every 15 minutes |
| Party games | `RANDOM_ITEMS` | A random item every 60 seconds |
| | `MANHUNT` | Runners race to the dragon; hunters chase. `/manhunt bots <n>` sends hunter bots (good for single player) |
| | `TRUST_TEAMS` | Players who trust each other can't hurt each other |

Power abilities use **R** and **V** (change them in Controls). If several power modes are on, `/power gem|element|glitch` picks which one R and V use.

## Server plugins

Ops switch each one with the Plugins tab or `/plugin on|off <PLUGIN>`. All are on by default.

| Plugin | What it does |
|---|---|
| `LAND_CLAIMS` | `/claim` the chunk you stand in. Others can't break, build, open containers, use buckets or hurt animals there. Trusted players and clanmates can. 9 free chunks, `/claim buy` for more. `/claim show` draws the borders |
| `CLANS` | `/clan create <name> <TAG>`: coloured tag in chat, no friendly fire, shared land, clan bank, top-clans list |
| `AUCTION_HOUSE` | `/ah sell <price>` lists what you hold. Buyers pay even while you're offline (5% tax). Listings return after 3 days |
| `CRATES` | Common (250), Rare (700) and Legendary (2000) keys with weighted loot. A free Common key every 20 hours |
| `LEGENDARY_WEAPONS` | Stormcaller, Frostbite Edge, Voidreaver, Sunforge Hammer, Tidecaller, Shadowfang. Each can be forged **once per server** with `/forge <weapon>`. Right-click power, on-hit effect and a held bonus. Unbreakable, but drops on death |
| `VEIN_MINER` | Sneak + mine an ore with a pickaxe: the whole vein breaks (Fortune and Silk Touch work) |
| `TIMBER` | Chop a log with an axe and the whole tree falls (only trees with natural leaves). Sneak to chop normally |
| `PLAYER_HEADS` | PvP kills drop the victim's head |
| `DRAGON_EGG` | Carrying the Dragon Egg gives Strength, Regeneration and +4 hearts, but you glow and everyone is told |
| `SIT` | `/sit`, or right-click a stair or bottom slab with an empty hand |
| `ENDER_CHEST` | `/ec` opens your ender chest anywhere |

## Recipe Journal

Every player gets a **Recipe Journal** on first join (craft another with a book, an amethyst shard and a feather, or use `/journal`). It lists all the mod's recipes, read straight from the jar:

Enchanted Golden Apple (8 gold blocks + apple), Trident, Saddle, Name Tag, Bottle o' Enchanting, Elytra (phantom membranes + Nether Star), Totem of Undying, Cobweb, Budding Amethyst, all 4 Chainmail pieces, Heart of the Sea, Leather from rotten flesh, Wither Skeleton Skull and Dragon's Breath, plus every Fracture item and the new **Reroll Token** (rerolls your gem, element or glitch).

## Commands

```
/menu  /fracture help
/bot summon <any name> [easy|normal|hard|insane] [kit]   /bot squad <n> [difficulty] [prefix] [kit]   /bot set <bot> kit <kit|none>
/bot set <bot> difficulty|weapon|armor|skin|team|mode|style <value>   /bot styles   /bot debug true|false (op)
/bot follow|guard|attack|freeze|unfreeze|tp|tpto|say|info|remove <bot>
/bot duel [difficulty] [weapon]   /bot list   /bot removeall (op)
/bot battle <per side> [red class] [blue class] [difficulty] (op)   /bot battle stop (op)
/bot build <structure> [bots]     /bot build stop     /bot team join|leave
/orbital link [cannon]   /orbital set <key> <value>
/orbital give <player> <cannon> (op)  /orbital strike <pos> <cannon> (op)  /orbital toggle on|off (op)
/sethome /home /delhome /homes /spawn /setspawn (op) /back
/tpa /tpahere /tpaccept /tpdeny  /stats  /leaderboard [kills|botkills|strikes|events|deaths]
/event ffa|koth|bossrush|start|stop|addbots (op)   /event join|leave
/smp ban|unban <item>  /smp bans  /smp enchantlimit <enchant> <level>  /smp config <key> <value>
/smp structure list|place <name>  /smp reload  /smp save
/structures [list]   /structures tp|raid <build>   /structures scan|build <build|all>|setspawn <build>|auto <true|false> (op)
/kit [list|<kit>]   /kit browse <law|cindercrest|mafia|prison|pvp|other> [page]   /kit create <name> [minutes] (op)   /kit lock|unlock|delete|cooldown|give|reset (op)
/coins  /pay <player> <amount>  /coins give|take <player> <amount> (op)
/shop [buy <item>]  /daily  /quests  /bounty <player> <amount>  /cosmetic <id>  /profile
/mode list   /mode on|off <MODE> (op)   /hearts  /lives  /withdraw  /revive <player>
/ability 1|2  /power <source>  /element <element>  /gem give|energy (op)  /glitch reroll <player> (op)
/trust <player>  /untrust <player>  /manhunt runner|remove <player> (op)  /manhunt bots <n>
/setting <toasts|trail|killEffect|bountyAlerts|privateProfile> on|off
/plugin [list]  /plugin on|off <PLUGIN> (op)  /preset <lifesteal|gems|chaos|elements|hardcore|off> (op)
/claim [chunk <cx> <cz>|show|buy|list|map]  /unclaim [all|chunk <cx> <cz>]
/clan create|invite|join|leave|kick|disband|color|deposit|withdraw|info|list
/ah [sell <price>|buy <id>|cancel <id>]  /crate [open|buy <crate>|free]  /crate give <player> <crate> [n] (op)
/forge [weapon]  /legendary  /legendary reset|give <weapon> (op)  /journal  /sit  /ec
```

Kits are saved in `config/fracture-smp/kits.json` (edit it, or use `/kit create`). The 18 built-in kits: Starter (once), Sword, Axe & Shield, Mace, Crystal, Netherite Pot, Potion PvP, UHC, Archer, Trident, Crossbow, Builder, Miner, Farmer, Orbital (daily), Bot Commander, Sky and Chaos (random items).

## World Edit (ops)

Get the wand with `//wand` (a wooden axe called Fracture Wand). Left-click a block for corner 1, right-click for
corner 2; a purple outline shows the box while you hold the wand. `//pos1` and `//pos2` use where you stand.

```
//set <block>   //walls <block>   //outline <block>   //replace <from> <to>
//sphere <block> <radius>   //hsphere <block> <radius>   (radius 1-40, around you)
//copy   //cut   //paste [-a]   //rotate   (paste is placed relative to where you stood when you copied; -a skips air)
//undo   //redo   (the last 15 changes)   //size   //desel
```

Chests, barrels and signs keep what's in them when you copy, paste or undo, and replacing a chest never spills its
items. One change can be at most `worldEditMaxBlocks` blocks (200 000); `worldEditEnabled` turns it all off.

## Staff tools (ops)

```
/mute <player> [10m|2h|7d] [reason]   /unmute <player>
/tempban <player> <30m|1d|1w> [reason]      (uses the normal ban list, so /pardon works too; ops can't be banned)
/freeze <player>       (again to let them go; frozen players can't move, break or place)
/vanish [on|off]  /v   (players who aren't ops can't see you or find you in the tab list)
/staff                 (vanish + spectator; /staff again puts your game mode and position back)   /staff list
/grief here | near [radius] | player <name> | rollback <name> <minutes> [radius]
```

The grief log keeps the newest `griefLogMemory` changes (100 000) in memory and writes every change to
`config/fracture-smp/grief-log.txt`. Rollback goes newest first: blocks the player placed are removed if they're still
there, and blocks they broke come back if the spot is still empty.

## Army battles (ops)

`/bot battle <per side 1-100> [red class] [blue class] [difficulty]` spawns a Red and a Blue army 16 blocks in front of
you. Classes: `sword`, `archer`, `mace`, `spear`, `axe`, `knight`, `elytra` (elytra mace), `mixed`. A boss bar shows the score; the battle ends
when one side is gone or after 6 minutes, and `/bot battle stop` ends it early. Battle bots leave players alone unless
a player hits them. `battleMaxPerSide` (40) caps the size. Bots with spears lunge at you from a few blocks away; hard
and insane bots with maces jump with a wind burst before they smash.

## Bot playstyles

Every bot has a playstyle. `/bot set <bot> style <style>` picks one and `/bot styles` lists them. `/bot info <bot>`
shows the style and what the bot fights with.

| Style | What the bot does |
|---|---|
| `auto` (default) | Uses whatever its kit has: a kit with an elytra, a mace and rockets (like most Wemmbu and ShoeBilly kits) makes an elytra mace bot, a kit with a shield makes a shield bot, and so on |
| `elytra_mace` | Puts on an elytra, rockets up above you, dives, takes the elytra off just above you and smashes you with a mace |
| `wind_glider` | Launches itself with a wind charge, glides and smashes (no rockets) |
| `wind_bully` | Throws wind charges that knock you into the air |
| `shield` | Raises a shield when your hit is charged or you draw a bow, then lowers it to hit back |
| `shield_breaker` | Switches to an axe when you block and disables your shield |
| `combo` | W-taps for extra knockback and hits you again while you are in the air |
| `trident` | Throws tridents from range, and riptides in water or rain |
| `potions` | Splashes healing, strength and speed on itself and throws harming and slowness at you |
| `cobweb` | Traps you in a cobweb and crits you; cuts its own way out of webs |
| `water_clutch` | Places water before landing from a big fall and puts out fire (not in the Nether) |
| `pearl_escape` | Pearls away when it is low, heals, then fights again |
| `everything` | All of the above (except the wind glider) |

A style adds the items it needs; the kit's own items are used first. Harder bots fly higher, aim better, block more
often and wait less between moves. Cobwebs and water the bots place disappear again by themselves. Thrown tridents
can't be picked up. A bot whose smash misses still takes fall damage, but less (it lands as if it fell 6.5 blocks).
`/bot debug true` (ops) writes every move the bots make to the server log.

## Your own structures

Save a build with a vanilla structure block, then copy the `.nbt` into `config/fracture-smp/structures/`. It shows up right away in `/smp structure list`. Bots can then build it block by block with `/bot build <name>`, and ops can place it instantly from the Admin tab.

Built-in structures: `pearl_cannon_360`, `orbital_outpost`, `pvp_arena`, `watchtower`.

## Config

All settings are in `config/fracture-smp.json` and can be changed live from the Admin tab or with `/smp config`. Defaults:
- Orbitals: enabled but op-only; 60 s cooldown; max 160 TNT per strike; 48-block spawn protection.
- Bots: 3 per player, 60 in total.
- Rules: combat log (15 s tag), death chests, 5 homes, 3 s teleport delay.
- Plugins: all on (`pluginsOff` lists the ones switched off); 9 free claim chunks, 300 coins per extra chunk; clans of up to 10 for 250 coins; 6 auction listings each, 5% tax; vein miner up to 64 blocks, timber up to 160 logs.

## Build from source

```
./gradlew build          # jar in build/libs/
./gradlew runServer      # test server
./gradlew runClient
```

MIT licensed.

## Download

GitHub Actions builds this folder on every push to `main` (workflow `.github/workflows/fracture-smp.yml`).
The newest jar is on the repo's Releases page under **Fracture SMP mod (newest)**, and each run also keeps it as the *fracture-smp* artifact.

## Lag stopper

On by default (`/smp config lagStopper true|false`, or the Admin tab):

- Bots with no player within 80 blocks rest. They wake up when someone comes close.
- Only the bots nearest to players think at once (`lagMaxAwakeBots`, 30 by default). When the server is busy this drops to a half, and when it is very busy to a third.
- Bots plan a new path about twice a second instead of every tick.
- Busy server (over 32 ms a tick): bots think every 2nd tick and structure building slows down. Very busy (over 45 ms): bots think every 4th tick, building pauses, and old dropped items and stuck arrows are cleaned up.

## Kit rules

- `kitsForEveryone` off means only operators can claim kits.
- Operators never wait for kit cooldowns.
- `kitsReplaceInventory` (on by default): claiming a kit clears your inventory, armour and offhand first, so you get exactly the kit. The ender chest is kept.

## Unstable SMP structures

The public mod does **not** include any builds. A private server jar can carry them in `bundled_structures/` (with an `index.txt` list); they are copied into the folder on the first start. If you own Unstable SMP build files (`.litematic`), put them in your
server's `config/fracture-smp/structures/` folder and restart (or run `/structures scan`). The mod pastes them,
a little every tick, into the normal **Overworld** at fixed coordinates (from X 10000, Z 10000, 1600 blocks apart),
so you can also walk or fly there. Big builds take a few minutes; `/structures list` shows the progress and the
coordinates. Then everyone can open **M → Structures** and teleport straight in.

Each known build gets its people, wearing that faction's Unstable kit:

| Build | Who lives there |
|---|---|
| LAW HQ, New LAW HQ | LAW soldiers and LettuceK |
| LAW Base | LAW soldiers and SargeLAW |
| LAW End Base | LAW soldiers and MinuteTech |
| CogCredit | LAW soldiers and the LawCommander |
| Capital City Prison | LAW prison guards, prisoners, and SargeLAW as warden |
| Null Base | Null soldiers and Spoke |
| Bat Base | BAT spies and JumperWho |
| Unstable Spawn | Cindercrest soldiers and their leader Saparata |
| Fort Feather | Cindercrest soldiers and ShoeBilly |
| 2v1000 | FlameFrags and Wemmbu against a LAW army |
| Clown Pierce | Clown soldiers and ClownPierce |
| Antagg Castle | Antagg's army and Antagg |
| Yungi Civilization | Yungi's army and Yungi |
| Mist Civilization | Mist people and Mistrul |
| Pirate City | Pirates and their captain |
| God of War | Boss arena: TheGodOfWar (120 health) |
| Black Market | Traders |
| Merchant City | Vanguard guards |
| Unstable SMP City, Wheat Kingdom | Villagers |

People appear when a player arrives and leave 2 minutes after the last player goes. If you arrive in a bad spot
(for example on a roof), an op can stand somewhere better and run `/structures setspawn <build>`.

## The Far Lands and the Underworld

Two extra worlds, made for Fracture after the places in the Unstable SMP lore. All the shapes are our own builds (they
use the same kinds of blocks and colours as the videos), nothing is copied from another mod.

Since 2.6.1 the places have real shapes: round towers with pointed roofs, battlements, arches, buttresses, round
windows and gable roofs (the helpers are in `world/Arch.java`). Since 2.6.2 the big halls have pointed ceilings inside,
the Underworld ruins, the Far Lands camp and the built-in PvP arena, watchtower and Orbital Outpost have real shapes too. Worlds made with 2.6.0 keep their old builds; a new
world, or a reset of the two dimensions, builds the new ones.

**The Far Lands** (`/farlands`, or the Far Lands button in the Structures tab). Near the camp are the giant broken walls
of land, with forest and glitch patches. Go south (+Z) and the land breaks more and more, one biome after another
(about every 350 blocks): Flowery Plains, Red Plains (netherrack, crimson trees and a floating mineshaft with Farland
Zombies), Spikelands, Wavy Lands, Cherry Hills, Grass Hills, Midnight Forest, Rainbow Forest, The Fabric, Skyscraper
Lands, Ravager Desert, Gravel Lands, Sand Hills, Sand, Grass Chunks, Chunklands, the Repeating Far Lands (with endless
copies of Orbital Strike cannon arrays and dungeon spawners), Floating Islands, The Decay, The Grid and then the
Voidlands. Behind the camp (-Z) are the upside-down Negative Far Lands. Places to find:

- **Lakerek's Temple** (X 1300, Z 0, east along the old stone path): climb the grand staircase. Its guarded portal goes
  to the Forge sector of the Underworld.
- **The Far Lands Civilization** (Z 300): a city carved into the walls, with Warriors, Farmers and Builders districts
  and TNT craters.
- **PlanetLord's Base** (Wavy Lands), **the City of Gods** (Serpentbound's golden city in the Grass Hills, with NULL's
  scars and an Echo of the Elder Guardian) and **the Zam Empire Echo** (a ghostly glass castle in the Midnight Forest).

**The Underworld** (`/underworld`): the world under the Nether. Fall into the void under the Nether's bedrock (an
Orbital Stab shot can break the floor) and you land here instead of dying. Fall into the Underworld's own void and you
wake up at spawn. Only the **Soul Keepers** (bots in netherite with green trims), ops, and players holding a
**Bound Soul** (`/underworld soul <player>`, ops only) can break or place blocks here.

- Biomes: the Paths (the middle), Soul Sand Valley, the Great Chasms, Crystal Wastelands (green crystals), Flower Path,
  the Snow Forest (giant pines, and motionless **Echoes** of your friends who died), Fire Wastelands and the Fire Lake
  (lava, volcanoes and red crystals), the Labyrinth (a huge stone maze with gates), the Blank Forest, Barren Wastelands,
  crimson woods, dripstone halls, the Hand Forest, the Skull Wastes, the Wither Rose Forest, and far to the west (X
  -1500) **the Astral**: islands over the void under a black sky.
- Places: the Soul Keepers' Keep (0, 0); **the Portal Hub** (0, -70): 20 signed portals to the important places;
  **the Hall of Ten Statues** (0, 40): walk past the statues and the air turns red, then step into the End portal to
  fall down **the Wormhole** through broken layers of the Overworld, Nether and End into **the Forge**, where Halastair
  waits by the sealed Forge Core (a ladder takes you back up); **the Ritual Castle** (-160, 0) with hanging cages, six
  trapped Withers under the roof and a gold block that makes the world stutter; **Respite** (170, 130) with a brewing
  tower, a lava lake and the Deep Quarries; **the Graveyard** (160, -150) with broken bridges; **OathBinder's
  Stronghold** (-150, -190), a life-sized chessboard with lava traps; and in the Astral **the Void Trials** (three
  escape-room castles joined by glass bridges) leading to **the Citadel**, the Scholars' library at X -2000.
- Settings (`config/fracture-smp.json`): `worldTravelForEveryone` (if false, only ops can use the commands) and
  `underworldOnlySoulKeepersBuild`.
- Story chapters 8 (The Far Lands) and 13 (The Underworld) are played in these worlds.
- Updating from 2.5.0: the old Far Lands and Underworld chunks keep their old look. To get the new ones everywhere,
  stop the server and delete `world/dimensions/fracture/` (only those two worlds are reset).

## Story mode

Play the Unstable SMP storylines as 13 chapters, alone or with friends: press **J** (the Story tab in the menu) or type `/story`. Pick who you are with
`/story characters` (yourself, Wemmbu, FlameFrags, Spoke, ParrotX2, Eggchan or JumperWho; heroes get their gear for
the chapter and your own items come back after). Chapters have talking, quests, choices that change later chapters,
fights against bots in faction kits, and orbital strikes. Friends near you join when you press Play; others click
Join. In a story fight you are knocked out instead of dying (no items lost); if everyone is knocked out the fight
starts again. Chapters happen at the Unstable builds when the server has them; without the builds they happen at
open spots out in the Overworld.

### Fight Simulator

Replay 43 big Unstable SMP fights: `/simulate` (or the **Fight Simulator** switch in the Story tab). There are 1v1
duels (Wemmbu vs FlameFrags, the Tournament Final, Jaden_MAN, Eggchan, Lakerek, JamatoP vs Spoke, Saparata vs ParrotX2
at Spawn, Wemmbu vs Spoke in the End, TheobaldTheBird vs the_Oroboros, ParrotX2 vs Wifies...), boss fights (the Warden,
the Chungies, NULL Wraiths, Clown Pierce, Mistrul, TheGodOfWar) and army battles with waves (2 vs 1000, the LAW HQ,
Prison Breakout, Fort Feather, the Zam Invasion, the Mafia Raid, Purgatory).

New in 2.9: 20 more fights from the wiki's list of battles. The LAW wars (the Battle for the Great Sea, the Six Day
Battle at the Northern Council, Spoke at the Capital City gates), Capital City (Boosfer's bandit raid, the Royal
Betrayal), the Civil War (Arachn1d's backstab), the Invisible Mafia war (the Siege of the End Civilization, the Fall of
the Square and Far Lands Civilizations, the Mafia Spawn Prison, the Stasis Chambers), the Dimensional War (Nether vs
Overworld, Highwater City I and II, Newtopia) and the Great Farm War.

- `/simulate play <fight>` opens a lobby in chat. Click **[Pick]** to choose your side and fighter; other players get
  a **[Join]** button and can take the other fighters, even on the other side. Bots play everyone nobody picked.
- The host picks Easy, Normal, Hard or Insane and presses **[START]**. Bosses fight one level harder.
- You get the fighter's kit; your own items, XP and place come back after (also if you log out or the server stops).
  You are knocked out instead of dying, and there is no friendly fire on your side.
- Win to earn stars (1 on Easy, 2 on Normal, 3 on Hard or Insane) and 40 coins for each new star. 10 minutes per
  fight, up to 3 fights at once on a server.

The story is in `src/story/`. Build without it with `./gradlew build -PnoStory`.
