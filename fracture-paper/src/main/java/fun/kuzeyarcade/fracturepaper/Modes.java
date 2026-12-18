package fun.kuzeyarcade.fracturepaper;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

/** The SMP modes an op can switch on in any mix. */
public final class Modes {
    private Modes() {}

    public enum Mode {
        LIFESTEAL("Lifesteal", "Hearts & lives", Material.RED_DYE, "Kill a player to steal a heart. Die and lose one. At 0 hearts you become a spectator until a Revive Beacon brings you back. /withdraw turns hearts into items."),
        LAST_LIFE("Last Life", "Hearts & lives", Material.LIME_DYE, "Everyone has 3 lives. Your name turns green, yellow, then red. Red players may attack anyone and win a life back with a kill. 0 lives = spectator."),
        ONE_HEART("One Heart", "Hearts & lives", Material.POPPY, "Everyone has one single heart. One hit can end you. Dying makes you a spectator until revived."),
        GEM_POWERS("Gem Powers", "Powers", Material.AMETHYST_CLUSTER, "Every player carries a power gem (Ember, Gale, Vital, Stone, Tide, Fortune, Shadow) with a passive bonus and two abilities: F and Sneak+F. Gems lose energy when you die."),
        GLITCH_POWERS("Glitch Powers", "Powers", Material.COMMAND_BLOCK, "You get a random glitch power (Blink, Lag Spike, Clone, Gravity Bug, Packet Loss, Corrupt). It re-rolls when you die and every 30 minutes."),
        ELEMENTAL("Elemental SMP", "Powers", Material.BLAZE_POWDER, "Pick an element: Fire, Water, Earth, Air, Lightning or Ice. Each has a passive and two abilities on F and Sneak+F."),
        ORBITAL_WARS("Orbital Wars", "PvP chaos", Material.TNT, "Everyone gets an Orbital Core every 10 minutes: right-click to drop a ring of TNT where you look. Every player kill drops another core."),
        MACE_WARS("Mace Wars", "PvP chaos", Material.MACE, "Everyone gets a mace and regular wind charges. Mace kills pay double coins."),
        BOUNTY_HUNTERS("Bounty Hunters", "PvP chaos", Material.SKELETON_SKULL, "Every 15 minutes you get a secret target worth 150 coins. Kill streaks put a bounty on your own head."),
        RANDOM_ITEMS("Random Items", "Party games", Material.BUNDLE, "Every minute every player gets a random item. Anything can drop!"),
        MANHUNT("Manhunt", "Party games", Material.COMPASS, "Runners must beat the Ender Dragon. Hunters get a compass that tracks the nearest runner. /manhunt runner <player>."),
        TRUST_TEAMS("Trust Teams", "Party games", Material.GOLDEN_CARROT, "Trust another player and if they trust you back, you can't hurt each other. Betray someone who trusts you and you become a Traitor with a bounty.");

        public final String title, category, desc;
        public final Material icon;
        Mode(String title, String category, Material icon, String desc) { this.title = title; this.category = category; this.icon = icon; this.desc = desc; }

        public static Mode parse(String s) {
            for (Mode m : values()) if (m.name().equalsIgnoreCase(s) || m.title.equalsIgnoreCase(s.replace('_', ' ')) || m.name().replace("_", "").equalsIgnoreCase(s)) return m;
            return null;
        }
    }

    public static boolean on(Mode m) { return Store.I.modes.contains(m.name()); }

    public record Preset(String id, String title, Material icon, String desc, List<Mode> modes) {}
    public static final List<Preset> PRESETS = List.of(
        new Preset("lifesteal", "Classic Lifesteal", Material.RED_DYE, "Lifesteal + Bounty Hunters. The classic heart-stealing SMP.", List.of(Mode.LIFESTEAL, Mode.BOUNTY_HUNTERS)),
        new Preset("gems", "Gem SMP", Material.AMETHYST_CLUSTER, "Gem Powers + Lifesteal + Trust Teams. Powers, hearts and alliances.", List.of(Mode.GEM_POWERS, Mode.LIFESTEAL, Mode.TRUST_TEAMS)),
        new Preset("chaos", "Chaos SMP", Material.TNT, "Glitch Powers + Orbital Wars + Mace Wars + Random Items. Pure chaos.", List.of(Mode.GLITCH_POWERS, Mode.ORBITAL_WARS, Mode.MACE_WARS, Mode.RANDOM_ITEMS)),
        new Preset("elements", "Elemental Wars", Material.BLAZE_POWDER, "Elemental SMP + Last Life + Bounty Hunters.", List.of(Mode.ELEMENTAL, Mode.LAST_LIFE, Mode.BOUNTY_HUNTERS)),
        new Preset("hardcore", "Hardcore", Material.POPPY, "One Heart + Trust Teams. One hit and you're out.", List.of(Mode.ONE_HEART, Mode.TRUST_TEAMS)),
        new Preset("off", "Plain Survival", Material.GRASS_BLOCK, "Every mode off. Just the plugins and you.", List.of()));

