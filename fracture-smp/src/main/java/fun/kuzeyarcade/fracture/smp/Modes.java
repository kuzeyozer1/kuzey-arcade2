package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LodestoneTrackerComponent;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.*;

/** The SMP "plugins": game modes an op can switch on in any mix. */
public final class Modes {
    private Modes() {}

    public enum Mode {
        LIFESTEAL("Lifesteal", "Hearts & lives", "fracture-smp:heart_crystal", "Kill a player to steal a heart. Die and lose one. At 0 hearts you become a spectator until a Revive Beacon brings you back. /withdraw turns hearts into items."),
        LAST_LIFE("Last Life", "Hearts & lives", "minecraft:lime_dye", "Everyone has " + "3 lives. Your name turns green, yellow, then red. Red players may attack anyone and win a life back with a kill. 0 lives = spectator."),
        ONE_HEART("One Heart", "Hearts & lives", "minecraft:red_dye", "Everyone has one single heart. One hit can end you. Dying makes you a spectator until revived."),
        GEM_POWERS("Gem Powers", "Powers", "fracture-smp:ember_gem", "Every player carries a power gem (Ember, Gale, Vital, Stone, Tide, Fortune, Shadow) with a passive bonus and two abilities on R and V. Gems lose energy when you die."),
        GLITCH_POWERS("Glitch Powers", "Powers", "minecraft:command_block", "You get a random glitch power (Blink, Lag Spike, Clone, Gravity Bug, Packet Loss, Corrupt). It re-rolls when you die and every 30 minutes."),
        ELEMENTAL("Elemental SMP", "Powers", "minecraft:blaze_powder", "Pick an element: Fire, Water, Earth, Air, Lightning or Ice. Each has a passive and two abilities on R and V."),
        ORBITAL_WARS("Orbital Wars", "PvP chaos", "fracture-smp:orbital_rod", "Everyone may use orbital cannons with half the cooldown. Every player kill drops an Orbital Core."),
        MACE_WARS("Mace Wars", "PvP chaos", "minecraft:mace", "Everyone gets a mace and regular wind charges. Mace kills pay double coins."),
        BOUNTY_HUNTERS("Bounty Hunters", "PvP chaos", "minecraft:skeleton_skull", "Every 15 minutes you get a secret target worth 150 coins. Kill streaks put a bounty on your own head."),
        RANDOM_ITEMS("Random Items", "Party games", "minecraft:bundle", "Every minute every player gets a random item. Anything can drop!"),
        MANHUNT("Manhunt", "Party games", "minecraft:compass", "Runners must beat the Ender Dragon. Hunters get a compass that tracks the nearest runner. In single player, hunter bots chase you."),
        TRUST_TEAMS("Trust Teams", "Party games", "minecraft:golden_carrot", "Trust another player and if they trust you back, you can't hurt each other. Betray someone who trusts you and you become a Traitor with a bounty.");

        public final String title, category, icon, desc;
        Mode(String title, String category, String icon, String desc) { this.title = title; this.category = category; this.icon = icon; this.desc = desc; }

        public static Mode parse(String s) {
            for (Mode m : values()) if (m.name().equalsIgnoreCase(s) || m.title.equalsIgnoreCase(s.replace('_', ' '))) return m;
            return null;
        }
    }

    public static boolean on(Mode m) { return Config.I.modes.contains(m.name()); }

