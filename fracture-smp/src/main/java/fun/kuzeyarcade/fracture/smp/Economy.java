package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

/** Coins, shop, daily rewards, quests, achievements, cosmetics and bounties. */
public final class Economy {
    private Economy() {}
    public static final String COIN = "◆";

    // ================================================================ coins

    public static void add(ServerPlayerEntity p, long n, String why) {
        if (!Config.I.coinsEnabled || n == 0) return;
        Profile pr = Data.I.profile(p);
        pr.coins = Math.max(0, pr.coins + n);
        if (n > 0) pr.coinsEarned += n;
        Msg.bar(p, Text.literal((n > 0 ? "+" : "") + n + " " + COIN + "  ").formatted(n > 0 ? Formatting.GOLD : Formatting.RED)
            .append(Text.literal(why).formatted(Formatting.GRAY)));
        if (n > 0) Msg.sound(p, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.4f);
        checkAchievements(p);
    }

    public static boolean spend(ServerPlayerEntity p, long n) {
        Profile pr = Data.I.profile(p);
        if (pr.coins < n) return false;
        pr.coins -= n;
        return true;
    }

    // ================================================================ shop

    public record ShopItem(String id, String name, String category, String icon, long price, Supplier<ItemStack> make) {}
    public static final List<ShopItem> SHOP = new ArrayList<>();
    static void shop(String id, String name, String cat, String icon, long price, Supplier<ItemStack> make) { SHOP.add(new ShopItem(id, name, cat, icon, price, make)); }
    static {
        shop("gapple", "Golden Apple x4", "Combat", "minecraft:golden_apple", 120, () -> new ItemStack(Items.GOLDEN_APPLE, 4));
        shop("egapple", "Enchanted Golden Apple", "Combat", "minecraft:enchanted_golden_apple", 900, () -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        shop("totem", "Totem of Undying", "Combat", "minecraft:totem_of_undying", 600, () -> new ItemStack(Items.TOTEM_OF_UNDYING));
        shop("pearls", "Ender Pearl x8", "Combat", "minecraft:ender_pearl", 160, () -> new ItemStack(Items.ENDER_PEARL, 8));
        shop("wind", "Wind Charge x16", "Combat", "minecraft:wind_charge", 140, () -> new ItemStack(Items.WIND_CHARGE, 16));
        shop("mace", "Mace", "Combat", "minecraft:mace", 1500, () -> new ItemStack(Items.MACE));
        shop("arrows", "Arrow x64", "Combat", "minecraft:arrow", 60, () -> new ItemStack(Items.ARROW, 64));
        shop("crystals", "End Crystal x8", "Combat", "minecraft:end_crystal", 400, () -> new ItemStack(Items.END_CRYSTAL, 8));
        shop("core", "Orbital Core", "Orbital", "fracture-smp:orbital_core", 750, () -> new ItemStack(ModItems.ORBITAL_CORE));
        shop("rod", "Fishing Rod (for linking)", "Orbital", "minecraft:fishing_rod", 40, () -> new ItemStack(Items.FISHING_ROD));
        shop("hook", "Stasis Hook", "Orbital", "fracture-smp:stasis_hook", 1200, () -> new ItemStack(ModItems.STASIS_HOOK));
        shop("tablet", "Control Tablet", "Orbital", "fracture-smp:control_tablet", 200, () -> new ItemStack(ModItems.CONTROL_TABLET));
        shop("botegg", "Bot Spawn Egg", "Orbital", "fracture-smp:bot_spawn_egg", 350, () -> new ItemStack(ModItems.BOT_SPAWN_EGG));
        shop("heart", "Heart Crystal", "Lifesteal", "fracture-smp:heart_crystal", 2500, () -> new ItemStack(ModItems.HEART_CRYSTAL));
        shop("revive", "Revive Beacon", "Lifesteal", "fracture-smp:revive_beacon", 4000, () -> new ItemStack(ModItems.REVIVE_BEACON));
        shop("shard", "Energy Shard (+1 gem energy)", "Lifesteal", "fracture-smp:energy_shard", 900, () -> new ItemStack(ModItems.ENERGY_SHARD));
        shop("diamonds", "Diamond x8", "Resources", "minecraft:diamond", 400, () -> new ItemStack(Items.DIAMOND, 8));
        shop("netherite", "Netherite Ingot", "Resources", "minecraft:netherite_ingot", 1800, () -> new ItemStack(Items.NETHERITE_INGOT));
        shop("xp", "Bottle o' Enchanting x32", "Resources", "minecraft:experience_bottle", 250, () -> new ItemStack(Items.EXPERIENCE_BOTTLE, 32));
        shop("steak", "Steak x32", "Resources", "minecraft:cooked_beef", 50, () -> new ItemStack(Items.COOKED_BEEF, 32));
        shop("rockets", "Firework Rocket x32", "Resources", "minecraft:firework_rocket", 120, () -> new ItemStack(Items.FIREWORK_ROCKET, 32));
        shop("shulker", "Shulker Box", "Resources", "minecraft:shulker_box", 700, () -> new ItemStack(Items.SHULKER_BOX));
    }

    public static String buy(ServerPlayerEntity p, String id) {
        if (!Config.I.coinsEnabled) return "Coins are turned off.";
        for (ShopItem s : SHOP) if (s.id.equals(id)) {
            if (!spend(p, s.price)) return "You need " + s.price + " " + COIN + " (you have " + Data.I.profile(p).coins + ").";
            give(p, s.make.get());
            Msg.toast(p, "✔ Bought", s.name + " for " + s.price + " " + COIN, s.icon);
            Msg.sound(p, SoundEvents.ENTITY_VILLAGER_YES, 0.7f, 1.2f);
            return null;
        }
        Cosmetic c = cosmetic(id);
        if (c != null) return buyCosmetic(p, c);
        return "Nothing called that in the shop.";
    }

    public static void give(ServerPlayerEntity p, ItemStack s) {
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
    }

    // ================================================================ daily

    static final long[] DAILY = {50, 75, 100, 150, 200, 300, 500};

    public static long dailyWait(Profile pr) {
        long left = pr.lastDaily + 20L * 3600_000 - System.currentTimeMillis();
        return Math.max(0, left);
    }

    public static String claimDaily(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        long wait = dailyWait(pr);
        if (wait > 0) return "Come back in " + (wait / 3600_000) + "h " + (wait / 60_000 % 60) + "m.";
        long now = System.currentTimeMillis();
        if (now - pr.lastDaily > 48L * 3600_000) pr.dailyStreak = 0;
        int day = pr.dailyStreak % 7;
        pr.dailyStreak++;
        pr.lastDaily = now;
        add(p, DAILY[day], "daily reward (day " + (day + 1) + ")");
        if (day == 6) { give(p, new ItemStack(ModItems.ORBITAL_CORE)); Msg.toast(p, "★ Day 7 bonus!", "+" + DAILY[day] + " " + COIN + " and an Orbital Core", "fracture-smp:orbital_core"); }
        else Msg.toast(p, "★ Daily reward", "Day " + (day + 1) + ": +" + DAILY[day] + " " + COIN + ". Streak " + pr.dailyStreak, "minecraft:gold_ingot");
        checkAchievements(p);
        return null;
    }

    public static long[] dailyTable() { return DAILY; }

    // ================================================================ quests

    public record QuestType(String id, String text, int goal, long reward) {}
    public static final List<QuestType> QUESTS = List.of(
        new QuestType("kill_player", "Defeat %d players", 2, 150),
        new QuestType("kill_bot", "Defeat %d bots", 5, 90),
        new QuestType("kill_mob", "Slay %d hostile mobs", 20, 70),
        new QuestType("mine", "Mine %d blocks", 150, 60),
        new QuestType("walk", "Travel %d blocks", 1500, 60),
        new QuestType("strike", "Fire %d orbital strike", 1, 80),
        new QuestType("summon", "Summon %d bots", 3, 40),
        new QuestType("kit", "Claim %d kits", 2, 40),
        new QuestType("gapple", "Eat %d golden apples", 3, 60),
        new QuestType("ability", "Use powers %d times", 15, 70),
        new QuestType("duel", "Win %d bot duel", 1, 100),
        new QuestType("event", "Play %d event", 1, 120));

    public static QuestType questType(String id) {
        for (QuestType q : QUESTS) if (q.id.equals(id)) return q;
        return null;
    }

    public static void ensureQuests(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        String today = LocalDate.now().toString();
        if (today.equals(pr.questDay) && pr.quests.size() == 3) return;
        pr.questDay = today;
        pr.quests.clear();
        List<QuestType> pool = new ArrayList<>(QUESTS);
        Collections.shuffle(pool, new Random(today.hashCode() * 31L + p.getUuid().hashCode()));
        for (int i = 0; i < 3; i++) { QuestType q = pool.get(i); pr.quests.add(new Profile.Quest(q.id, q.goal, q.reward)); }
    }

    public static void progress(ServerPlayerEntity p, String id, int n) {
        ensureQuests(p);
        Profile pr = Data.I.profile(p);
        for (Profile.Quest q : pr.quests) {
            if (!q.id.equals(id) || q.claimed || q.progress >= q.goal) continue;
            q.progress = Math.min(q.goal, q.progress + n);
            if (q.progress >= q.goal) {
                q.claimed = true;
                pr.questsDone++;
                add(p, q.reward, "quest done");
                QuestType t = questType(q.id);
                Msg.toast(p, "✔ Quest complete", (t == null ? q.id : String.format(t.text, q.goal)) + "  +" + q.reward + " " + COIN, "minecraft:writable_book");
                Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
            }
        }
    }

    // ================================================================ achievements

    public record Achievement(String id, String name, String desc, String icon, long coins, String unlocks) {}
    public static final List<Achievement> ACHIEVEMENTS = List.of(
        new Achievement("first_blood", "First Blood", "Defeat a player", "minecraft:iron_sword", 100, "title_hunter"),
        new Achievement("bot_slayer", "Bot Slayer", "Defeat 50 bots", "fracture-smp:bot_spawn_egg", 250, "title_botslayer"),
        new Achievement("orbital_ace", "Orbital Ace", "Fire 25 orbital strikes", "fracture-smp:orbital_rod", 300, "kill_orbital"),
        new Achievement("champion", "Champion", "Win an event", "minecraft:golden_helmet", 300, "title_champion"),
        new Achievement("rich", "Big Spender", "Earn 5,000 coins in total", "minecraft:gold_block", 250, "chat_gold"),
        new Achievement("loyal", "Loyal", "Reach a 7-day daily streak", "minecraft:clock", 300, "trail_stars"),
        new Achievement("quester", "Quest Master", "Complete 30 quests", "minecraft:writable_book", 400, "title_questmaster"),
        new Achievement("streak", "Unstoppable", "Get a 5 kill streak", "minecraft:netherite_sword", 300, "kill_void"),
        new Achievement("heart_thief", "Heart Thief", "Reach the max hearts in Lifesteal", "fracture-smp:heart_crystal", 400, "title_heartthief"),
        new Achievement("collector", "Collector", "Own 10 cosmetics", "minecraft:armor_stand", 300, "trail_rainbow"),
        new Achievement("clan", "Clan Founder", "Start a clan", "minecraft:shield", 150, "title_chief"),
        new Achievement("landlord", "Landlord", "Own 9 claimed chunks", "minecraft:white_banner", 300, "title_landlord"),
        new Achievement("lucky", "Lucky Draw", "Win a Legendary prize from a crate", "minecraft:trial_key", 300, "trail_lucky"),
        new Achievement("legend", "Legendary", "Forge a legendary weapon", "fracture-smp:stormcaller", 500, "title_wielder"),
        new Achievement("merchant", "Merchant", "Sell an item on the Auction House", "minecraft:emerald", 150, "title_merchant"));

    public static void unlock(ServerPlayerEntity p, String id) {
        Profile pr = Data.I.profile(p);
        if (!pr.achievements.add(id)) return;
        for (Achievement a : ACHIEVEMENTS) if (a.id.equals(id)) {
            pr.owned.add(a.unlocks);
            pr.coins += a.coins;
            pr.coinsEarned += a.coins;
            Cosmetic c = cosmetic(a.unlocks);
            Msg.toast(p, "★ Achievement: " + a.name, "+" + a.coins + " " + COIN + (c != null ? " · unlocked " + c.name : ""), a.icon);
            Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
            MinecraftServer s = p.getEntityWorld().getServer();
            s.getPlayerManager().broadcast(Text.empty().append(Msg.info(p.getName().getString() + " earned the achievement ")).append(Text.literal("[" + a.name + "]").formatted(Formatting.GOLD)), false);
        }
    }

    public static void checkAchievements(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        Data.Stats st = Data.I.stats(p.getUuid(), p.getName().getString());
        if (st.kills >= 1) unlock(p, "first_blood");
        if (st.botKills >= 50) unlock(p, "bot_slayer");
        if (st.strikes >= 25) unlock(p, "orbital_ace");
        if (st.eventsWon >= 1) unlock(p, "champion");
        if (pr.coinsEarned >= 5000) unlock(p, "rich");
        if (pr.dailyStreak >= 7) unlock(p, "loyal");
        if (pr.questsDone >= 30) unlock(p, "quester");
        if (pr.bestStreak >= 5) unlock(p, "streak");
        if (Modes.on(Modes.Mode.LIFESTEAL) && pr.hearts >= Config.I.lifestealMaxHearts) unlock(p, "heart_thief");
        if (pr.owned.size() >= 10) unlock(p, "collector");
    }

    // ================================================================ cosmetics

    public record Cosmetic(String id, String kind, String name, long price, String value, String icon) {}
    public static final List<Cosmetic> COSMETICS = List.of(
        // trails
        new Cosmetic("trail_flame", "trail", "Flame Trail", 400, "flame", "minecraft:blaze_powder"),
        new Cosmetic("trail_soul", "trail", "Soul Trail", 500, "soul", "minecraft:soul_lantern"),
        new Cosmetic("trail_hearts", "trail", "Heart Trail", 600, "hearts", "minecraft:red_dye"),
        new Cosmetic("trail_notes", "trail", "Music Trail", 450, "notes", "minecraft:note_block"),
        new Cosmetic("trail_end", "trail", "End Rod Trail", 700, "end", "minecraft:end_rod"),
        new Cosmetic("trail_cherry", "trail", "Cherry Trail", 650, "cherry", "minecraft:cherry_leaves"),
        new Cosmetic("trail_magic", "trail", "Magic Trail", 800, "magic", "minecraft:enchanting_table"),
        new Cosmetic("trail_stars", "trail", "Starfall Trail", -1, "stars", "minecraft:nether_star"),
        new Cosmetic("trail_rainbow", "trail", "Rainbow Trail", -1, "rainbow", "minecraft:prismarine_crystals"),
        new Cosmetic("trail_lucky", "trail", "Lucky Trail", -1, "lucky", "minecraft:emerald"),
        // kill effects
        new Cosmetic("kill_lightning", "kill", "Lightning Kill", 600, "lightning", "minecraft:lightning_rod"),
        new Cosmetic("kill_firework", "kill", "Firework Kill", 500, "firework", "minecraft:firework_rocket"),
        new Cosmetic("kill_souls", "kill", "Soul Burst", 700, "souls", "minecraft:soul_campfire"),
        new Cosmetic("kill_hearts", "kill", "Heart Burst", 500, "hearts", "minecraft:pink_dye"),
        new Cosmetic("kill_confetti", "kill", "Confetti", 650, "confetti", "minecraft:paper"),
        new Cosmetic("kill_orbital", "kill", "Mini Orbital", -1, "orbital", "fracture-smp:orbital_rod"),
        new Cosmetic("kill_void", "kill", "Void Implosion", -1, "void", "minecraft:ender_eye"),
        // titles
        new Cosmetic("title_rookie", "title", "Rookie", 100, "Rookie", "minecraft:wooden_sword"),
        new Cosmetic("title_warrior", "title", "Warrior", 500, "Warrior", "minecraft:iron_sword"),
        new Cosmetic("title_builder", "title", "Builder", 400, "Builder", "minecraft:bricks"),
        new Cosmetic("title_legend", "title", "Legend", 3000, "Legend", "minecraft:dragon_head"),
        new Cosmetic("title_fractured", "title", "Fractured", 1500, "Fractured", "minecraft:crying_obsidian"),
        new Cosmetic("title_voidwalker", "title", "Void Walker", 2000, "Void Walker", "minecraft:ender_pearl"),
        new Cosmetic("title_hunter", "title", "Hunter", -1, "Hunter", "minecraft:bow"),
        new Cosmetic("title_botslayer", "title", "Bot Slayer", -1, "Bot Slayer", "fracture-smp:bot_spawn_egg"),
        new Cosmetic("title_champion", "title", "Champion", -1, "Champion", "minecraft:golden_helmet"),
        new Cosmetic("title_questmaster", "title", "Quest Master", -1, "Quest Master", "minecraft:writable_book"),
        new Cosmetic("title_heartthief", "title", "Heart Thief", -1, "Heart Thief", "fracture-smp:heart_crystal"),
        new Cosmetic("title_chief", "title", "Chief", -1, "Chief", "minecraft:shield"),
        new Cosmetic("title_landlord", "title", "Landlord", -1, "Landlord", "minecraft:white_banner"),
        new Cosmetic("title_wielder", "title", "Wielder", -1, "Wielder", "fracture-smp:stormcaller"),
        new Cosmetic("title_merchant", "title", "Merchant", -1, "Merchant", "minecraft:emerald"),
        // chat colours
        new Cosmetic("chat_aqua", "chat", "Aqua Chat", 300, "aqua", "minecraft:light_blue_dye"),
        new Cosmetic("chat_green", "chat", "Green Chat", 300, "green", "minecraft:lime_dye"),
        new Cosmetic("chat_pink", "chat", "Pink Chat", 300, "light_purple", "minecraft:pink_dye"),
        new Cosmetic("chat_yellow", "chat", "Yellow Chat", 300, "yellow", "minecraft:yellow_dye"),
        new Cosmetic("chat_gold", "chat", "Gold Chat", -1, "gold", "minecraft:gold_ingot"),
        new Cosmetic("chat_rainbow", "chat", "Rainbow Chat", 2500, "rainbow", "minecraft:amethyst_shard"));

    public static Cosmetic cosmetic(String id) {
        for (Cosmetic c : COSMETICS) if (c.id.equals(id)) return c;
        return null;
    }

    static String buyCosmetic(ServerPlayerEntity p, Cosmetic c) {
        Profile pr = Data.I.profile(p);
        if (pr.owned.contains(c.id)) return "You already own " + c.name + ".";
        if (c.price < 0) return c.name + " is unlocked by an achievement.";
        if (!spend(p, c.price)) return "You need " + c.price + " " + COIN + ".";
        pr.owned.add(c.id);
        equip(p, c.id);
        Msg.toast(p, "✔ Unlocked", c.name, c.icon);
        checkAchievements(p);
        return null;
    }

    public static String equip(ServerPlayerEntity p, String id) {
        Profile pr = Data.I.profile(p);
        if (id.startsWith("none_")) {
            switch (id) { case "none_trail" -> pr.trail = ""; case "none_kill" -> pr.killEffect = ""; case "none_title" -> pr.title = ""; case "none_chat" -> pr.chatColor = ""; default -> {} }
            return null;
        }
        Cosmetic c = cosmetic(id);
        if (c == null) return "Unknown cosmetic.";
        if (!pr.owned.contains(id) && !Msg.isOp(p)) return "You don't own " + c.name + " yet.";
        switch (c.kind) {
            case "trail" -> pr.trail = c.value;
            case "kill" -> pr.killEffect = c.value;
            case "title" -> pr.title = c.value;
            case "chat" -> pr.chatColor = c.value;
            default -> {}
        }
        return null;
    }

    static final Random R = new Random();

    /** Called every tick: draws particle trails behind moving players. */
    public static void tickTrails(MinecraftServer server) {
        long t = server.getTicks();
        if (t % 2 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.isSpectator() || p.isInvisible()) continue;
            Profile pr = Data.I.profile(p);
            if (pr.trail.isEmpty() || !pr.setting("trail")) continue;
            Vec3d v = p.getVelocity();
            if (v.horizontalLengthSquared() < 0.002 && p.isOnGround()) continue;
            ServerWorld w = p.getEntityWorld();
            double x = p.getX(), y = p.getY() + 0.15, z = p.getZ();
            ParticleEffect fx = switch (pr.trail) {
                case "flame" -> ParticleTypes.FLAME;
                case "soul" -> ParticleTypes.SOUL_FIRE_FLAME;
                case "hearts" -> ParticleTypes.HEART;
                case "notes" -> ParticleTypes.NOTE;
                case "end" -> ParticleTypes.END_ROD;
                case "cherry" -> ParticleTypes.CHERRY_LEAVES;
                case "magic" -> ParticleTypes.ENCHANT;
                case "stars" -> ParticleTypes.FIREWORK;
                case "lucky" -> ParticleTypes.HAPPY_VILLAGER;
                default -> new DustParticleEffect(java.awt.Color.HSBtoRGB((t % 60) / 60f, 1f, 1f) & 0xFFFFFF, 1.2f);
            };
            if (pr.trail.equals("hearts") || pr.trail.equals("notes")) { if (t % 6 == 0) w.spawnParticles(fx, x, y + 0.3, z, 1, 0.2, 0.1, 0.2, 0); }
            else w.spawnParticles(fx, x, y, z, 2, 0.15, 0.05, 0.15, 0.01);
        }
    }