    public static String preset(String id) {
        Preset pr = null;
        for (Preset p : PRESETS) if (p.id.equalsIgnoreCase(id)) pr = p;
        if (pr == null) return "Presets: lifesteal, gems, chaos, elements, hardcore, off.";
        for (Mode m : Mode.values()) if (on(m) && !pr.modes.contains(m)) toggle(m, false);
        for (Mode m : pr.modes) if (!on(m)) toggle(m, true);
        T.all("<gold>★ Preset: <yellow>" + pr.title + "</yellow> <gray>" + pr.desc);
        return null;
    }

    public static String toggle(Mode m, boolean enable) {
        if (enable == on(m)) return m.title + " is already " + (enable ? "on" : "off") + ".";
        if (enable) Store.I.modes.add(m.name()); else Store.I.modes.remove(m.name());
        for (Player p : Bukkit.getOnlinePlayers()) {
            setup(p);
            p.sendMessage(T.c(T.PREFIX + (enable ? "<green>▶ Mode ON: <white>" : "<red>■ Mode OFF: <white>") + m.title));
            if (enable) p.sendMessage(T.c("<gray>" + m.desc));
            T.sound(p, enable ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1f);
        }
        if (!enable && !anyElimination())
            for (Player p : Bukkit.getOnlinePlayers()) if (Store.I.profile(p).eliminated) revive(p, null);
        if (m == Mode.LAST_LIFE && !enable) clearLifeTeams();
        Store.save();
        return null;
    }

    // ================================================================ per-player setup

    static NamespacedKey healthKey() { return new NamespacedKey(FracturePlugin.get(), "mode_hearts"); }

