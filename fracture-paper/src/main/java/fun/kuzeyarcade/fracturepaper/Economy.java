package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Supplier;

/** Coins, shop, daily rewards, quests, achievements and bounties. */
public final class Economy {
    private Economy() {}

    // ================================================================ coins

    public static long coins(Player p) { return Store.I.profile(p).coins; }

    public static void add(Player p, long n, String why) {
        Profile pr = Store.I.profile(p);
        pr.coins += n;
        if (n != 0 && why != null) T.bar(p, (n > 0 ? "<gold>+" : "<red>") + n + " " + T.COIN + " <gray>" + why);
        checkAchievements(p);
    }

    public static boolean pay(Player p, long n) {
        Profile pr = Store.I.profile(p);
        if (pr.coins < n) return false;
        pr.coins -= n;
        return true;
    }

    public static String send(Player from, Player to, long n) {
        if (n <= 0) return "Amount must be above 0.";
        if (from == to) return "You can't pay yourself.";
        if (!pay(from, n)) return "You only have " + coins(from) + " " + T.COIN + ".";
        add(to, n, "from " + from.getName());
        return null;
    }

    // ================================================================ shop

    public record ShopItem(String id, String name, String cat, Material icon, long price, Supplier<ItemStack> make) {}
    public static final List<ShopItem> SHOP = new ArrayList<>();
    static void shop(String id, String name, String cat, Material icon, long price, Supplier<ItemStack> make) { SHOP.add(new ShopItem(id, name, cat, icon, price, make)); }
    static {
        shop("gapple", "Golden Apple x4", "Combat", Material.GOLDEN_APPLE, 120, () -> new ItemStack(Material.GOLDEN_APPLE, 4));
        shop("egapple", "Enchanted Golden Apple", "Combat", Material.ENCHANTED_GOLDEN_APPLE, 900, () -> new ItemStack(Material.ENCHANTED_GOLDEN_APPLE));
        shop("totem", "Totem of Undying", "Combat", Material.TOTEM_OF_UNDYING, 600, () -> new ItemStack(Material.TOTEM_OF_UNDYING));
        shop("pearls", "Ender Pearl x8", "Combat", Material.ENDER_PEARL, 160, () -> new ItemStack(Material.ENDER_PEARL, 8));
        shop("wind", "Wind Charge x16", "Combat", Material.WIND_CHARGE, 140, () -> new ItemStack(Material.WIND_CHARGE, 16));
        shop("mace", "Mace", "Combat", Material.MACE, 1500, () -> new ItemStack(Material.MACE));
        shop("arrows", "Arrow x64", "Combat", Material.ARROW, 60, () -> new ItemStack(Material.ARROW, 64));
        shop("crystals", "End Crystal x8", "Combat", Material.END_CRYSTAL, 400, () -> new ItemStack(Material.END_CRYSTAL, 8));
        shop("heart", "Heart Crystal", "Special", Material.RED_DYE, 2500, () -> Items.heart(1));
        shop("revive", "Revive Beacon", "Special", Material.BEACON, 4000, Items::revive);
        shop("shard", "Energy Shard", "Special", Material.AMETHYST_SHARD, 900, () -> Items.shard(1));
        shop("reroll", "Reroll Token", "Special", Material.OMINOUS_TRIAL_KEY, 3000, Items::reroll);
        shop("core", "Orbital Core", "Special", Material.HEAVY_CORE, 750, () -> Items.core(1));
        shop("journal", "Recipe Journal", "Special", Material.BOOK, 30, Items::journal);
        shop("diamonds", "Diamond x8", "Resources", Material.DIAMOND, 400, () -> new ItemStack(Material.DIAMOND, 8));
        shop("netherite", "Netherite Ingot", "Resources", Material.NETHERITE_INGOT, 1800, () -> new ItemStack(Material.NETHERITE_INGOT));
        shop("xp", "Bottle o' Enchanting x32", "Resources", Material.EXPERIENCE_BOTTLE, 250, () -> new ItemStack(Material.EXPERIENCE_BOTTLE, 32));
        shop("steak", "Steak x32", "Resources", Material.COOKED_BEEF, 50, () -> new ItemStack(Material.COOKED_BEEF, 32));
        shop("rockets", "Firework Rocket x32", "Resources", Material.FIREWORK_ROCKET, 120, () -> new ItemStack(Material.FIREWORK_ROCKET, 32));
        shop("shulker", "Shulker Box", "Resources", Material.SHULKER_BOX, 700, () -> new ItemStack(Material.SHULKER_BOX));
        shop("obsidian", "Obsidian x32", "Resources", Material.OBSIDIAN, 150, () -> new ItemStack(Material.OBSIDIAN, 32));
    }

