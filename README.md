# Kuzey Arcade

Over 75 browser games, learning apps and little tools, made with Claude. Every game has awards and
uses your own avatar, and the site works offline once you've opened it.

- **Play:** https://kuzeyarcade.fun (also at https://kuzeyozer1.github.io/kuzey-arcade2/)
- **Install it like an app:** Safari: Share → Add to Home Screen. Chrome: ⋮ → Install app.
- English and Turkish: the language switch on the home page translates the site.

## 🆕 MEGA games
| Game | File | What it is |
|---|---|---|
| Last Stand | `survive.html` | Survival tower defense: build turrets by day, survive monster nights, bosses every 5 nights. |
| Platform Peril | `peril.html` | Endless platformer with your avatar: double-jump, dash, stomp enemies. |
| Boss Rush | `bossrush.html` | A gauntlet of 6 giant bullet-storm bosses with upgrades between fights. |
| Dungeon Depths | `depths.html` | Roguelike dungeon crawler with blessings, bosses every 5 floors and permanent Powers. |
| Orbital Siege | `starsiege.html` | Space shooter: 8 sectors, 8 bosses, 8 ships to buy and paint. |
| Turbo Trails | `turbotrails.html` | Top-down racing: 15 tracks, 5 cups, 12 cars, ghosts. |
| Ironhold | `bastion.html` | Tower defense with 8 towers, a hero in your avatar and 16 battlefields. |
| Laser Labyrinth | `laser.html` | Light puzzles with mirrors and colours, plus a level maker. |
| Mini Golf World | `minigolf.html` | 54 holes in 6 courses, up to 4 players, hole builder. |
| Goal Rush | `goalrush.html` | Arcade 4-a-side football: cup, league, 2 players, penalties. |
| Pixel Peaks | `pixelpeaks.html` | Platformer: 5 worlds, 35 levels, 5 bosses, level maker. |
| Crypt Crawler | `crypt.html` | Dungeon adventure, different every time: 6 heroes, pets, shops. |
| Little Farmstead | `farm.html` | Farming: crops, seasons, animals, cooking, fishing, festivals. |
| Gear Works | `gearworks.html` | Factory builder: belts, smelting, robots, 20 missions. |
| Sky Raiders | `skyraiders.html` | Side-scrolling plane shooter with 6 bosses. |
| Mech Maze | `roborampart.html` | Tower defense where you build the maze. |
| Neon Swarm | `neonswarm.html` | Twin-stick arena shooter: 30 waves, upgrade cards. |
| Tank Commander | `tankcommander.html` | Top-down tank battles: 15 missions, boss tanks. |
| Castle Siege | `castlesiege.html` | Lane defense against goblin armies. |
| Galaxy Guardian | `galaxyguardian.html` | Arcade space shooter: 40 stages in 4 galaxies. |
| Horde Night | `monstersurvivors.html` | Your weapons fire by themselves: survive 10 minutes. |
| Gem Cascade | `gemcascade.html` | Match-3 puzzle: 60 levels, special gems, Zen mode. |
| Ninja Run | `ninjarun.html` | Endless runner through 4 worlds. |
| Beat Blaster | `beatblaster.html` | Rhythm game with 12 songs the game composes itself. |
| Pinball Planet | `pinballplanet.html` | Real pinball physics on 3 tables. |
| Card Quest | `cardquest.html` | Deck-building card battle adventure. |

Most games have a shop where you buy and sell ships, cars or outfits, plus a Daily challenge and Endless mode.

## More games and worlds
- `kuzeytown.html`: **Kuzey World**, a whole town with 15 places, decorating, hidden gifts and a secret space station.
- `craft.html`: **Kuzey Cubes**, a 3D block world (survival or creative, monsters, farming, Elemental ores). Uses three.js 0.160.0 from jsDelivr.
- `voidbridge.html`: **Void Bridge**, Sky Battle seen from above: loot, bridge across the void, knock bots off.
- `blockbreakout.html`: **Block Breakout**, escape Rock Bottom Prison by mining and ranking up A to Z. Has a Bedrock version (`blockbreakout-prison.mcworld` / `.mcaddon`).
- `bandit.html`: **Pine Lake Bandit**, an open-world raccoon adventure.
- `snake.html`: **Neon Snake Rush**, 20 mazes, time trial, skins.
- `temples.html`: **Five Temples**, a boss rush through the five temples of the Elementals mod.
- `stack.html` (Tower Stack), `dodger.html` (Space Dodger), `words.html` (Word Detective, Turkish or English), `giftrush.html` (Gift Rush).
- `bonjourparis.html`: **Bonjour Paris**, Paris games and French words, with a Minecraft add-on (`paris-pack*.mc*`).
- `snake-arena.html` and `app-forge.html`: live multiplayer and AI app making only work inside Claude; solo play and saved apps work here.

## Apps in their own folders
Folders with their own `sw.js` and `manifest.webmanifest` can be added to the home screen as separate apps.

