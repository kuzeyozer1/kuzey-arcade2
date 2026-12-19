// All the game data: modes, powers, shop, kits, crates, quests, achievements, weapons, recipes.
// Item lists use [id, count, {enchantment: level}] or {cmd: "give command"} for potions.

export const MODES = {
  lifesteal: { name: "Lifesteal", cat: "Hearts & lives", icon: "textures/fracture/ui/heart_crystal", desc: "Kill a player to steal a heart. Die and lose one. At 0 hearts you become a spectator until a Revive Beacon brings you back. Withdraw hearts into Heart Crystals in the menu." },
  last_life: { name: "Last Life", cat: "Hearts & lives", icon: "textures/items/dye_powder_lime", desc: "Everyone has 3 lives. Your name turns green, yellow, then red. Red players may attack anyone and win a life back with a kill. 0 lives = spectator." },
  one_heart: { name: "One Heart", cat: "Hearts & lives", icon: "textures/blocks/flower_rose", desc: "Everyone has one single heart. One hit can end you. Dying makes you a spectator until revived." },
  gems: { name: "Gem Powers", cat: "Powers", icon: "textures/fracture/ui/gem_shadow", desc: "Every player carries a power gem (Ember, Gale, Vital, Stone, Tide, Fortune, Shadow) with a passive bonus and two abilities: use the gem, or sneak + use. Gems lose energy when you die." },
  glitch: { name: "Glitch Powers", cat: "Powers", icon: "textures/fracture/ui/glitch_shard", desc: "You get a random glitch power (Blink, Lag Spike, Clone, Gravity Bug, Packet Loss, Corrupt) on a Glitch Shard. It re-rolls when you die and every 30 minutes." },
  elemental: { name: "Elemental SMP", cat: "Powers", icon: "textures/fracture/ui/element_orb", desc: "Pick an element: Fire, Water, Earth, Air, Lightning or Ice. Each has a passive and two abilities on the Element Orb (use, or sneak + use)." },
  orbital: { name: "Orbital Wars", cat: "PvP chaos", icon: "textures/fracture/ui/orbital_core", desc: "Everyone gets an Orbital Core every 10 minutes: use it to drop a ring of TNT where you look. Every player kill drops another core." },
  mace: { name: "Mace Wars", cat: "PvP chaos", icon: "textures/items/mace", desc: "Everyone gets a mace and regular wind charges. Mace kills pay double coins." },
  bounty: { name: "Bounty Hunters", cat: "PvP chaos", icon: "textures/items/skull_skeleton", desc: "Every 15 minutes you get a secret target worth 150 coins. Kill streaks put a bounty on your own head." },
  random: { name: "Random Items", cat: "Party games", icon: "textures/items/bundle", desc: "Every minute every player gets a random item. Anything can drop!" },
  manhunt: { name: "Manhunt", cat: "Party games", icon: "textures/items/compass_item", desc: "Runners must beat the Ender Dragon. Hunters see an arrow and the distance to the nearest runner. An operator picks the runners." },
  trust: { name: "Trust Teams", cat: "Party games", icon: "textures/items/carrot_golden", desc: "Trust another player and if they trust you back, you can't hurt each other. Betray someone who trusts you and you become a Traitor with a bounty." },
};

export const PRESETS = [
  { id: "lifesteal", name: "Classic Lifesteal", desc: "Lifesteal + Bounty Hunters. The classic heart-stealing SMP.", modes: ["lifesteal", "bounty"] },
  { id: "gems", name: "Gem SMP", desc: "Gem Powers + Lifesteal + Trust Teams. Powers, hearts and alliances.", modes: ["gems", "lifesteal", "trust"] },
  { id: "chaos", name: "Chaos SMP", desc: "Glitch Powers + Orbital Wars + Mace Wars + Random Items. Pure chaos.", modes: ["glitch", "orbital", "mace", "random"] },
  { id: "elements", name: "Elemental Wars", desc: "Elemental SMP + Last Life + Bounty Hunters.", modes: ["elemental", "last_life", "bounty"] },
  { id: "hardcore", name: "Hardcore", desc: "One Heart + Trust Teams. One hit and you're out.", modes: ["one_heart", "trust"] },
  { id: "off", name: "Plain Survival", desc: "Every mode off. Just the plugins and you.", modes: [] },
];