    public static String buy(Player p, String id) {
        for (ShopItem s : SHOP) if (s.id.equalsIgnoreCase(id)) {
            if (!pay(p, s.price)) return "You need " + s.price + " " + T.COIN + " (you have " + coins(p) + ").";
            Items.give(p, s.make.get());
            T.bar(p, "<green>Bought " + s.name + " <gray>(-" + s.price + " " + T.COIN + ")");
            T.sound(p, Sound.ENTITY_VILLAGER_YES, 0.8f, 1.2f);
            return null;
        }
        return "No shop item called " + id + ".";
    }

    // ================================================================ daily

    static final long[] DAILY = {50, 75, 100, 150, 200, 300, 500};

    public static long dailyWait(Profile pr) { return Math.max(0, pr.lastDaily + 20L * 3600_000 - System.currentTimeMillis()); }

    public static String daily(Player p) {
        Profile pr = Store.I.profile(p);
        long wait = dailyWait(pr);
        if (wait > 0) return "Your next daily reward is ready in " + T.time(wait) + ".";
        long now = System.currentTimeMillis();
        if (now - pr.lastDaily > 48L * 3600_000) pr.dailyStreak = 0;
        int day = pr.dailyStreak % 7;
        pr.dailyStreak++;
        pr.lastDaily = now;
        add(p, DAILY[day], "daily reward (day " + (day + 1) + ")");
        if (day == 6) { Items.give(p, Items.shard(1)); T.toast(p, "<gold>★ Day 7 bonus!", "+" + DAILY[day] + " " + T.COIN + " and an Energy Shard. Streak " + pr.dailyStreak); }
        else T.toast(p, "<gold>★ Daily reward", "Day " + (day + 1) + ": +" + DAILY[day] + " " + T.COIN + ". Streak " + pr.dailyStreak);
        checkAchievements(p);
        return null;
    }

    // ================================================================ quests

    public record QuestType(String id, String text, int goal, long reward) {}
    public static final List<QuestType> QUESTS = List.of(
        new QuestType("kill_player", "Defeat %d players", 2, 150),
        new QuestType("kill_mob", "Slay %d hostile mobs", 20, 70),
        new QuestType("mine", "Mine %d blocks", 150, 60),
        new QuestType("walk", "Travel %d blocks", 1500, 60),
        new QuestType("kit", "Claim %d kits", 2, 40),
        new QuestType("gapple", "Eat %d golden apples", 3, 60),
        new QuestType("ability", "Use powers %d times", 15, 70),
        new QuestType("fish", "Catch %d fish", 5, 60),
        new QuestType("strike", "Call %d orbital strike", 1, 80),
        new QuestType("crate", "Open %d crate", 1, 50),
        new QuestType("vein", "Vein-mine %d ores", 30, 60),
        new QuestType("timber", "Fell %d logs with Timber", 40, 60));

    public static QuestType quest(String id) { for (QuestType q : QUESTS) if (q.id.equals(id)) return q; return null; }

    public static List<Profile.Quest> quests(Player p) {
        Profile pr = Store.I.profile(p);
        long day = LocalDate.now(ZoneOffset.UTC).toEpochDay();
        if (pr.questDay != day || pr.quests.isEmpty()) {
            pr.questDay = day;
            pr.quests.clear();
            List<QuestType> pool = new ArrayList<>(QUESTS);
            if (!Modes.on(Modes.Mode.GEM_POWERS) && !Modes.on(Modes.Mode.GLITCH_POWERS) && !Modes.on(Modes.Mode.ELEMENTAL)) pool.removeIf(q -> q.id.equals("ability"));
            if (!Modes.on(Modes.Mode.ORBITAL_WARS)) pool.removeIf(q -> q.id.equals("strike"));
            Collections.shuffle(pool, new Random(day * 31 + p.getUniqueId().hashCode()));
            for (QuestType q : pool.subList(0, 3)) pr.quests.add(new Profile.Quest(q.id, q.goal, q.reward));
        }
        return pr.quests;
    }

    public static void progress(Player p, String id, int n) {
        for (Profile.Quest q : quests(p)) {
            if (!q.id.equals(id) || q.done) continue;
            q.progress = Math.min(q.goal, q.progress + n);
            if (q.progress >= q.goal) {
                q.done = true;
                QuestType t = quest(q.id);
                add(p, q.reward, "quest done");
                T.toast(p, "<green>✔ Quest complete", String.format(t.text(), q.goal) + " · +" + q.reward + " " + T.COIN);
                T.sound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
            }
        }
    }

    // ================================================================ achievements