| Folder | App |
|---|---|
| `reader/` | **Kuzey Reader**: a Kindle-style reader with 90+ books (`reader/books/*.json`, listed in `catalog.json`), highlights, notes and fonts. Only books that are free to share worldwide go in: the author must have died more than 70 years ago, because Turkey and Europe protect books for 70 years after the author's death (the USA is shorter). *Winnie-the-Pooh* (A. A. Milne) can come back from 1 January 2027 and *The Book of Wonder* (Lord Dunsany) from 1 January 2028; both are in git history. Leave out Project Gutenberg's licence text and name. |
| `bookclub/` | **Kuzey Book Club**: search books (Open Library), read summaries (Wikipedia), share a club shelf, pick, meeting date, ratings and notes. Clubs are stored in Supabase. |
| `fll/` | **FLL Pit Crew**: a FIRST LEGO League BIOGLOW (2026–2027) team app: match timer, live scorer, practice-run log, run planner, Innovation Project notes, checklist and judge questions. Teams share through Supabase; `fll/kurulum.html` is a Turkish setup guide for the teacher. |
| `yazili/` | **Yazılı Planı**: a study plan for the 5th grade 1st term written exams, with quizzes, flashcards and listening practice. The questions and plan are the `SETS` and `DAYS` lists at the top of `yazili/index.html`. |
| `blockpeek/` | **Block Peek**: open Minecraft `.mcworld` / `.mcaddon` files and walk around them in 3D. |
| `english/` | **Kuzey English Class**: lessons for our Compass units, with board, team game and tablet modes. |
| `learn/` | **Learn to Code**: 18 HTML, CSS and JavaScript lessons with a live editor. |
| `ai/` | **Kuzey Helper**: a built-in helper for math, units, facts and arcade questions; works offline. |
| `fun/` | **Pocket Universe**: planets, comets, suns and black holes, with 9 secret discoveries. |
| `unstable/` | **Unstable SMP** fan page: newest episodes from YouTube. |

## Labs & Tools
| File | Tool |
|---|---|
| `pixel.html` | Pixel Studio: pixel art with pen, fill and mirror mode. |
| `beats.html` | Beat Maker: a 16-step drum machine. |
| `piano.html` | Piano: two octaves, 5 sounds, recording and song lessons. |
| `elements.html` | Element Explorer: all 118 elements with Turkish names. |
| `codes.html` | Secret Codes: Morse, Caesar cipher, binary, emoji alphabet. |
| `timer.html` | Study Timer: Pomodoro, countdown and stopwatch. |
| `convert.html` | Unit Converter. |
| `weather.html` | Weather: live, next 24 hours and 7 days. |
| `fractal.html` | Fractal Explorer: zoom into the Mandelbrot set. |
| `illusions.html` | Illusion Lab: 8 optical illusions. |
| `kaleido.html` | Kaleidoscope Paint. |
| `typing.html` | Typing Trainer in English or Turkish. |
| `cards.html` | Flashcards: tricky cards come back more often. |
| `mathgym.html` | Times Table Gym. |
| `planner.html` | Homework Planner with streaks. |
| `picker.html` | Decision Kit: wheel, dice, coin, teams. |
| `flags.html` | World Flags: 130 countries and a quiz. |
| `voice.html` | Voice Changer. |
| `qr.html` | QR Code Maker. |
| `flipbook.html` | Flipbook Animator. |

Other pages: `space.html` (Planet Lab), `sosyal.html` (Sosyal Bilgiler quiz), `elementals.html` (website for the
Elementals mod), `minecraft/` (Food Vending Machine `.litematic` schematics for Java 1.21.1).

## Your profile and the arcade hub
- `profile/`: your profile. `membership/`: the Free / Pro / Premium plans. `designer/`: Avatar Designer. `leaderboards/`: weekly boards. `gallery/`: shared art.
- `parents/`: For Parents page with time limits. `stats/`: admin page (only for accounts in `kz_admins`):
  announcements, password resets, moderation, shared-level approval and score limits.

## Playing together
- **Featured banner** on the home page: the Community Boss, the game of the week, the season pass and any event.
- **Community Boss:** one boss a week that everyone fights together. Every minute you play any game hits it,
  and a new weekly best score hits it for 25 (at most 150 a day per player). When it is beaten, everyone who
  helped gets 60 🪙 and a badge; the biggest hitter gets 40 more. A new boss starts every Monday by itself.
- **Friends playing now:** the home page shows which friends are online and what they're playing, with a Join button.
- **Challenges:** 🔔 → Challenge a friend sends your best score this week; they get a note, and you get one when they beat it.
- **Shared levels:** the level makers in Laser Labyrinth, Pixel Peaks and Mini Golf World have 🌍 Share online and
  📂 Friends' levels. Friends see shared levels at once; everyone else only after the owner approves them on the admin page.
- **Season pass:** a new season every month. Coins earned that month are season XP; 10 tiers of coins, a title and a
  season-only frame. The Pro track is shown as "coming soon".
- **Celebrations:** confetti for a new badge, a finished daily challenge or a reward, and coins that fly to your coin counter.
  All animations stop when the device asks for reduced motion.