    public static void setup(Player p) {
        Profile pr = Store.I.profile(p);
        if (pr.hearts < 0) pr.hearts = Cfg.startHearts;
        if (pr.lives < 0) pr.lives = Cfg.lastLifeLives;
        applyHealth(p);
        if (pr.eliminated && anyElimination() && p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
        if (on(Mode.LAST_LIFE)) colourLives(p);
        if (on(Mode.GEM_POWERS)) Powers.ensureGem(p);
        if (on(Mode.GLITCH_POWERS) && pr.glitch.isEmpty()) Powers.rollGlitch(p, true);
        if (on(Mode.ELEMENTAL) && pr.element.isEmpty()) {
            Powers.Power e = Powers.ELEMENTS.get(new Random().nextInt(Powers.ELEMENTS.size()));
            pr.element = e.id();
            T.toast(p, T.hex(e.color()) + "✦ Your element: " + e.name(), "Change it in /fracture → Powers. F: " + e.a1().name() + ", Sneak+F: " + e.a2().name());
        }
        if (on(Mode.MACE_WARS) && !has(p, Material.MACE)) Items.give(p, new ItemStack(Material.MACE));
        if (on(Mode.MANHUNT) && !Store.I.runners.contains(p.getUniqueId().toString()) && !Store.I.runners.isEmpty() && !has(p, Material.COMPASS))
            Items.give(p, new ItemStack(Material.COMPASS));
    }

    static boolean anyElimination() { return on(Mode.LIFESTEAL) || on(Mode.LAST_LIFE) || on(Mode.ONE_HEART); }

    static boolean has(Player p, Material m) {
        for (ItemStack s : p.getInventory().getContents()) if (s != null && s.getType() == m) return true;
        return false;
    }

    public static void applyHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) return;
        Profile pr = Store.I.profile(p);
        double target = 20;
        if (on(Mode.ONE_HEART)) target = 2;
        else if (on(Mode.LIFESTEAL)) target = Math.max(1, pr.hearts) * 2;
        a.removeModifier(healthKey());
        if (target != 20) a.addModifier(new AttributeModifier(healthKey(), target - 20, AttributeModifier.Operation.ADD_NUMBER));
        if (p.getHealth() > a.getValue()) p.setHealth(a.getValue());
    }

    // ================================================================ deaths & kills

    public static void onDeath(Player victim, Player killer, List<ItemStack> drops) {
        Profile vp = Store.I.profile(victim);
        if (on(Mode.GEM_POWERS)) Powers.takeGems(victim, drops);

        if (on(Mode.LIFESTEAL) && (killer != null || Cfg.naturalDeathCosts)) {
            vp.hearts--;
            if (killer != null) {
                Profile kp = Store.I.profile(killer);
                if (kp.hearts < Cfg.maxHearts) { kp.hearts++; applyHealth(killer); T.bar(killer, "<red>❤ +1 heart (" + kp.hearts + ")"); }
                else Items.give(killer, Items.heart(1));
                Economy.checkAchievements(killer);
            }
            if (vp.hearts <= 0) eliminate(victim, "ran out of hearts");
        }
        if (on(Mode.LAST_LIFE)) {
            vp.lives--;
            if (killer != null && Store.I.profile(killer).lives == 1) {
                Store.I.profile(killer).lives = 2;
                colourLives(killer);
                T.toast(killer, "<green>♥ Life regained", "A red player's kill wins a life back.");
            }
            if (vp.lives <= 0) eliminate(victim, "lost their last life");
            else T.all("<yellow>" + victim.getName() + " has " + vp.lives + (vp.lives == 1 ? " life left. They are <red>RED</red> now!" : " lives left."));
        }
        if (on(Mode.ONE_HEART)) eliminate(victim, "fell with one heart");
        if (on(Mode.GEM_POWERS)) {
            vp.gemEnergy = Math.max(0, vp.gemEnergy - 1);
            if (killer != null) { Profile kp = Store.I.profile(killer); kp.gemEnergy = Math.min(5, kp.gemEnergy + 1); }
        }
        if (on(Mode.GLITCH_POWERS)) vp.glitch = "";
        if (on(Mode.ORBITAL_WARS) && killer != null) drops.add(Items.core(1));
        if (on(Mode.TRUST_TEAMS) && killer != null && vp.trusts.contains(killer.getUniqueId().toString())) {
            Profile kp = Store.I.profile(killer);
            vp.trusts.remove(killer.getUniqueId().toString());
            T.all("<red><b>" + killer.getName() + " BETRAYED " + victim.getName() + "!");
            Economy.addBounty(killer, 200, "traitor");
            kp.title = "Traitor";
        }
        if (on(Mode.MANHUNT) && Store.I.runners.remove(victim.getUniqueId().toString())) {
            T.all("<red>Runner " + victim.getName() + " was caught!");
            if (Store.I.runners.isEmpty()) titleAll("<red><b>HUNTERS WIN", "<gray>Every runner was caught");
        }
    }

    public static void onKilledOther(Player killer, LivingEntity dead) {
        if (dead instanceof EnderDragon && on(Mode.MANHUNT) && !Store.I.runners.isEmpty()) {
            titleAll("<green><b>RUNNERS WIN", "<gray>" + killer.getName() + " killed the Ender Dragon");
            Store.I.runners.clear();
        }
    }

    public static void eliminate(Player p, String why) {
        Profile pr = Store.I.profile(p);
        if (pr.eliminated) return;
        pr.eliminated = true;
        T.all("<red>☠ " + p.getName() + " " + why + " and is OUT! A Revive Beacon can bring them back.");
        for (Player o : Bukkit.getOnlinePlayers()) T.sound(o, Sound.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
    }

    public static void afterRespawn(Player p) {
        Profile pr = Store.I.profile(p);
        if (on(Mode.GLITCH_POWERS) && pr.glitch.isEmpty()) Powers.rollGlitch(p, true);
        Powers.giveBackGems(p);
        setup(p);
        if (pr.eliminated && anyElimination()) T.title(p, "<red>☠ You are out", "<gray>A friend's Revive Beacon brings you back");
    }

    public static void revive(Player p, Player by) {
        Profile pr = Store.I.profile(p);
        pr.eliminated = false;
        if (pr.hearts < 3) pr.hearts = Math.max(3, Cfg.startHearts / 2);
        if (pr.lives <= 0) pr.lives = 1;
        p.setGameMode(GameMode.SURVIVAL);
        if (by != null) p.teleport(by.getLocation());
        applyHealth(p);
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        if (on(Mode.LAST_LIFE)) colourLives(p);
        T.title(p, "<aqua>✚ Revived!", by == null ? "<gray>You're back in the game" : "<gray>" + by.getName() + " brought you back");
        T.all("<green>" + p.getName() + " was revived!");
    }

    public static String reviveWithBeacon(Player by, Player target) {
        if (!Store.I.profile(target).eliminated) return target.getName() + " isn't out.";
        if (!Items.takeId(by, "revive_beacon", 1)) return "You need a Revive Beacon (craft it or buy it in the shop).";
        revive(target, by);
        return null;
    }

    public static String withdraw(Player p, int n) {
        if (!on(Mode.LIFESTEAL)) return "Lifesteal is off.";
        Profile pr = Store.I.profile(p);
        if (n < 1 || pr.hearts - n < 1) return "You must keep at least 1 heart (you have " + pr.hearts + ").";
        pr.hearts -= n;
        applyHealth(p);
        Items.give(p, Items.heart(n));
        return null;
    }

    public static boolean useHeart(Player p) {
        if (!on(Mode.LIFESTEAL)) { T.bar(p, "<red>Lifesteal is off."); return false; }
        Profile pr = Store.I.profile(p);
        if (pr.hearts >= Cfg.maxHearts) { T.bar(p, "<red>You're at the max of " + Cfg.maxHearts + " hearts."); return false; }
        pr.hearts++;
        applyHealth(p);
        Powers.heal(p, 2);
        T.bar(p, "<red>❤ " + pr.hearts + " hearts");
        T.sound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        Economy.checkAchievements(p);
        return true;
    }

    // ================================================================ last life colours

    static void colourLives(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        int lives = Store.I.profile(p).lives;
        String name = lives >= 3 ? "fr_life3" : lives == 2 ? "fr_life2" : lives == 1 ? "fr_life1" : "fr_life0";
        NamedTextColor col = lives >= 3 ? NamedTextColor.GREEN : lives == 2 ? NamedTextColor.YELLOW : lives == 1 ? NamedTextColor.RED : NamedTextColor.GRAY;
        Team t = sb.getTeam(name);
        if (t == null) { t = sb.registerNewTeam(name); t.color(col); t.setAllowFriendlyFire(true); }
        t.addEntry(p.getName());
    }

    static void clearLifeTeams() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String n : List.of("fr_life3", "fr_life2", "fr_life1", "fr_life0")) { Team t = sb.getTeam(n); if (t != null) t.unregister(); }
    }

    // ================================================================ trust

    public static boolean trusted(Player a, Player b) {
        if (!on(Mode.TRUST_TEAMS)) return false;
        return Store.I.profile(a).trusts.contains(b.getUniqueId().toString()) && Store.I.profile(b).trusts.contains(a.getUniqueId().toString());
    }

    /** Trust teams and clans: who may hurt whom. */
    public static boolean allowDamage(Player victim, Player attacker) {
        if (victim == attacker) return true;
        if (trusted(victim, attacker)) return false;
        return !Clans.same(attacker, victim);
    }

    public static String trust(Player p, Player other, boolean yes) {
        if (p == other) return "You always trust yourself.";
        Profile pr = Store.I.profile(p);
        if (yes) {
            pr.trusts.add(other.getUniqueId().toString());
            boolean mutual = Store.I.profile(other).trusts.contains(p.getUniqueId().toString());
            T.toast(other, "<green>✔ " + p.getName() + " trusts you", mutual ? "You are allies now!" : "Trust them back: /trust " + p.getName());
            return null;
        }
        pr.trusts.remove(other.getUniqueId().toString());
        T.toast(other, "<red>✖ " + p.getName() + " no longer trusts you", "Watch your back...");
        return null;
    }

    // ================================================================ timers (every second)

    static int sec = 0, randomIn = 0;

    public static void tick() {
        sec++;
        long now = System.currentTimeMillis();
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (on(Mode.RANDOM_ITEMS)) {
            if (--randomIn <= 0) {
                randomIn = Math.max(5, Cfg.randomItemSeconds);
                for (Player p : players) {
                    if (p.getGameMode() == GameMode.SPECTATOR) continue;
                    ItemStack s = Kits.randomItems(1).get(0);
                    Items.give(p, s);
                    T.bar(p, "<light_purple>✦ Random item: " + T.pretty(s.getType().name()) + " x" + s.getAmount());
                }
            } else if (randomIn <= 5) for (Player p : players) T.bar(p, "<dark_purple>✦ Random item in " + randomIn + "...");
        }

        if (on(Mode.MACE_WARS) && sec % Math.max(5, Cfg.maceWindSeconds) == 0)
            for (Player p : players) if (p.getGameMode() != GameMode.SPECTATOR && Items.count(p, Material.WIND_CHARGE) < 8) Items.give(p, new ItemStack(Material.WIND_CHARGE));

        if (on(Mode.ORBITAL_WARS) && sec % (60 * Math.max(1, Cfg.orbitalCoreMinutes)) == 0)
            for (Player p : players) if (p.getGameMode() != GameMode.SPECTATOR && Items.countId(p, "orbital_core") < 3) { Items.give(p, Items.core(1)); T.bar(p, "<gold>☄ +1 Orbital Core"); }

        if (on(Mode.BOUNTY_HUNTERS) && sec % (60 * Math.max(1, Cfg.bountyTargetMinutes)) == 1 && players.size() >= 2) {
            Random r = new Random();
            for (Player p : players) {
                List<Player> others = new ArrayList<>(players);
                others.remove(p);
                others.removeIf(o -> o.getGameMode() == GameMode.SPECTATOR);
                if (others.isEmpty()) continue;
                Player t = others.get(r.nextInt(others.size()));
                Store.I.profile(p).bountyTarget = t.getUniqueId().toString();
                T.toast(p, "<red>☠ New target", "Hunt " + t.getName() + " for 150 coins. Keep it secret!");
            }
        }

        if (on(Mode.GLITCH_POWERS))
            for (Player p : players) {
                Profile pr = Store.I.profile(p);
                if (pr.glitch.isEmpty() || now - pr.glitchRolled > Cfg.glitchRerollMinutes * 60_000L) Powers.rollGlitch(p, true);
            }

        if (on(Mode.GEM_POWERS) || on(Mode.ELEMENTAL)) for (Player p : players) Powers.passives(p);
        if (on(Mode.GEM_POWERS) || on(Mode.ELEMENTAL) || on(Mode.GLITCH_POWERS)) for (Player p : players) Powers.hud(p);

        if (on(Mode.MANHUNT) && !Store.I.runners.isEmpty()) {
            for (Player p : players) {
                if (Store.I.runners.contains(p.getUniqueId().toString())) continue;
                Player best = null;
                double bd = Double.MAX_VALUE;
                for (Player r : players) {
                    if (!Store.I.runners.contains(r.getUniqueId().toString()) || r.getWorld() != p.getWorld()) continue;
                    double d = r.getLocation().distanceSquared(p.getLocation());
                    if (d < bd) { bd = d; best = r; }
                }
                if (best == null) continue;
                for (ItemStack s : p.getInventory().getContents()) {
                    if (s == null || s.getType() != Material.COMPASS) continue;
                    CompassMeta m = (CompassMeta) s.getItemMeta();
                    m.setLodestone(best.getLocation());
                    m.setLodestoneTracked(false);
                    s.setItemMeta(m);
                }
                if (p.getInventory().getItemInMainHand().getType() == Material.COMPASS || p.getInventory().getItemInOffHand().getType() == Material.COMPASS)
                    T.bar(p, "<gold>◎ " + best.getName() + " · " + (int) Math.sqrt(bd) + "m");
            }
        }

        for (Player p : players) {
            Profile pr = Store.I.profile(p);
            if (pr.eliminated && anyElimination() && p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
        }
    }

    public static String manhunt(Player runner, boolean add) {
        if (add) Store.I.runners.add(runner.getUniqueId().toString()); else Store.I.runners.remove(runner.getUniqueId().toString());
        for (Player p : Bukkit.getOnlinePlayers()) setup(p);
        if (add) titleAll("<gold><b>MANHUNT", "<gray>" + runner.getName() + " is a runner!");
        return null;
    }

    static void titleAll(String title, String sub) {
        for (Player p : Bukkit.getOnlinePlayers()) { T.title(p, title, sub); T.sound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f); }
    }
}