    /** Kill effect where the victim died. */
    public static void killEffect(ServerPlayerEntity killer, LivingEntity victim) {
        Profile pr = Data.I.profile(killer);
        if (pr.killEffect.isEmpty() || !pr.setting("killEffect")) return;
        ServerWorld w = killer.getEntityWorld();
        double x = victim.getX(), y = victim.getY() + 1, z = victim.getZ();
        switch (pr.killEffect) {
            case "lightning" -> {
                LightningEntity l = EntityType.LIGHTNING_BOLT.create(w, SpawnReason.TRIGGERED);
                if (l != null) { l.refreshPositionAfterTeleport(x, victim.getY(), z); l.setCosmetic(true); w.spawnEntity(l); }
            }
            case "firework" -> { w.spawnParticles(ParticleTypes.FIREWORK, x, y, z, 80, 0.5, 0.8, 0.5, 0.25); w.playSound(null, x, y, z, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, net.minecraft.sound.SoundCategory.PLAYERS, 2f, 1f); }
            case "souls" -> { w.spawnParticles(ParticleTypes.SOUL, x, y, z, 40, 0.5, 0.8, 0.5, 0.08); w.spawnParticles(ParticleTypes.SCULK_SOUL, x, y, z, 20, 0.4, 0.6, 0.4, 0.05); }
            case "hearts" -> w.spawnParticles(ParticleTypes.HEART, x, y, z, 25, 0.6, 0.6, 0.6, 0.1);
            case "confetti" -> {
                for (int i = 0; i < 6; i++) w.spawnParticles(new DustParticleEffect(java.awt.Color.HSBtoRGB(i / 6f, 0.9f, 1f) & 0xFFFFFF, 1.4f), x, y, z, 15, 0.7, 0.9, 0.7, 0);
                w.playSound(null, x, y, z, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, net.minecraft.sound.SoundCategory.PLAYERS, 1.5f, 1.2f);
            }
            case "orbital" -> {
                for (int i = 0; i < 30; i++) w.spawnParticles(ParticleTypes.END_ROD, x, y + i * 0.6, z, 2, 0.05, 0.2, 0.05, 0);
                w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0, 0, 0, 0);
                w.playSound(null, x, y, z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), net.minecraft.sound.SoundCategory.PLAYERS, 1f, 1.3f);
            }
            case "void" -> {
                w.spawnParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 120, 0.3, 0.6, 0.3, 0.6);
                w.spawnParticles(ParticleTypes.SQUID_INK, x, y, z, 30, 0.3, 0.5, 0.3, 0.05);
                w.playSound(null, x, y, z, SoundEvents.BLOCK_END_PORTAL_SPAWN, net.minecraft.sound.SoundCategory.PLAYERS, 0.6f, 1.6f);
            }
            default -> {}
        }
    }

    /** Chat: [Title] Name: message, coloured by the chat cosmetic. */
    public static Text decorateChat(ServerPlayerEntity sender, Text message) {
        if (sender == null) return message;
        Profile pr = Data.I.profile(sender);
        MutableText body;
        if (pr.chatColor.equals("rainbow")) {
            body = Text.empty();
            String s = message.getString();
            for (int i = 0; i < s.length(); i++)
                body.append(Text.literal(String.valueOf(s.charAt(i))).styled(st -> st.withColor(TextColor.fromRgb(java.awt.Color.HSBtoRGB(R.nextFloat(), 0.75f, 1f) & 0xFFFFFF))));
        } else if (!pr.chatColor.isEmpty()) {
            Formatting f = Formatting.byName(pr.chatColor);
            body = message.copy().formatted(f == null ? Formatting.WHITE : f);
        } else body = message.copy();
        MutableText out = Text.empty();
        Clans.Clan clan = Clans.of(sender.getUuidAsString());
        if (clan != null) {
            Formatting cf = Formatting.byName(clan.color);
            out.append(Text.literal("[" + clan.tag + "] ").formatted(cf == null ? Formatting.AQUA : cf));
        }
        if (!pr.title.isEmpty()) out.append(Text.literal("[" + pr.title + "] ").formatted(Formatting.GOLD));
        return out.append(body);
    }

    // ================================================================ bounties

    public static String placeBounty(ServerPlayerEntity by, ServerPlayerEntity target, long amount) {
        if (by == target) return "You can't put a bounty on yourself.";
        if (amount < 50) return "The smallest bounty is 50 " + COIN + ".";
        if (!spend(by, amount)) return "You don't have " + amount + " " + COIN + ".";
        long total = Data.I.bounties.merge(target.getUuidAsString(), amount, Long::sum);
        MinecraftServer s = by.getEntityWorld().getServer();
        for (ServerPlayerEntity o : s.getPlayerManager().getPlayerList())
            if (Data.I.profile(o).setting("bountyAlerts")) Msg.toast(o, "☠ Bounty: " + target.getName().getString(), total + " " + COIN + " on their head", "minecraft:skeleton_skull");
        return null;
    }

    public static void addBounty(ServerPlayerEntity target, long amount, String why) {
        long total = Data.I.bounties.merge(target.getUuidAsString(), amount, Long::sum);
        MinecraftServer s = target.getEntityWorld().getServer();
        for (ServerPlayerEntity o : s.getPlayerManager().getPlayerList())
            if (Data.I.profile(o).setting("bountyAlerts")) Msg.toast(o, "☠ Bounty: " + target.getName().getString(), why + " · now " + total + " " + COIN, "minecraft:skeleton_skull");
    }

    /** A player killed a player: coins, streaks, bounties, quests. */
    public static void onPlayerKill(ServerPlayerEntity killer, ServerPlayerEntity victim) {
        Profile kp = Data.I.profile(killer), vp = Data.I.profile(victim);
        kp.streak++;
        kp.bestStreak = Math.max(kp.bestStreak, kp.streak);
        long reward = Config.I.coinsPerPlayerKill + Math.min(5, kp.streak - 1) * 5L;
        if (Modes.on(Modes.Mode.MACE_WARS) && killer.getMainHandStack().isOf(Items.MACE)) reward *= 2;
        add(killer, reward, "killed " + victim.getName().getString() + (kp.streak > 1 ? " · streak " + kp.streak : ""));
        if (vp.streak >= 3) add(killer, vp.streak * 20L, "ended a " + vp.streak + " kill streak");
        vp.streak = 0;
        Long b = Data.I.bounties.remove(victim.getUuidAsString());
        if (b != null && b > 0) {
            add(killer, b, "bounty claimed!");
            killer.getEntityWorld().getServer().getPlayerManager().broadcast(Msg.info(killer.getName().getString() + " claimed the " + b + " " + COIN + " bounty on " + victim.getName().getString() + "!"), false);
        }
        if (Modes.on(Modes.Mode.BOUNTY_HUNTERS)) {
            if (kp.bountyTarget.equals(victim.getUuidAsString())) {
                add(killer, 150, "you got your target!");
                kp.bountyTarget = "";
            }
            if (kp.streak >= 3) addBounty(killer, 50, kp.streak + " kill streak");
        }
        progress(killer, "kill_player", 1);
        killEffect(killer, victim);
    }

    public static Identifier id(String s) { return Identifier.tryParse(s); }
    public static boolean itemExists(String s) { Identifier i = id(s); return i != null && Registries.ITEM.containsId(i); }
}