export const PLUGINS = {
  claims: { name: "Land Claims", icon: "textures/blocks/grass_side_carried", desc: "Claim chunks so nobody else can break, build or open chests there." },
  clans: { name: "Clans", icon: "textures/items/banner_pattern", desc: "Clans with a tag over your head, a clan bank and no friendly fire." },
  auction: { name: "Auction House", icon: "textures/items/emerald", desc: "Sell what you hold for coins. Buyers pay you even when you're offline." },
  crates: { name: "Crates", icon: "textures/fracture/ui/crate_key", desc: "Common, Rare and Legendary crates with a prize spin. One free key a day." },
  legendary: { name: "Legendary Weapons", icon: "textures/fracture/ui/stormcaller", desc: "Six weapons, only one of each per server." },
  vein: { name: "Vein Miner", icon: "textures/items/diamond_pickaxe", desc: "Sneak and mine an ore to break the whole vein." },
  timber: { name: "Timber", icon: "textures/items/diamond_axe", desc: "Chop the bottom log to fell the whole tree." },
  heads: { name: "Player Heads", icon: "textures/items/skull_steve", desc: "Player kills drop a trophy head." },
  homes: { name: "Homes & TPA", icon: "textures/items/bed_red", desc: "Up to 3 homes, /spawn and teleport requests." },
  kits: { name: "Kits", icon: "textures/items/iron_sword", desc: "18 kits with cooldowns." },
};

// ---------------------------------------------------------------- powers
export const GEMS = {
  ember: { name: "Ember", color: "§c", passive: "Fire Resistance", effect: ["fire_resistance", 0], a1: "Flame Dash", a2: "Inferno Ring", cd: [12, 30] },
  gale: { name: "Gale", color: "§f", passive: "Speed I", effect: ["speed", 0], a1: "Updraft", a2: "Cyclone", cd: [10, 28] },
  vital: { name: "Vital", color: "§a", passive: "Regeneration (slow)", effect: null, a1: "Mend", a2: "Life Drain", cd: [20, 35] },
  stone: { name: "Stone", color: "§7", passive: "Resistance I", effect: ["resistance", 0], a1: "Bulwark", a2: "Quake", cd: [25, 30] },
  tide: { name: "Tide", color: "§9", passive: "Water Breathing + Dolphin speed", effect: ["water_breathing", 0], a1: "Riptide Surge", a2: "Whirlpool", cd: [10, 30] },
  fortune: { name: "Fortune", color: "§6", passive: "Luck + Haste I", effect: ["haste", 0], a1: "Midas", a2: "Jackpot", cd: [40, 300] },
  shadow: { name: "Shadow", color: "§5", passive: "Night Vision", effect: ["night_vision", 0], a1: "Vanish", a2: "Shadow Step", cd: [30, 15] },
};
export const GLITCHES = {
  blink: { name: "Blink", a1: "Blink", a2: "Rewind", cd: [6, 25] },
  lag: { name: "Lag Spike", a1: "Freeze", a2: "Rubber Band", cd: [20, 20] },
  clone: { name: "Clone", a1: "Clones", a2: "Swap", cd: [40, 10] },
  gravity: { name: "Gravity Bug", a1: "Float", a2: "Slam", cd: [20, 20] },
  packet: { name: "Packet Loss", a1: "Blackout", a2: "Desync", cd: [25, 15] },
  corrupt: { name: "Corrupt", a1: "Wither Touch", a2: "Corruption", cd: [15, 35] },
};
export const ELEMENTS = {
  fire: { name: "Fire", color: "§c", passive: "Fire Resistance", effect: ["fire_resistance", 0], a1: "Fireball", a2: "Firestorm", cd: [6, 30] },
  water: { name: "Water", color: "§9", passive: "Water Breathing", effect: ["water_breathing", 0], a1: "Tidal Push", a2: "Healing Rain", cd: [10, 40] },
  earth: { name: "Earth", color: "§2", passive: "Resistance I", effect: ["resistance", 0], a1: "Rock Wall", a2: "Earthquake", cd: [15, 30] },
  air: { name: "Air", color: "§f", passive: "No fall damage + Speed", effect: ["speed", 0], a1: "Gust Jump", a2: "Tornado", cd: [8, 30] },
  lightning: { name: "Lightning", color: "§e", passive: "Haste I", effect: ["haste", 0], a1: "Bolt", a2: "Thunderstorm", cd: [10, 45] },
  ice: { name: "Ice", color: "§b", passive: "Slow enemies you hit", effect: null, a1: "Frost Shot", a2: "Blizzard", cd: [8, 35] },
};