    /** One-click mode mixes. */
    public record Preset(String id, String title, String icon, String desc, List<Mode> modes) {}
    public static final List<Preset> PRESETS = List.of(
        new Preset("lifesteal", "Classic Lifesteal", "fracture-smp:heart_crystal", "Lifesteal + Bounty Hunters. The classic heart-stealing SMP.", List.of(Mode.LIFESTEAL, Mode.BOUNTY_HUNTERS)),
        new Preset("gems", "Gem SMP", "fracture-smp:ember_gem", "Gem Powers + Lifesteal + Trust Teams. Powers, hearts and alliances.", List.of(Mode.GEM_POWERS, Mode.LIFESTEAL, Mode.TRUST_TEAMS)),
        new Preset("chaos", "Chaos SMP", "minecraft:tnt", "Glitch Powers + Orbital Wars + Mace Wars + Random Items. Pure chaos.", List.of(Mode.GLITCH_POWERS, Mode.ORBITAL_WARS, Mode.MACE_WARS, Mode.RANDOM_ITEMS)),
        new Preset("elements", "Elemental Wars", "minecraft:blaze_powder", "Elemental SMP + Last Life + Bounty Hunters.", List.of(Mode.ELEMENTAL, Mode.LAST_LIFE, Mode.BOUNTY_HUNTERS)),
        new Preset("hardcore", "Hardcore", "minecraft:red_dye", "One Heart + Trust Teams. One hit and you're out.", List.of(Mode.ONE_HEART, Mode.TRUST_TEAMS)),
        new Preset("off", "Plain Survival", "minecraft:grass_block", "Every mode off. Just the plugins and you.", List.of()));

    public static String preset(MinecraftServer server, String id) {
        Preset pr = null;
        for (Preset p : PRESETS) if (p.id.equalsIgnoreCase(id)) pr = p;
        if (pr == null) return "Presets: lifesteal, gems, chaos, elements, hardcore, off.";
        for (Mode m : Mode.values()) if (on(m) && !pr.modes.contains(m)) toggle(server, m, false);
        for (Mode m : pr.modes) if (!on(m)) toggle(server, m, true);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
            Msg.toast(p, "★ Preset: " + pr.title, pr.desc, pr.icon);
        return null;
    }

