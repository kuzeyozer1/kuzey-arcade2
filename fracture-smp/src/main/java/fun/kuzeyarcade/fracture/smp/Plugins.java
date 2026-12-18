package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

/**
 * Server plugins: the always-there features that real SMP servers run as plugins
 * (land claims, clans, an auction house, crates, legendary weapons...). Each one can be switched off.
 */
public final class Plugins {
    private Plugins() {}

    public enum Plugin {
        LEGENDARY_WEAPONS("Legendary Weapons", "Gear", "fracture-smp:stormcaller",
            "Six one-of-a-kind weapons with special powers. Each can be forged only ONCE on the whole server, so whoever holds one becomes a target. Ingredients are in the Recipe Journal.",
            "/forge <weapon>  ·  /journal"),
        LAND_CLAIMS("Land Claims", "Protection", "minecraft:white_banner",
            "Claim chunks of land. Nobody else can break, build, open chests or hurt animals there. People you trust and your clanmates are allowed in.",
            "/claim  ·  /unclaim  ·  /claim show  ·  /claim buy"),
        CLANS("Clans", "Social", "minecraft:shield",
            "Start a clan with its own coloured tag in chat. Clanmates can't hurt each other and can build on each other's land.",
            "/clan create <name> <TAG>  ·  /clan invite <player>  ·  /clan join <name>"),
        AUCTION_HOUSE("Auction House", "Economy", "minecraft:gold_ingot",
            "Sell the item in your hand for coins. Anyone can buy it, even while you're offline, and the coins go straight to you.",
            "/ah  ·  /ah sell <price>"),
        CRATES("Crates", "Economy", "minecraft:trial_key",
            "Open Common, Rare and Legendary crates for random loot. Get a free Common key every day, or buy keys with coins.",
            "/crate  ·  /crate open <crate>  ·  /crate free"),
        VEIN_MINER("Vein Miner", "Quality of life", "minecraft:diamond_ore",
            "Sneak while you mine an ore with a pickaxe to break the whole vein at once. Fortune and Silk Touch still work.",
            "Sneak + mine an ore"),
        TIMBER("Timber", "Quality of life", "minecraft:oak_log",
            "Chop a tree's log with an axe and the whole tree comes down. Sneak to chop one log at a time. Builds are safe: it only fells trees with leaves.",
            "Chop a log with an axe"),
        PLAYER_HEADS("Player Heads", "PvP", "minecraft:player_head",
            "When a player kills another player, the victim drops their head as a trophy.",
            "Win a fight"),
        DRAGON_EGG("Dragon Egg Power", "PvP", "minecraft:dragon_egg",
            "Whoever carries the Dragon Egg gets Strength, Regeneration and 4 extra hearts. But they glow, and everyone is told who has it.",
            "Carry the Dragon Egg"),
        SIT("Sit", "Quality of life", "minecraft:oak_stairs",
            "Sit down anywhere with /sit, or right-click a stair with an empty hand. Jump or sneak to stand up.",
            "/sit"),
        ENDER_CHEST("Portable Ender Chest", "Quality of life", "minecraft:ender_chest",
            "Open your ender chest from anywhere.",
            "/ec");

        public final String title, category, icon, desc, how;
        Plugin(String title, String category, String icon, String desc, String how) {
            this.title = title; this.category = category; this.icon = icon; this.desc = desc; this.how = how;
        }

        public static Plugin parse(String s) {
            for (Plugin p : values()) if (p.name().equalsIgnoreCase(s) || p.title.replace(" ", "").equalsIgnoreCase(s.replace("_", ""))) return p;
            return null;
        }
    }

    public static boolean on(Plugin p) { return !Config.I.pluginsOff.contains(p.name()); }

    public static String toggle(MinecraftServer server, Plugin p, boolean enable) {
        if (enable == on(p)) return p.title + " is already " + (enable ? "on" : "off") + ".";
        if (enable) Config.I.pluginsOff.remove(p.name()); else Config.I.pluginsOff.add(p.name());
        Config.save();
        for (ServerPlayerEntity pl : server.getPlayerManager().getPlayerList()) {
            Msg.toast(pl, (enable ? "▶ Plugin ON: " : "■ Plugin OFF: ") + p.title, enable ? p.how : "This plugin was switched off.", p.icon);
            Msg.sound(pl, enable ? SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value() : SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.8f, enable ? 1.4f : 0.8f);
        }
        if (p == Plugin.DRAGON_EGG && !enable) for (ServerPlayerEntity pl : server.getPlayerManager().getPlayerList()) Gameplay.clearEgg(pl);
        return null;
    }

    /** Shown when someone uses a plugin that is switched off. */
    public static String off(Plugin p) { return on(p) ? null : p.title + " is switched off on this server."; }
}