## How the code fits together
Every page is plain HTML, CSS and JavaScript. There is nothing to build.

| File | What it does |
|---|---|
| `kit.js` | Shared by every game: profile and avatar, sound effects, particles and screen shake, best scores, achievements, touch joystick, pop-ups and pause button. It also gives every game with the arcade menu layout (`#sMenu` with a `.btn.main`) the shared title screen: the game's own colour, a big glowing play button and round icon buttons for sound, help, records and awards. |
| `account.js` | Accounts: several players on one device, cloud log-in that syncs progress between devices, friends and live multiplayer. Loads `hub.js`. |
| `hub.js` | Coins and shop, daily challenge and streak, badges, weekly leaderboards, notifications and safe chat, gallery sharing, parent time limits, seasonal events, the season pass, Community Boss hits, challenges, "who's playing now" and the shared-level browser. |
| `home.js` | Home page only: the featured banner, friends playing now, the season pass panel and the tab bar on phones. |
| `look.js` | The avatar character system (`window.KZLOOK`): parts, colours and free / premium / pro tiers. |
| `lang.js` | English / Turkish switch: swaps English text for the Turkish in its list, including pop-ups. |
| `cats.js` | Category buttons and search on the home page. Add each new game to a category here. |
| `supabase.js` | A local copy of the Supabase client, loaded only when multiplayer is needed. |
| `sw.js` | The service worker that caches the site for offline play. |
| `hubpages.css`, `lab.css` | Styles for the hub pages and the Labs & Tools. |

Progress is saved in `localStorage` on the device. When you log in, it is also stored online so it follows you.

## Online database (Supabase)
The site uses one Supabase project. The key in the code is the **publishable** key, which is safe to be
public: the database only lets it call the `kz_*` functions. Never put the secret / service_role key in the site.

- `supabase-setup.sql`: accounts, sessions, friends and game invites.
- `supabase-systems.sql`: scores and leaderboards, player cards, messages, gallery and stars, admins and stats.
- `supabase-social.sql`: who's playing now, the Community Boss, rewards, challenges, shared levels and score limits
- `supabase-membership.sql`: Pro/Premium memberships (`kz_memberships`), Founding Member numbers and the admin tools. Plan and launch checklist: `premium-ideas.md`
  (anti-cheat: a per-game highest score set on the admin page, and at most one new best per game every 5 seconds).
- `fll/supabase-setup.sql`: FLL teams (`groups`, `members`, `items`) and book clubs (`bc_*`).
- `supabase-setup.html`: a page with the SQL and a COPY button. Run it in the Supabase SQL editor after the SQL changes.

## Minecraft projects
These are built by GitHub Actions; each push to their folder puts the newest jar on the Releases page.

- `kuzeycraft-plugin/`: **KuzeyCraft**, a Paper 1.21.1 plugin with Sky Battle, Survival Games, Spleef, TNT Run, Parkour,
  Prison and a daily prize wheel. Needs Java 21. Workflow: `.github/workflows/kuzeycraft.yml`.
- `unstable-freeplay/`: **Unstable SMP: Free Play**, a fan-made Fabric mod for Minecraft 1.21.11 with factions, jail,
  coins and shops, bosses and quests, and (1.1) jobs, daily rewards, homes, server events and leaderboards. See its own README. Workflow: `.github/workflows/unstable-freeplay.yml`.
- `fracture-smp/`: **Fracture SMP**, an original Fabric mod for Minecraft 1.21.11 with 7 orbital cannons, PvP bots
  with any name, 12 SMP modes, 18 kits, coins, quests, bounties, cosmetics, events, homes/TPA and a 16-tab control menu (press M).
  Download page: `fracture/`. See its own README. Workflow: `.github/workflows/fracture-smp.yml`.

## Publishing
- **GitHub Pages** publishes this folder to kuzeyarcade.fun about 30 to 90 seconds after a pull request is merged to `main`.
- `CNAME` tells GitHub Pages to use the kuzeyarcade.fun domain.
- `netlify.toml` is only used if this folder is also deployed on Netlify. Netlify does not publish kuzeyarcade.fun.

## Rules when changing the site
1. **Bump `VERSION` in `sw.js`** whenever a file changes, so installed copies pick up the update. Add new files to its `FILES` list.
   The folder apps (`reader/`, `bookclub/`, `fll/`, `yazili/`) have their own `sw.js` with their own version.
2. A new game needs: its card in `index.html`, a category in `cats.js`, its file in `sw.js`, its name in `GAMES` in `hub.js`
   (for leaderboards, challenges and the boss), and Turkish text in `lang.js`.
3. Use `kit.js` for scores, sounds and awards so the game joins the rest of the arcade.
4. Batch small changes into one pull request, so installed copies only have to update once.

## Plans
`premium-ideas.md` lists ideas for Premium and Pro memberships. Nothing is paid yet:
`KZLOOK.FREE_FOR_NOW = true` in `look.js` keeps everything free.
