# Fracture SMP

An SMP toolkit mod for **Minecraft Java 1.21.11 (Fabric)**. It adds orbital cannons, PvP bots you can name anything, server events, homes and teleports, and a full control menu that opens with **M**.

Everything here is original: names, textures, structures and code.

![Orbitals tab](docs/menu-orbitals.png)
![Bots tab](docs/menu-bots.png)

## Install

1. Install **Fabric Loader 0.18+** for 1.21.11 and **Fabric API**.
2. Put `fracture-smp-1.0.0.jar` in the `mods` folder of the **server and every player's game**. The mod adds new items and mobs, so players without it can't join.
3. Start the game and press **M** in a world. You can change the key in Controls → Fracture SMP.

## The menu (M)

| Tab | What you can do |
|---|---|
| Home | Your stats (kills, K/D, bot kills, strikes, events won), quick buttons, who's online, Far Lands outposts |
| Bots | 3D preview, name ("?" for a random one), difficulty, weapon, armor, skin, team. Summon, squad, duel, bot builders. Live list with health and Here / Follow / Guard / Freeze / ✖ |
| Orbitals | 7 cannons with their own settings, a radar preview of where the TNT lands, cooldown bar, "Link rod" |
| Events | Free-for-all (shrinking storm ring), King of the Hill, Bot Boss Rush (10 waves). Join / leave; ops can open, start and stop |
| Leaderboards | Kills, bot kills, strikes, events won, deaths |
| Homes & TP | Set / go / delete homes, spawn, back, TPA and TPA-here to any player, accept / deny |
| Admin (ops) | Every server switch and number, item bans (click an icon to unban), remove bots, place structures |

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

## Commands

```
/menu  /fracture help
/bot summon <any name> [easy|normal|hard|insane]   /bot squad <n> [difficulty]
/bot set <bot> difficulty|weapon|armor|skin|team|mode <value>
/bot follow|guard|attack|freeze|unfreeze|tp|tpto|say|info|remove <bot>
/bot duel [difficulty] [weapon]   /bot list   /bot removeall (op)
/bot build <structure> [bots]     /bot build stop     /bot team join|leave
/orbital link [cannon]   /orbital set <key> <value>
/orbital give <player> <cannon> (op)  /orbital strike <pos> <cannon> (op)  /orbital toggle on|off (op)
/sethome /home /delhome /homes /spawn /setspawn (op) /back
/tpa /tpahere /tpaccept /tpdeny  /stats  /leaderboard [kills|botkills|strikes|events|deaths]
/event ffa|koth|bossrush|start|stop|addbots (op)   /event join|leave
/smp ban|unban <item>  /smp bans  /smp enchantlimit <enchant> <level>  /smp config <key> <value>
/smp structure list|place <name>  /smp reload  /smp save
```

## Your own structures

Save a build with a vanilla structure block, then copy the `.nbt` into `config/fracture-smp/structures/`. It shows up right away in `/smp structure list`. Bots can then build it block by block with `/bot build <name>`, and ops can place it instantly from the Admin tab.

Built-in structures: `pearl_cannon_360`, `orbital_outpost`, `pvp_arena`, `watchtower`.

## Config

All settings are in `config/fracture-smp.json` and can be changed live from the Admin tab or with `/smp config`. Defaults:
- Orbitals: enabled but op-only; 60 s cooldown; max 160 TNT per strike; 48-block spawn protection.
- Bots: 3 per player, 60 in total.
- Rules: combat log (15 s tag), death chests, 5 homes, 3 s teleport delay.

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