// ---------------------------------------------------------------- economy
export const SHOP = [
  { id: "gapple", name: "Golden Apple x4", cat: "Combat", icon: "textures/items/apple_golden", price: 120, give: [["golden_apple", 4]] },
  { id: "egapple", name: "Enchanted Golden Apple", cat: "Combat", icon: "textures/items/apple_golden", price: 900, give: [["enchanted_golden_apple", 1]] },
  { id: "totem", name: "Totem of Undying", cat: "Combat", icon: "textures/items/totem", price: 600, give: [["totem_of_undying", 1]] },
  { id: "pearls", name: "Ender Pearl x8", cat: "Combat", icon: "textures/items/ender_pearl", price: 160, give: [["ender_pearl", 8]] },
  { id: "wind", name: "Wind Charge x16", cat: "Combat", icon: "textures/items/wind_charge", price: 140, give: [["wind_charge", 16]] },
  { id: "mace", name: "Mace", cat: "Combat", icon: "textures/items/mace", price: 1500, give: [["mace", 1]] },
  { id: "arrows", name: "Arrow x64", cat: "Combat", icon: "textures/items/arrow", price: 60, give: [["arrow", 64]] },
  { id: "crystals", name: "End Crystal x8", cat: "Combat", icon: "textures/items/end_crystal", price: 400, give: [["end_crystal", 8]] },
  { id: "heart", name: "Heart Crystal", cat: "Special", icon: "textures/fracture/ui/heart_crystal", price: 2500, give: [["fracture:heart_crystal", 1]] },
  { id: "revive", name: "Revive Beacon", cat: "Special", icon: "textures/fracture/ui/revive_beacon", price: 4000, give: [["fracture:revive_beacon", 1]] },
  { id: "shard", name: "Energy Shard", cat: "Special", icon: "textures/fracture/ui/energy_shard", price: 900, give: [["fracture:energy_shard", 1]] },
  { id: "reroll", name: "Reroll Token", cat: "Special", icon: "textures/fracture/ui/reroll_token", price: 3000, give: [["fracture:reroll_token", 1]] },
  { id: "core", name: "Orbital Core", cat: "Special", icon: "textures/fracture/ui/orbital_core", price: 750, give: [["fracture:orbital_core", 1]] },
  { id: "claim", name: "+1 Claim Chunk", cat: "Special", icon: "textures/blocks/grass_side_carried", price: 300, claim: true },
  { id: "diamonds", name: "Diamond x8", cat: "Resources", icon: "textures/items/diamond", price: 400, give: [["diamond", 8]] },
  { id: "netherite", name: "Netherite Ingot", cat: "Resources", icon: "textures/items/netherite_ingot", price: 1800, give: [["netherite_ingot", 1]] },
  { id: "xp", name: "Bottle o' Enchanting x32", cat: "Resources", icon: "textures/items/experience_bottle", price: 250, give: [["experience_bottle", 32]] },
  { id: "steak", name: "Steak x32", cat: "Resources", icon: "textures/items/beef_cooked", price: 50, give: [["cooked_beef", 32]] },
  { id: "rockets", name: "Firework Rocket x32", cat: "Resources", icon: "textures/items/fireworks", price: 120, give: [["firework_rocket", 32]] },
  { id: "shulker", name: "Shulker Box", cat: "Resources", icon: "textures/blocks/shulker_top_undyed", price: 700, give: [["undyed_shulker_box", 1]] },
  { id: "obsidian", name: "Obsidian x32", cat: "Resources", icon: "textures/blocks/obsidian", price: 150, give: [["obsidian", 32]] },
];

export const DAILY = [50, 75, 100, 150, 200, 300, 500];

