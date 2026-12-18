package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** The server plugins. All on by default; ops switch them in /plugin or the menu. */
public final class Plugins {
    private Plugins() {}

    public enum Plugin {
        LEGENDARY_WEAPONS("Legendary Weapons", "Combat", Material.NETHERITE_SWORD, "Six one-of-a-kind weapons with abilities. Only one of each can exist on the server.", "/forge or Menu → Forge. Right-click to use the ability."),
        LAND_CLAIMS("Land Claims", "Protection", Material.GRASS_BLOCK, "Claim chunks so nobody can break, build or open chests there. 9 free chunks, more for coins.", "/claim, /unclaim, /claim trust <player>, /claim show"),
        CLANS("Clans", "Social", Material.WHITE_BANNER, "Make a clan with a tag and colour. Clanmates can't hurt each other and share claims and a bank.", "/clan create <name> <TAG>, /clan invite, /clan join"),
        AUCTION_HOUSE("Auction House", "Economy", Material.GOLD_BLOCK, "Sell items to other players for coins, even while you're offline.", "/ah, /ah sell <price>"),
        CRATES("Crates", "Economy", Material.CHEST, "Common, Rare and Legendary crates with a spinning reel. A free common key every 20 hours.", "/crate"),
        VEIN_MINER("Vein Miner", "Gameplay", Material.DIAMOND_ORE, "Sneak while mining an ore with a pickaxe to mine the whole vein.", "Sneak + mine an ore"),
        TIMBER("Timber", "Gameplay", Material.OAK_LOG, "Chop the bottom log of a tree with an axe and the whole tree falls.", "Chop a log (don't sneak)"),
        PLAYER_HEADS("Player Heads", "Gameplay", Material.PLAYER_HEAD, "Players drop their head when another player kills them.", "Kill a player"),
        DRAGON_EGG("Dragon Egg Power", "Gameplay", Material.DRAGON_EGG, "Whoever carries the dragon egg gets Strength, Regeneration and 4 extra hearts, but glows for everyone.", "Carry the egg"),
        SIT("Sit", "Fun", Material.OAK_STAIRS, "Right-click stairs or a slab with an empty hand to sit down.", "/sit or right-click stairs"),
        ENDER_CHEST("Portable Ender Chest", "Fun", Material.ENDER_CHEST, "Open your ender chest anywhere.", "/ec"),
        KITS("Kits", "Economy", Material.IRON_CHESTPLATE, "18 kits with cooldowns. Ops can make their own with /kit create.", "/kit"),
        HOMES("Homes & TPA", "Fun", Material.RED_BED, "Set homes, go to spawn and ask to teleport to friends.", "/sethome, /home, /spawn, /tpa <player>");

        public final String title, category, desc, how;
        public final Material icon;
        Plugin(String title, String category, Material icon, String desc, String how) { this.title = title; this.category = category; this.icon = icon; this.desc = desc; this.how = how; }

        public boolean on() { return !Store.I.pluginsOff.contains(name()); }

        public static Plugin parse(String s) {
            for (Plugin p : values()) if (p.name().equalsIgnoreCase(s) || p.title.equalsIgnoreCase(s.replace('_', ' ')) || p.name().replace("_", "").equalsIgnoreCase(s.replace("_", ""))) return p;
            return null;
        }
    }

    public static boolean on(Plugin p) { return p.on(); }

    public static void toggle(Plugin p) {
        boolean now = !p.on();
        if (now) Store.I.pluginsOff.remove(p.name()); else Store.I.pluginsOff.add(p.name());
        for (Player o : Bukkit.getOnlinePlayers()) {
            o.sendMessage(T.c(T.PREFIX + (now ? "<green>▶ Plugin ON: <white>" : "<red>■ Plugin OFF: <white>") + p.title));
            T.sound(o, now ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE, 0.5f, 1.3f);
        }
        Store.save();
    }
}