    public static String toggle(MinecraftServer server, Mode m, boolean enable) {
        if (enable == on(m)) return m.title + " is already " + (enable ? "on" : "off") + ".";
        if (enable) Config.I.modes.add(m.name()); else Config.I.modes.remove(m.name());
        Config.save();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            setup(p);
            Msg.toast(p, (enable ? "▶ Mode ON: " : "■ Mode OFF: ") + m.title, enable ? m.desc : "This mode was switched off.", m.icon);
            Msg.sound(p, enable ? SoundEvents.BLOCK_BEACON_ACTIVATE : SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.8f, 1f);
        }
        if (!enable && (m == Mode.LIFESTEAL || m == Mode.LAST_LIFE || m == Mode.ONE_HEART)) {
            // nobody stays eliminated once every elimination mode is off
            if (!on(Mode.LIFESTEAL) && !on(Mode.LAST_LIFE) && !on(Mode.ONE_HEART))
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) if (Data.I.profile(p).eliminated) revive(p, null);
        }
        if (m == Mode.LAST_LIFE && !enable) clearLifeTeams(server);
        return null;
    }

    // ================================================================ per-player setup

    static final Identifier HEALTH_ID = Identifier.of(FractureSMP.MOD_ID, "mode_hearts");

    /** Join, respawn or mode change: make the player match the active modes. */
    public static void setup(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        if (pr.hearts < 0) pr.hearts = Config.I.lifestealStartHearts;
        if (pr.lives < 0) pr.lives = Config.I.lastLifeLives;
        applyHealth(p);
        if (pr.eliminated && anyElimination()) { if (!p.isSpectator()) p.changeGameMode(GameMode.SPECTATOR); }
        if (on(Mode.LAST_LIFE)) colourLives(p);
        if (on(Mode.GEM_POWERS)) Powers.ensureGem(p);
        if (on(Mode.GLITCH_POWERS) && pr.glitch.isEmpty()) Powers.rollGlitch(p, false);
        if (on(Mode.ELEMENTAL) && pr.element.isEmpty()) pr.element = Powers.ELEMENTS.get(new Random().nextInt(Powers.ELEMENTS.size())).id();
        if (on(Mode.MACE_WARS) && !hasItem(p, Items.MACE)) Economy.give(p, new ItemStack(Items.MACE));
        if (on(Mode.MANHUNT) && !Data.I.runners.contains(p.getUuidAsString()) && !hasItem(p, Items.COMPASS) && !Data.I.runners.isEmpty())
            Economy.give(p, new ItemStack(Items.COMPASS));
    }

    static boolean anyElimination() { return on(Mode.LIFESTEAL) || on(Mode.LAST_LIFE) || on(Mode.ONE_HEART); }

    public static boolean hasItem(ServerPlayerEntity p, net.minecraft.item.Item item) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) return true;
        return false;
    }

    public static void applyHealth(ServerPlayerEntity p) {
        EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (a == null) return;
        Profile pr = Data.I.profile(p);
        double target = 20;
        if (on(Mode.ONE_HEART)) target = 2;
        else if (on(Mode.LIFESTEAL)) target = Math.max(1, pr.hearts) * 2;
        if (target == 20) a.removeModifier(HEALTH_ID);
        else a.overwritePersistentModifier(new EntityAttributeModifier(HEALTH_ID, target - 20, EntityAttributeModifier.Operation.ADD_VALUE));
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    // ================================================================ deaths & kills

    /** Before drops: keep gems safe. */
    public static void beforeDeath(ServerPlayerEntity p) {
        if (on(Mode.GEM_POWERS)) Powers.takeGems(p);
    }

    public static void onDeath(ServerPlayerEntity victim, DamageSource src) {
        Profile vp = Data.I.profile(victim);
        ServerPlayerEntity killer = src.getAttacker() instanceof ServerPlayerEntity k && k != victim ? k : null;
        MinecraftServer server = victim.getEntityWorld().getServer();

        if (on(Mode.LIFESTEAL) && (killer != null || Config.I.lifestealNaturalDeath)) {
            vp.hearts--;
            if (killer != null) {
                Profile kp = Data.I.profile(killer);
                if (kp.hearts < Config.I.lifestealMaxHearts) { kp.hearts++; applyHealth(killer); Msg.bar(killer, Text.literal("❤ +1 heart (" + kp.hearts + ")").formatted(Formatting.RED)); }
                else Economy.give(killer, new ItemStack(ModItems.HEART_CRYSTAL));
                Economy.checkAchievements(killer);
            }
            if (vp.hearts <= 0) eliminate(victim, "ran out of hearts");
        }
        if (on(Mode.LAST_LIFE)) {
            vp.lives--;
            if (killer != null && Data.I.profile(killer).lives == 1) { Data.I.profile(killer).lives = 2; colourLives(killer); Msg.toast(killer, "♥ Life regained", "A red player's kill wins a life back.", "minecraft:lime_dye"); }
            if (vp.lives <= 0) eliminate(victim, "lost their last life");
            else server.getPlayerManager().broadcast(Msg.info(victim.getName().getString() + " has " + vp.lives + (vp.lives == 1 ? " life left. They are RED now!" : " lives left.")), false);
        }
        if (on(Mode.ONE_HEART)) eliminate(victim, "fell with one heart");
        if (on(Mode.GEM_POWERS)) {
            vp.gemEnergy = Math.max(0, vp.gemEnergy - 1);
            if (killer != null) { Profile kp = Data.I.profile(killer); kp.gemEnergy = Math.min(5, kp.gemEnergy + 1); }
        }
        if (on(Mode.GLITCH_POWERS)) vp.glitch = ""; // re-rolled on respawn
        if (on(Mode.ORBITAL_WARS) && killer != null) victim.dropStack(victim.getEntityWorld(), new ItemStack(ModItems.ORBITAL_CORE));
        if (on(Mode.TRUST_TEAMS) && killer != null && vp.trusts.contains(killer.getUuidAsString())) {
            Profile kp = Data.I.profile(killer);
            vp.trusts.remove(killer.getUuidAsString());
            server.getPlayerManager().broadcast(Msg.bad(killer.getName().getString() + " BETRAYED " + victim.getName().getString() + "!"), false);
            Economy.addBounty(killer, 200, "traitor");
            if (!kp.owned.contains("title_traitor")) kp.title = "Traitor";
        }
        if (on(Mode.MANHUNT) && Data.I.runners.contains(victim.getUuidAsString())) {
            Data.I.runners.remove(victim.getUuidAsString());
            server.getPlayerManager().broadcast(Msg.bad("Runner " + victim.getName().getString() + " was caught!"), false);
            if (Data.I.runners.isEmpty()) {
                title(server, "§cHUNTERS WIN", "Every runner was caught");
                for (BotEntity b : new ArrayList<>(BotManager.all())) if (b.botName.startsWith("Hunter")) BotManager.remove(b.botName);
            }
        }
    }

    public static void onKilledOther(ServerPlayerEntity killer, LivingEntity dead) {
        if (dead instanceof EnderDragonEntity && on(Mode.MANHUNT) && !Data.I.runners.isEmpty()) {
            MinecraftServer s = killer.getEntityWorld().getServer();
            title(s, "§aRUNNERS WIN", killer.getName().getString() + " killed the Ender Dragon");
            Data.I.runners.clear();
        }
    }

    public static void eliminate(ServerPlayerEntity p, String why) {
        Profile pr = Data.I.profile(p);
        if (pr.eliminated) return;
        pr.eliminated = true;
        MinecraftServer s = p.getEntityWorld().getServer();
        s.getPlayerManager().broadcast(Msg.bad("☠ " + p.getName().getString() + " " + why + " and is OUT! A Revive Beacon can bring them back."), false);
        for (ServerPlayerEntity o : s.getPlayerManager().getPlayerList()) Msg.sound(o, SoundEvents.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
    }

    public static void afterRespawn(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        if (on(Mode.GLITCH_POWERS) && pr.glitch.isEmpty()) Powers.rollGlitch(p, true);
        Powers.giveBackGems(p);
        setup(p);
        if (pr.eliminated && anyElimination()) Msg.toast(p, "☠ You are out", "Watch as a spectator. A friend's Revive Beacon brings you back.", "minecraft:skeleton_skull");
    }

    /** Bring an eliminated player back. by = who used the beacon (null for ops / mode off). */
    public static void revive(ServerPlayerEntity p, ServerPlayerEntity by) {
        Profile pr = Data.I.profile(p);
        pr.eliminated = false;
        if (pr.hearts < 3) pr.hearts = Math.max(3, Config.I.lifestealStartHearts / 2);
        if (pr.lives <= 0) pr.lives = 1;
        p.changeGameMode(GameMode.SURVIVAL);
        if (by != null) p.teleport(by.getEntityWorld(), by.getX(), by.getY(), by.getZ(), Set.of(), by.getYaw(), 0, false);
        applyHealth(p);
        p.setHealth(p.getMaxHealth());
        if (on(Mode.LAST_LIFE)) colourLives(p);
        Msg.toast(p, "✚ Revived!", by == null ? "You're back in the game." : by.getName().getString() + " brought you back.", "fracture-smp:revive_beacon");
        p.getEntityWorld().getServer().getPlayerManager().broadcast(Msg.good(p.getName().getString() + " was revived!"), false);
    }

    public static String reviveCmd(ServerPlayerEntity by, ServerPlayerEntity target, boolean free) {
        Profile tp = Data.I.profile(target);
        if (!tp.eliminated) return target.getName().getString() + " isn't out.";
        if (!free) {
            var inv = by.getInventory();
            int slot = -1;
            for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(ModItems.REVIVE_BEACON)) { slot = i; break; }
            if (slot < 0) return "You need a Revive Beacon (craft it or buy it in the shop).";
            inv.removeStack(slot, 1);
        }
        revive(target, by);
        return null;
    }

    public static String withdraw(ServerPlayerEntity p, int n) {
        if (!on(Mode.LIFESTEAL)) return "Lifesteal is off.";
        Profile pr = Data.I.profile(p);
        if (n < 1 || pr.hearts - n < 1) return "You must keep at least 1 heart (you have " + pr.hearts + ").";
        pr.hearts -= n;
        applyHealth(p);
        Economy.give(p, new ItemStack(ModItems.HEART_CRYSTAL, n));
        return null;
    }

    /** Heart Crystal right-click. */
    public static boolean useHeart(ServerPlayerEntity p) {
        if (!on(Mode.LIFESTEAL)) { Msg.bar(p, Msg.bad("Lifesteal is off.")); return false; }
        Profile pr = Data.I.profile(p);
        if (pr.hearts >= Config.I.lifestealMaxHearts) { Msg.bar(p, Msg.bad("You're at the max of " + Config.I.lifestealMaxHearts + " hearts.")); return false; }
        pr.hearts++;
        applyHealth(p);
        p.heal(2);
        Msg.bar(p, Text.literal("❤ " + pr.hearts + " hearts").formatted(Formatting.RED));
        Msg.sound(p, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        Economy.checkAchievements(p);
        return true;
    }

    // ================================================================ last life colours

    static void colourLives(ServerPlayerEntity p) {
        Scoreboard sb = p.getEntityWorld().getServer().getScoreboard();
        int lives = Data.I.profile(p).lives;
        String name = lives >= 3 ? "fr_life3" : lives == 2 ? "fr_life2" : lives == 1 ? "fr_life1" : "fr_life0";
        Formatting col = lives >= 3 ? Formatting.GREEN : lives == 2 ? Formatting.YELLOW : lives == 1 ? Formatting.RED : Formatting.GRAY;
        Team t = sb.getTeam(name);
        if (t == null) { t = sb.addTeam(name); t.setColor(col); t.setFriendlyFireAllowed(true); }
        sb.addScoreHolderToTeam(p.getNameForScoreboard(), t);
    }

    static void clearLifeTeams(MinecraftServer s) {
        Scoreboard sb = s.getScoreboard();
        for (String n : List.of("fr_life3", "fr_life2", "fr_life1", "fr_life0")) { Team t = sb.getTeam(n); if (t != null) sb.removeTeam(t); }
    }

    /** Trust teams + last life rules for who can hurt whom. */
    public static boolean allowDamage(LivingEntity victim, DamageSource src) {
        if (!(victim instanceof ServerPlayerEntity v) || !(src.getAttacker() instanceof ServerPlayerEntity a) || a == v) return true;
        if (on(Mode.TRUST_TEAMS)) {
            Profile vp = Data.I.profile(v), ap = Data.I.profile(a);
            if (vp.trusts.contains(a.getUuidAsString()) && ap.trusts.contains(v.getUuidAsString())) return false;
        }
        if (Clans.same(a, v)) return false; // clan friendly fire is off
        return true;
    }

    public static String trust(ServerPlayerEntity p, ServerPlayerEntity other, boolean yes) {
        if (p == other) return "You always trust yourself.";
        Profile pr = Data.I.profile(p);
        if (yes) {
            pr.trusts.add(other.getUuidAsString());
            boolean mutual = Data.I.profile(other).trusts.contains(p.getUuidAsString());
            Msg.toast(other, "✔ " + p.getName().getString() + " trusts you", mutual ? "You are allies now!" : "Trust them back from the Profiles tab or /trust " + p.getName().getString(), "minecraft:golden_carrot");
            return null;
        }
        pr.trusts.remove(other.getUuidAsString());
        Msg.toast(other, "✖ " + p.getName().getString() + " no longer trusts you", "Watch your back...", "minecraft:poisonous_potato");
        return null;
    }

    // ================================================================ timers

    static int tick = 0;
    static int randomIn = 0;

    public static void tick(MinecraftServer server) {
        tick++;
        if (tick % 20 != 0) return;
        long now = System.currentTimeMillis();
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();

        if (on(Mode.RANDOM_ITEMS)) {
            if (--randomIn <= 0) {
                randomIn = Math.max(5, Config.I.randomItemSeconds);
                for (ServerPlayerEntity p : players) {
                    if (p.isSpectator()) continue;
                    ItemStack s = Kits.randomItems(1).get(0);
                    Economy.give(p, s);
                    Msg.bar(p, Text.literal("✦ Random item: ").append(s.getName()).formatted(Formatting.LIGHT_PURPLE));
                }
            } else if (randomIn <= 5) for (ServerPlayerEntity p : players) Msg.bar(p, Text.literal("✦ Random item in " + randomIn + "...").formatted(Formatting.DARK_PURPLE));
        }

        if (on(Mode.MACE_WARS) && tick % (20 * Math.max(5, Config.I.maceWindChargeSeconds)) == 0) {
            for (ServerPlayerEntity p : players) if (!p.isSpectator() && count(p, Items.WIND_CHARGE) < 8) Economy.give(p, new ItemStack(Items.WIND_CHARGE));
        }

        if (on(Mode.BOUNTY_HUNTERS) && tick % (20 * 60 * Math.max(1, Config.I.bountyTargetMinutes)) == 20 && players.size() >= 2) {
            Random r = new Random();
            for (ServerPlayerEntity p : players) {
                List<ServerPlayerEntity> others = new ArrayList<>(players);
                others.remove(p);
                others.removeIf(ServerPlayerEntity::isSpectator);
                if (others.isEmpty()) continue;
                ServerPlayerEntity t = others.get(r.nextInt(others.size()));
                Data.I.profile(p).bountyTarget = t.getUuidAsString();
                Msg.toast(p, "☠ New target", "Hunt " + t.getName().getString() + " for 150 coins. Keep it secret!", "minecraft:skeleton_skull");
            }
        }

        if (on(Mode.GLITCH_POWERS)) {
            for (ServerPlayerEntity p : players) {
                Profile pr = Data.I.profile(p);
                if (pr.glitch.isEmpty() || now - pr.glitchRolled > Config.I.glitchRerollMinutes * 60_000L) Powers.rollGlitch(p, true);
            }
        }

        if (on(Mode.GEM_POWERS) || on(Mode.ELEMENTAL)) for (ServerPlayerEntity p : players) Powers.passives(p);

        if (on(Mode.MANHUNT) && !Data.I.runners.isEmpty()) {
            for (ServerPlayerEntity p : players) {
                if (Data.I.runners.contains(p.getUuidAsString())) continue;
                ServerPlayerEntity best = null;
                double bd = Double.MAX_VALUE;
                for (ServerPlayerEntity r : players) {
                    if (!Data.I.runners.contains(r.getUuidAsString()) || r.getEntityWorld() != p.getEntityWorld()) continue;
                    double d = r.squaredDistanceTo(p);
                    if (d < bd) { bd = d; best = r; }
                }
                if (best == null) continue;
                GlobalPos gp = GlobalPos.create(best.getEntityWorld().getRegistryKey(), best.getBlockPos());
                var inv = p.getInventory();
                for (int i = 0; i < inv.size(); i++) {
                    ItemStack s = inv.getStack(i);
                    if (s.isOf(Items.COMPASS)) {
                        s.set(DataComponentTypes.LODESTONE_TRACKER, new LodestoneTrackerComponent(Optional.of(gp), false));
                        if (p.getMainHandStack() == s || p.getOffHandStack() == s)
                            Msg.bar(p, Text.literal("◎ " + best.getName().getString() + " · " + (int) Math.sqrt(bd) + "m").formatted(Formatting.GOLD));
                    }
                }
            }
        }

        for (ServerPlayerEntity p : players) {
            Profile pr = Data.I.profile(p);
            if (pr.eliminated && anyElimination() && !p.isSpectator()) p.changeGameMode(GameMode.SPECTATOR);
        }
    }

    static int count(ServerPlayerEntity p, net.minecraft.item.Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) n += inv.getStack(i).getCount();
        return n;
    }

    // ================================================================ manhunt

    public static String manhunt(ServerPlayerEntity runner, boolean add) {
        if (add) Data.I.runners.add(runner.getUuidAsString()); else Data.I.runners.remove(runner.getUuidAsString());
        MinecraftServer s = runner.getEntityWorld().getServer();
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) setup(p);
        if (add) title(s, "§6MANHUNT", runner.getName().getString() + " is a runner!");
        return null;
    }

    public static String hunterBots(ServerPlayerEntity runner, int n, BotDifficulty d) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Vec3d at = runner.getEntityPos().add(Math.cos(a) * 24, 0, Math.sin(a) * 24);
            int y = runner.getEntityWorld().getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) at.x, (int) at.z);
            try {
                BotEntity b = BotManager.summon(runner.getEntityWorld(), new Vec3d(at.x, y, at.z), 0, BotManager.uniqueName("Hunter"), d, null);
                b.mode = BotMode.ATTACK;
                b.attackTarget = runner.getUuid();
            } catch (Exception e) { return e.getMessage(); }
        }
        if (!Data.I.runners.contains(runner.getUuidAsString())) manhunt(runner, true);
        return null;
    }

    static void title(MinecraftServer s, String title, String sub) {
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title)));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(sub).formatted(Formatting.GRAY)));
            Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
    }
}