export const QUESTS = {
  kill_player: { text: "Defeat %d players", goal: 2, reward: 150 },
  kill_mob: { text: "Slay %d hostile mobs", goal: 20, reward: 70 },
  mine: { text: "Mine %d blocks", goal: 150, reward: 60 },
  walk: { text: "Travel %d blocks", goal: 1500, reward: 60 },
  kit: { text: "Claim %d kits", goal: 2, reward: 40 },
  ability: { text: "Use powers %d times", goal: 15, reward: 70 },
  strike: { text: "Call %d orbital strike", goal: 1, reward: 80 },
  crate: { text: "Open %d crate", goal: 1, reward: 50 },
  vein: { text: "Vein-mine %d ores", goal: 30, reward: 60 },
  timber: { text: "Fell %d logs with Timber", goal: 40, reward: 60 },
  shop: { text: "Buy %d things in the shop", goal: 2, reward: 40 },
};

export const ACHIEVEMENTS = {
  first_blood: { name: "First Blood", desc: "Defeat your first player", reward: 100 },
  hunter: { name: "Hunter", desc: "Defeat 10 players", reward: 300 },
  slayer: { name: "Slayer", desc: "Slay 500 hostile mobs", reward: 300 },
  miner: { name: "Deep Miner", desc: "Mine 5,000 blocks", reward: 300 },
  rich: { name: "Rich", desc: "Hold 5,000 coins", reward: 200 },
  loyal: { name: "Loyal", desc: "Reach a 7-day daily streak", reward: 300 },
  hearty: { name: "Big Heart", desc: "Reach 20 hearts in Lifesteal", reward: 500 },
  clan: { name: "Chief", desc: "Create or join a clan", reward: 100 },
  landlord: { name: "Landlord", desc: "Own 9 claimed chunks", reward: 200 },
  merchant: { name: "Merchant", desc: "Sell an item on the auction house", reward: 100 },
  lucky: { name: "Lucky", desc: "Win an epic prize from a crate", reward: 300 },
  legend: { name: "Legend", desc: "Forge a legendary weapon", reward: 500 },
};

