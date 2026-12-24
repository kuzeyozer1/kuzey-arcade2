# Fracture SMP — Bedrock add-on

Fracture SMP for **Minecraft Bedrock** (iPad, iPhone, Android, Windows; consoles can join a
server on the same Wi-Fi as a LAN game). It is a behavior pack + resource pack written with
the stable Script API (`@minecraft/server` 2.10.0, `@minecraft/server-ui` 2.0.0), so it needs
no experimental toggles.

Website: https://kuzeyarcade.fun/fracture/ · Java versions: [`../fracture-smp`](../fracture-smp) (mod),
[`../fracture-paper`](../fracture-paper) (Paper plugin)

## Downloads

The workflow `.github/workflows/fracture-bedrock.yml` builds both files to the release
**Fracture SMP for Bedrock (newest)** (tag `fracture-bedrock-latest`):

- **`Fracture-Bedrock-Server.zip`** — a ready-to-run Bedrock Dedicated Server folder with the
  add-on installed. Unzip, double-click `start.bat` (Windows) or run `./start.sh` (Ubuntu); the
  official server is downloaded from minecraft.net the first time. Full steps are in
  `README - HOW TO USE.txt`.
- **`Fracture-SMP.mcaddon`** — the add-on alone. Open it to import it, then turn on both
  Fracture packs in a world's settings.

Build them yourself with `sh build.sh` (output in `dist/`).

## Playing

- Everyone gets a **Fracture Menu** book. Use it (or `/fm`, `/fracture menu`) for every feature.
- Operators pick modes in **Admin → Presets / SMP Modes / Server Plugins**.
- Powers: use your gem, Glitch Shard or Element Orb for ability 1; **sneak + use** for ability 2
  (or `/fracture ability 1|2`).

| What | Details |
|---|---|
| 12 SMP modes | Lifesteal, Last Life, One Heart, Gem Powers, Glitch Powers, Elemental SMP, Orbital Wars, Mace Wars, Bounty Hunters, Random Items, Manhunt, Trust Teams |
| Economy | Coins, shop, daily reward streak, 3 daily quests, 12 achievements, bounties, leaderboards |
| Kit rules | Admin → Kit rules: "Kits for everyone" (off = only operators) and "Kit replaces inventory" (on by default: inventory, armour and offhand are cleared first). Operators never wait for kit cooldowns. |
| Plugins (toggle) | Land Claims, Clans, Auction House, Crates, Legendary Weapons, Vein Miner, Timber, Player Heads, Homes/TPA, Kits |
| Items | 7 gems, Glitch Shard, Element Orb, Heart Crystal, Revive Beacon, Energy Shard, Reroll Token, Orbital Core, Crate Key, 6 legendary weapons |

Max hearts work through component groups `fracture:hearts_1` … `fracture:hearts_40` in
`entities/player.json` (a copy of the vanilla player with those groups added).

## Files

| Path | What |
|---|---|
| `packs/Fracture_BP/scripts/` | All game logic: `main.js` (events, timers), `menu.js` (forms), `commands.js` (`/fracture`, `/fm`), `modes.js`, `powers.js`, `economy.js`, `world.js` (claims, clans, kits, homes, vein/timber), `extras.js` (auction, crates, weapons, orbital strike), `store.js` (saving in world dynamic properties), `data.js` (all tables) |
| `tools/gen.py` | Regenerates the item JSON, recipes, textures, lang files, manifests and `player.json` |
| `server/` | The server template (start scripts, `server.properties`, the world's pack lists, README) |
| `build.sh` | Builds the server zip and the .mcaddon |

Data is saved in the world, so copying the `worlds/Fracture SMP` folder backs up everything.