    public record Achievement(String id, String name, String desc, Material icon, long reward) {}
    public static final List<Achievement> ACHIEVEMENTS = List.of(
        new Achievement("first_blood", "First Blood", "Defeat your first player", Material.IRON_SWORD, 100),
        new Achievement("hunter", "Hunter", "Defeat 10 players", Material.DIAMOND_SWORD, 300),
        new Achievement("slayer", "Slayer", "Slay 500 hostile mobs", Material.ZOMBIE_HEAD, 300),
        new Achievement("miner", "Deep Miner", "Mine 5,000 blocks", Material.DIAMOND_PICKAXE, 300),
        new Achievement("rich", "Rich", "Hold 5,000 coins", Material.GOLD_BLOCK, 200),
        new Achievement("loyal", "Loyal", "Reach a 7-day daily streak", Material.CLOCK, 300),
        new Achievement("hearty", "Big Heart", "Reach 20 hearts in Lifesteal", Material.RED_DYE, 500),
        new Achievement("clan", "Chief", "Create or join a clan", Material.WHITE_BANNER, 100),
        new Achievement("landlord", "Landlord", "Own 9 claimed chunks", Material.GRASS_BLOCK, 200),
        new Achievement("merchant", "Merchant", "Sell an item on the auction house", Material.EMERALD, 100),
        new Achievement("lucky", "Lucky", "Win an epic prize from a crate", Material.CHEST, 300),
        new Achievement("legend", "Legend", "Forge a legendary weapon", Material.NETHERITE_SWORD, 500));

    public static void unlock(Player p, String id) {
        Profile pr = Store.I.profile(p);
        if (!pr.achievements.add(id)) return;
        for (Achievement a : ACHIEVEMENTS) if (a.id.equals(id)) {
            pr.coins += a.reward;
            T.all("<yellow>★ " + p.getName() + " unlocked <gold>" + a.name + "</gold>!");
            T.toast(p, "<gold>★ Achievement: " + a.name, a.desc + " · +" + a.reward + " " + T.COIN + " · title unlocked");
            T.sound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        }
    }

    public static void checkAchievements(Player p) {
        Profile pr = Store.I.profile(p);
        if (pr.kills >= 1) unlock(p, "first_blood");
        if (pr.kills >= 10) unlock(p, "hunter");
        if (pr.mobKills >= 500) unlock(p, "slayer");
        if (pr.blocksMined >= 5000) unlock(p, "miner");
        if (pr.coins >= 5000) unlock(p, "rich");
        if (pr.dailyStreak >= 7) unlock(p, "loyal");
        if (Modes.on(Modes.Mode.LIFESTEAL) && pr.hearts >= 20) unlock(p, "hearty");
    }

    // ================================================================ kills & bounties

    public static void onPlayerKill(Player killer, Player victim) {
        Profile kp = Store.I.profile(killer), vp = Store.I.profile(victim);
        kp.kills++;
        kp.streak++;
        vp.deaths++;
        vp.streak = 0;
        long reward = Cfg.coinsPerKill;
        if (Modes.on(Modes.Mode.MACE_WARS) && killer.getInventory().getItemInMainHand().getType() == Material.MACE) reward *= 2;
        add(killer, reward, "for " + victim.getName());
        progress(killer, "kill_player", 1);
        if (vp.bounty > 0) {
            long b = vp.bounty;
            vp.bounty = 0;
            add(killer, b, "bounty");
            T.all("<gold>☠ " + killer.getName() + " claimed the " + b + " " + T.COIN + " bounty on " + victim.getName() + "!");
        }
        if (Modes.on(Modes.Mode.BOUNTY_HUNTERS)) {
            if (victim.getUniqueId().toString().equals(kp.bountyTarget)) {
                kp.bountyTarget = "";
                add(killer, 150, "target hunted");
                T.toast(killer, "<gold>☠ Target down!", "+150 " + T.COIN + ". A new target comes soon.");
            }
            if (kp.streak >= 3) addBounty(killer, 75, kp.streak + " kill streak");
        }
        checkAchievements(killer);
    }

    public static void addBounty(Player p, long n, String why) {
        Profile pr = Store.I.profile(p);
        pr.bounty += n;
        T.all("<red>☠ " + n + " " + T.COIN + " bounty on " + p.getName() + " <gray>(" + why + "). Total: " + pr.bounty);
    }

    public static String placeBounty(Player by, Player target, long n) {
        if (n < 50) return "Bounties start at 50 " + T.COIN + ".";
        if (by == target) return "You can't put a bounty on yourself.";
        if (!pay(by, n)) return "You only have " + coins(by) + " " + T.COIN + ".";
        addBounty(target, n, "from " + by.getName());
        return null;
    }

    // ================================================================ leaderboard

    public static List<Map.Entry<String, Profile>> top(Comparator<Profile> by, int n) {
        List<Map.Entry<String, Profile>> l = new ArrayList<>(Store.I.profiles.entrySet());
        l.removeIf(e -> e.getValue().name.isEmpty());
        l.sort((a, b) -> by.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
    }

    public static Player online(String uuid) { return Bukkit.getPlayer(UUID.fromString(uuid)); }
}