// ---------------------------------------------------------------- kits
const P = (n) => ({ protection: n });
export const KITS = [
  { id: "starter", name: "Starter", cat: "Survival", icon: "textures/items/stone_sword", cd: -1, desc: "Stone tools, leather armor and food to get going.",
    items: [["stone_sword"], ["stone_pickaxe"], ["stone_axe"], ["stone_shovel"], ["leather_helmet"], ["leather_chestplate"], ["leather_leggings"], ["leather_boots"], ["bread", 16], ["torch", 32], ["oak_log", 16]] },
  { id: "sword", name: "Sword", cat: "PvP", icon: "textures/items/diamond_sword", cd: 10, desc: "Classic sword fighting.",
    items: [["diamond_sword", 1, { sharpness: 3 }], ["diamond_helmet", 1, P(2)], ["diamond_chestplate", 1, P(2)], ["diamond_leggings", 1, P(2)], ["diamond_boots", 1, P(2)], ["golden_apple", 3], ["cooked_beef", 16]] },
  { id: "axe_shield", name: "Axe & Shield", cat: "PvP", icon: "textures/items/diamond_axe", cd: 10, desc: "Break shields, block hits.",
    items: [["diamond_axe", 1, { sharpness: 2 }], ["shield"], ["iron_helmet", 1, P(2)], ["diamond_chestplate", 1, P(1)], ["iron_leggings", 1, P(2)], ["diamond_boots", 1, P(1)], ["golden_apple", 2], ["cooked_beef", 16]] },
  { id: "mace", name: "Mace", cat: "PvP", icon: "textures/items/mace", cd: 60, desc: "Smash from the sky with wind charges.",
    items: [["mace", 1, { density: 3, wind_burst: 1 }], ["wind_charge", 16], ["diamond_chestplate", 1, P(2)], ["diamond_boots", 1, { feather_falling: 4 }], ["golden_apple", 2]] },
  { id: "crystal", name: "Crystal", cat: "PvP", icon: "textures/items/end_crystal", cd: 60, desc: "Crystal PvP: crystals, anchors, totems.",
    items: [["end_crystal", 16], ["obsidian", 32], ["respawn_anchor", 4], ["glowstone", 16], ["totem_of_undying", 2], ["diamond_chestplate", 1, { blast_protection: 4 }], ["diamond_leggings", 1, { blast_protection: 4 }], ["golden_apple", 4]] },
  { id: "netherite_pot", name: "Netherite Pot", cat: "PvP", icon: "textures/items/netherite_chestplate", cd: 60, desc: "Full netherite and strong potions.",
    items: [["netherite_sword", 1, { sharpness: 5, unbreaking: 3 }], ["netherite_helmet", 1, P(4)], ["netherite_chestplate", 1, P(4)], ["netherite_leggings", 1, P(4)], ["netherite_boots", 1, P(4)],
      { cmd: "give @s splash_potion 6 22" }, { cmd: "give @s potion 2 33" }, { cmd: "give @s potion 2 14" }, ["golden_apple", 4]] },
  { id: "potion_pvp", name: "Potion PvP", cat: "PvP", icon: "textures/items/potion_bottle_splash_heal", cd: 10, desc: "Diamond gear, lots of healing splashes.",
    items: [["diamond_sword", 1, { sharpness: 2 }], ["diamond_helmet", 1, P(2)], ["diamond_chestplate", 1, P(2)], ["diamond_leggings", 1, P(2)], ["diamond_boots", 1, P(2)], { cmd: "give @s splash_potion 12 22" }, { cmd: "give @s potion 2 14" }] },
  { id: "uhc", name: "UHC", cat: "PvP", icon: "textures/items/apple_golden", cd: 10, desc: "Gapples, lava, water and blocks.",
    items: [["diamond_sword", 1, { sharpness: 2 }], ["bow", 1, { power: 2 }], ["arrow", 32], ["golden_apple", 6], ["lava_bucket"], ["water_bucket"], ["cobblestone", 64], ["iron_chestplate", 1, P(2)], ["iron_leggings", 1, P(2)]] },
  { id: "archer", name: "Archer", cat: "Ranged", icon: "textures/items/bow_standby", cd: 10, desc: "Infinity bow and light armor.",
    items: [["bow", 1, { power: 4, infinity: 1, punch: 1 }], ["arrow", 1], ["chainmail_chestplate", 1, P(2)], ["leather_boots", 1, { feather_falling: 3 }], ["cooked_chicken", 16]] },
  { id: "trident", name: "Trident", cat: "Ranged", icon: "textures/items/trident", cd: 10, desc: "Loyalty to throw, riptide to fly in the rain.",
    items: [["trident", 1, { loyalty: 3, impaling: 3 }], ["trident", 1, { riptide: 3 }], ["turtle_helmet", 1, P(2)], ["iron_chestplate", 1, P(2)]] },
  { id: "crossbow", name: "Crossbow", cat: "Ranged", icon: "textures/items/crossbow_standby", cd: 10, desc: "Piercing bolts and firework shots.",
    items: [["crossbow", 1, { piercing: 4, quick_charge: 2 }], ["crossbow", 1, { multishot: 1 }], ["arrow", 64], ["firework_rocket", 16], ["iron_chestplate", 1, P(2)]] },
  { id: "builder", name: "Builder", cat: "Survival", icon: "textures/blocks/brick", cd: 60, desc: "Blocks, scaffolding and light.",
    items: [["stone_bricks", 64], ["oak_planks", 64], ["glass", 32], ["scaffolding", 32], ["lantern", 16], ["diamond_axe", 1, { efficiency: 3 }]] },
  { id: "miner", name: "Miner", cat: "Survival", icon: "textures/items/diamond_pickaxe", cd: 60, desc: "Fortune pick, light and food for a long dig.",
    items: [["diamond_pickaxe", 1, { efficiency: 4, fortune: 2, unbreaking: 2 }], ["torch", 64], ["cooked_porkchop", 24], ["water_bucket"], ["ladder", 32]] },
  { id: "farmer", name: "Farmer", cat: "Survival", icon: "textures/items/wheat", cd: 60, desc: "Seeds, bone meal and a good hoe.",
    items: [["diamond_hoe", 1, { efficiency: 3, fortune: 3 }], ["wheat_seeds", 32], ["carrot", 16], ["potato", 16], ["bone_meal", 32], ["water_bucket"]] },
  { id: "enchanter", name: "Enchanter", cat: "Survival", icon: "textures/blocks/enchanting_table_side", cd: 1440, desc: "Table, books, lapis and XP. Once a day.",
    items: [["enchanting_table"], ["bookshelf", 15], ["lapis_lazuli", 32], ["experience_bottle", 32], ["anvil"]] },
  { id: "orbital", name: "Orbital", cat: "Fun", icon: "textures/fracture/ui/orbital_core", cd: 1440, desc: "Two Orbital Cores for TNT strikes. Once a day.",
    items: [["fracture:orbital_core", 2], ["spyglass"], ["obsidian", 16]] },
  { id: "sky", name: "Sky", cat: "Fun", icon: "textures/items/elytra", cd: 60, desc: "Elytra, rockets and soft boots.",
    items: [["elytra"], ["firework_rocket", 32], ["diamond_boots", 1, { feather_falling: 4 }]] },
  { id: "chaos", name: "Chaos", cat: "Fun", icon: "textures/blocks/command_block_front_mipmap", cd: 10, desc: "Six totally random items. Good luck!", random: 6, items: [] },
];

// ---------------------------------------------------------------- crates
export const CRATES = {
  common: { name: "Common Crate", color: "§f", price: 250, icon: "textures/blocks/chest_front", prizes: [
    ["Iron Ingot x16", 18, [["iron_ingot", 16]]], ["Golden Apple x2", 14, [["golden_apple", 2]]], ["150 coins", 14, null, 150],
    ["Ender Pearl x4", 12, [["ender_pearl", 4]]], ["Steak x32", 14, [["cooked_beef", 32]]], ["Diamond x2", 9, [["diamond", 2]]],
    ["XP Bottle x16", 8, [["experience_bottle", 16]]], ["Unbreaking III Book", 6, [["enchanted_book", 1, { unbreaking: 3 }]]],
    ["Rare Key", 3, null, 0, "rare", true], ["Energy Shard", 2, [["fracture:energy_shard", 1]], 0, null, true]] },
  rare: { name: "Rare Crate", color: "§b", price: 700, icon: "textures/blocks/ender_chest_front", prizes: [
    ["Diamond x6", 16, [["diamond", 6]]], ["Golden Apple x6", 14, [["golden_apple", 6]]], ["600 coins", 12, null, 600],
    ["Mending Book", 10, [["enchanted_book", 1, { mending: 1 }]]], ["Netherite Scrap x2", 10, [["netherite_scrap", 2]]],
    ["Totem of Undying", 8, [["totem_of_undying", 1]]], ["Orbital Core", 8, [["fracture:orbital_core", 1]]], ["Shulker Box", 8, [["undyed_shulker_box", 1]]],
    ["Heart Crystal", 4, [["fracture:heart_crystal", 1]], 0, null, true], ["Reroll Token", 4, [["fracture:reroll_token", 1]], 0, null, true],
    ["Legendary Key", 2, null, 0, "legendary", true]] },
  legendary: { name: "Legendary Crate", color: "§6", price: 2000, icon: "textures/blocks/gilded_blackstone", prizes: [
    ["Netherite Ingot x2", 18, [["netherite_ingot", 2]]], ["3000 coins", 14, null, 3000], ["Enchanted Golden Apple", 14, [["enchanted_golden_apple", 1]]],
    ["Heart Crystal", 14, [["fracture:heart_crystal", 1]]],
    ["Crate God Sword", 10, [["netherite_sword", 1, { sharpness: 5, unbreaking: 3, mending: 1, fire_aspect: 2, looting: 3 }, "§6§lCrate God Sword"]], 0, null, true],
    ["Elytra", 8, [["elytra", 1]], 0, null, true], ["Mace", 6, [["mace", 1]], 0, null, true],
    ["Revive Beacon", 6, [["fracture:revive_beacon", 1]], 0, null, true], ["Reroll Token x2", 6, [["fracture:reroll_token", 2]], 0, null, true],
    ["Nether Star", 4, [["nether_star", 1]], 0, null, true]] },
};

// ---------------------------------------------------------------- legendary weapons
export const WEAPONS = {
  stormcaller: { name: "Stormcaller", color: "§e", ability: "Thunder Call", cd: 12, desc: "Calls 4 lightning bolts where you look (40 blocks).", hit: "20% chance to strike your target with lightning.", passive: "Speed I",
    cost: [["netherite_sword", 1], ["lightning_rod", 16], ["copper_block", 16], ["heart_of_the_sea", 1]] },
  frostbite: { name: "Frostbite", color: "§b", ability: "Frost Nova", cd: 15, desc: "Freezes everyone within 7 blocks: damage and Slowness IV.", hit: "Slows what you hit.", passive: "Resistance I",
    cost: [["netherite_sword", 1], ["blue_ice", 32], ["diamond_block", 2], ["powder_snow_bucket", 1]] },
  voidreaver: { name: "Voidreaver", color: "§5", ability: "Void Step", cd: 8, desc: "Blink 14 blocks forward.", hit: "Heals you a little on every hit.", passive: "Night Vision",
    cost: [["netherite_sword", 1], ["ender_eye", 16], ["crying_obsidian", 16], ["dragon_breath", 4]] },
  sunforge: { name: "Sunforge", color: "§6", ability: "Solar Slam", cd: 14, desc: "Slams the ground: launches and burns everyone within 6 blocks.", hit: "Sets your target on fire.", passive: "Fire Resistance",
    cost: [["netherite_axe", 1], ["blaze_rod", 32], ["magma_block", 32], ["gold_block", 4]] },
  tidecaller: { name: "Tidecaller", color: "§3", ability: "Tidal Rush", cd: 7, desc: "Sneak + use: rush forward and blast enemies away.", hit: "Extra damage in water or rain.", passive: "Water Breathing + Conduit Power",
    cost: [["trident", 1], ["prismarine_shard", 32], ["nautilus_shell", 4], ["heart_of_the_sea", 1]] },
  shadowfang: { name: "Shadowfang", color: "§8", ability: "Nightfall", cd: 20, desc: "Invisibility and speed for 6 seconds. Your next hit deals +6.", hit: "Blinds your target.", passive: "Speed I at night",
    cost: [["netherite_sword", 1], ["echo_shard", 8], ["wither_skeleton_skull", 1], ["sculk_catalyst", 2]] },
};

// ---------------------------------------------------------------- recipes (shown in the Recipe Book)
export const RECIPES = [
  { name: "Heart Crystal", icon: "textures/fracture/ui/heart_crystal", grid: ["Diamond Block", "Golden Apple", "Diamond Block", "Golden Apple", "Netherite Ingot", "Golden Apple", "Diamond Block", "Golden Apple", "Diamond Block"], use: "Use it to gain a max heart (Lifesteal)." },
  { name: "Revive Beacon", icon: "textures/fracture/ui/revive_beacon", grid: ["Heart Crystal", "Totem", "Heart Crystal", "Totem", "Beacon", "Totem", "Heart Crystal", "Totem", "Heart Crystal"], use: "Use it to bring back an eliminated player." },
  { name: "Energy Shard", icon: "textures/fracture/ui/energy_shard", grid: ["", "Amethyst Shard", "", "Amethyst Shard", "Echo Shard", "Amethyst Shard", "", "Amethyst Shard", ""], use: "Use it to give your gem +1 energy." },
  { name: "Reroll Token", icon: "textures/fracture/ui/reroll_token", grid: ["Energy Shard", "Emerald Block", "Energy Shard", "Emerald Block", "Gold Block", "Emerald Block", "Energy Shard", "Emerald Block", "Energy Shard"], use: "Use it to get a new gem, glitch or element." },
  { name: "Orbital Core", icon: "textures/fracture/ui/orbital_core", grid: ["TNT", "Nether Star", "TNT", "Nether Star", "Heavy Core", "Nether Star", "TNT", "Nether Star", "TNT"], use: "Use it to call an orbital TNT strike." },
  { name: "Fracture Menu", icon: "textures/fracture/ui/menu", grid: ["Amethyst Shard", "Book", "", "", "", "", "", "", ""], use: "Opens the Fracture menu. Everyone gets one free." },
];
