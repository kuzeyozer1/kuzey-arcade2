package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/** Gem Powers, Glitch Powers and Elemental SMP: a passive plus two abilities. F = ability 1, Sneak + F = ability 2. */
public final class Powers {
    private Powers() {}

    public interface Act { boolean run(Player p); }
    public record Ability(String name, int cooldown, String desc, Act act) {}
    public record Power(String id, String name, String kind, int color, Material icon, String passive, Ability a1, Ability a2) {}

    static final Random R = new Random();

    // ================================================================ helpers

    public static boolean foe(Player p, Entity e) {
        if (!(e instanceof LivingEntity le) || e == p || le.isDead()) return false;
        if (e instanceof Player o) {
            if (o.getGameMode() == GameMode.SPECTATOR || o.getGameMode() == GameMode.CREATIVE) return false;
            if (Modes.trusted(p, o)) return false;
            if (Clans.same(p, o)) return false;
            return true;
        }
        if (e instanceof Wolf w && w.isTamed() && p.equals(w.getOwner())) return false;
        return e instanceof Enemy;
    }

    static List<LivingEntity> foes(Player p, double r) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation(), r))
            if (foe(p, e) && e.getLocation().distanceSquared(p.getLocation()) <= r * r) out.add(e);
        return out;
    }

    /** The foe closest to where you're looking. */
    static LivingEntity aim(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        LivingEntity best = null;
        double bestScore = 0.93;
        for (LivingEntity e : foes(p, range)) {
            Vector to = e.getEyeLocation().toVector().subtract(eye.toVector()).normalize();
            double dot = to.dot(look);
            if (dot > bestScore && p.hasLineOfSight(e)) { bestScore = dot; best = e; }
        }
        return best;
    }

    static void push(Entity e, Vector v) { e.setVelocity(e.getVelocity().add(v)); }

    static void effect(LivingEntity e, PotionEffectType t, int ticks, int amp) { e.addPotionEffect(new PotionEffect(t, ticks, amp, false, true, true)); }

    static void fx(Location at, Particle type, int n, double spread, double speed) {
        Location l = at.clone().add(0, 1, 0);
        if (type == Particle.DUST) at.getWorld().spawnParticle(type, l, n, spread, spread * 0.7, spread, speed, new Particle.DustOptions(Color.RED, 1.2f));
        else if (type == Particle.BLOCK) at.getWorld().spawnParticle(type, l, n, spread, spread * 0.7, spread, speed, Material.STONE.createBlockData());
        else at.getWorld().spawnParticle(type, l, n, spread, spread * 0.7, spread, speed);
    }

    static void snd(Location at, Sound s, float pitch) { at.getWorld().playSound(at, s, SoundCategory.PLAYERS, 1.2f, pitch); }

    static void ring(Location c, double r, Particle type) {
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI / 20;
            Location l = c.clone().add(Math.cos(a) * r, 0.3, Math.sin(a) * r);
            if (type == Particle.BLOCK) c.getWorld().spawnParticle(type, l, 2, 0, 0.05, 0, 0, Material.STONE.createBlockData());
            else if (type == Particle.DUST) c.getWorld().spawnParticle(type, l, 1, 0, 0.05, 0, 0, new Particle.DustOptions(Color.RED, 1.2f));
            else c.getWorld().spawnParticle(type, l, 1, 0, 0.05, 0, 0);
        }
    }

    static boolean dash(Player p, double power, Particle trail) {
        Vector look = p.getLocation().getDirection();
        push(p, new Vector(look.getX() * power, Math.max(0.35, look.getY() * power * 0.6 + 0.3), look.getZ() * power));
        fx(p.getLocation(), trail, 30, 0.4, 0.05);
        snd(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.2f);
        return true;
    }

    static boolean blink(Player p, double dist) {
        Location start = p.getLocation();
        Vector look = start.getDirection().setY(0);
        if (look.lengthSquared() < 1e-4) return false;
        look.normalize();
        for (double d = dist; d >= 2; d -= 1) {
            Location to = start.clone().add(look.clone().multiply(d));
            Block b = to.getBlock();
            if (b.isPassable() && b.getRelative(0, 1, 0).isPassable() && !b.isLiquid()) {
                fx(start, Particle.REVERSE_PORTAL, 30, 0.3, 0.2);
                to.setY(Math.floor(to.getY()));
                p.teleport(to);
                fx(to, Particle.PORTAL, 40, 0.3, 0.4);
                snd(to, Sound.ENTITY_ENDERMAN_TELEPORT, 1.3f);
                return true;
            }
        }
        T.bar(p, "<red>No space to blink there.");
        return false;
    }

    static boolean aoe(Player p, double r, double dmg, PotionEffectType type, int ticks, int amp, Particle part, Sound s, Vector knock) {
        List<LivingEntity> list = foes(p, r);
        ring(p.getLocation(), r, part);
        snd(p.getLocation(), s, 1f);
        for (LivingEntity e : list) {
            if (dmg > 0) e.damage(dmg, p);
            if (type != null) effect(e, type, ticks, amp);
            if (knock != null) {
                Vector away = e.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
                if (away.lengthSquared() > 1e-4) away.normalize();
                push(e, new Vector(away.getX() * knock.getX(), knock.getY(), away.getZ() * knock.getZ()));
            }
            fx(e.getLocation(), part, 12, 0.3, 0.02);
        }
        return true;
    }

    static boolean self(Player p, Particle part, Sound s, Object... effects) {
        for (int i = 0; i + 2 < effects.length; i += 3) effect(p, (PotionEffectType) effects[i], (Integer) effects[i + 1], (Integer) effects[i + 2]);
        fx(p.getLocation(), part, 30, 0.5, 0.05);
        snd(p.getLocation(), s, 1.2f);
        return true;
    }

    static boolean fireballs(Player p, int n) {
        Vector look = p.getLocation().getDirection();
        for (int i = 0; i < n; i++) {
            Vector v = look.clone().rotateAroundY((i - (n - 1) / 2.0) * 0.12).normalize().multiply(1.6);
            SmallFireball f = p.launchProjectile(SmallFireball.class, v);
            f.setDirection(v);
        }
        snd(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.9f);
        return true;
    }

    static boolean lightning(Player p, double range) {
        LivingEntity t = aim(p, range);
        if (t == null) { T.bar(p, "<red>Look at a target first."); return false; }
        t.getWorld().strikeLightning(t.getLocation());
        return true;
    }

    static boolean drain(Player p) {
        LivingEntity t = aim(p, 16);
        if (t == null) { T.bar(p, "<red>Look at a target first."); return false; }
        t.damage(5, p);
        heal(p, 5);
        Location a = p.getEyeLocation(), b = t.getEyeLocation();
        for (int i = 0; i <= 20; i++) {
            Location at = a.clone().add(b.clone().subtract(a).toVector().multiply(i / 20.0));
            p.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xFF2244), 1.2f));
        }
        snd(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f);
        return true;
    }

    public static void heal(LivingEntity e, double amount) {
        var a = e.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        double max = a == null ? 20 : a.getValue();
        e.setHealth(Math.min(max, e.getHealth() + amount));
    }

    static boolean freezeRay(Player p) {
        LivingEntity t = aim(p, 20);
        if (t == null) { T.bar(p, "<red>Look at a target first."); return false; }
        t.setFreezeTicks(240);
        effect(t, PotionEffectType.SLOWNESS, 80, 3);
        Location a = p.getEyeLocation(), b = t.getEyeLocation();
        for (int i = 0; i <= 24; i++) p.getWorld().spawnParticle(Particle.SNOWFLAKE, a.clone().add(b.clone().subtract(a).toVector().multiply(i / 24.0)), 2, 0.05, 0.05, 0.05, 0);
        snd(t.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.6f);
        return true;
    }

    static boolean wither(Player p) {
        LivingEntity t = aim(p, 18);
        if (t == null) { T.bar(p, "<red>Look at a target first."); return false; }
        effect(t, PotionEffectType.WITHER, 80, 1);
        effect(t, PotionEffectType.NAUSEA, 100, 0);
        fx(t.getLocation(), Particle.SQUID_INK, 30, 0.4, 0.05);
        snd(t.getLocation(), Sound.ENTITY_WITHER_SHOOT, 1.4f);
        return true;
    }

    static boolean wind(Player p) {
        Vector look = p.getLocation().getDirection();
        for (int i = -1; i <= 1; i++) p.launchProjectile(WindCharge.class, look.clone().rotateAroundY(i * 0.18).multiply(1.6));
        return true;
    }

    static boolean snowballs(Player p) {
        Vector look = p.getLocation().getDirection();
        for (int i = 0; i < 8; i++) p.launchProjectile(Snowball.class, look.clone().rotateAroundY((i - 4) * 0.07).add(new Vector(0, (i % 3) * 0.05, 0)).multiply(1.8));
        aoe(p, 5, 0, PotionEffectType.SLOWNESS, 60, 1, Particle.SNOWFLAKE, Sound.ENTITY_SNOW_GOLEM_SHOOT, null);
        return true;
    }

    static final Map<UUID, List<UUID>> clones = new HashMap<>();

    /** Clone: two shadow wolves fight for you for 20 seconds. */
    static boolean decoys(Player p) {
        List<UUID> ids = new ArrayList<>();
        LivingEntity target = aim(p, 24);
        for (int i = 0; i < 2; i++) {
            Location at = p.getLocation().add(i == 0 ? 1.5 : -1.5, 0, 0);
            Wolf w = p.getWorld().spawn(at, Wolf.class, wolf -> {
                wolf.setTamed(true);
                wolf.setOwner(p);
                wolf.customName(T.c("<aqua>" + p.getName() + "'s clone"));
                wolf.setCustomNameVisible(true);
                wolf.setPersistent(false);
                wolf.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 400, 1, false, false));
                wolf.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 400, 1, false, false));
            });
            if (target != null) w.setTarget(target);
            ids.add(w.getUniqueId());
            Bukkit.getScheduler().runTaskLater(FracturePlugin.get(), () -> { if (w.isValid()) { fx(w.getLocation(), Particle.GLOW, 20, 0.3, 0.05); w.remove(); } }, 400);
        }
        clones.put(p.getUniqueId(), ids);
        fx(p.getLocation(), Particle.GLOW, 40, 1, 0.05);
        snd(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f);
        return true;
    }

    static boolean swapWithClone(Player p) {
        for (UUID id : clones.getOrDefault(p.getUniqueId(), List.of())) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                Location a = p.getLocation(), c = e.getLocation();
                c.setYaw(a.getYaw()); c.setPitch(a.getPitch());
                p.teleport(c);
                e.teleport(a);
                fx(c, Particle.GLOW, 30, 0.4, 0.05);
                return true;
            }
        }
        T.bar(p, "<red>No clone to swap with. Use Clone first.");
        return false;
    }

    static final Map<UUID, Location> lastSpot = new HashMap<>();

    static boolean blinkBack(Player p) {
        Location to = lastSpot.remove(p.getUniqueId());
        if (to == null || to.getWorld() != p.getWorld()) { T.bar(p, "<red>Blink somewhere first."); return false; }
        p.teleport(to);
        fx(to, Particle.REVERSE_PORTAL, 40, 0.3, 0.3);
        return true;
    }

    static boolean glow(Player p, double r) {
        int n = 0;
        for (LivingEntity e : foes(p, r)) { effect(e, PotionEffectType.GLOWING, 200, 0); n++; }
        snd(p.getLocation(), Sound.BLOCK_BELL_USE, 1.5f);
        T.bar(p, "<gold>◎ Revealed " + n + " nearby");
        return true;
    }

    static boolean blindAll(Player p) { for (LivingEntity e : foes(p, 8)) effect(e, PotionEffectType.BLINDNESS, 80, 0); return true; }

    static boolean randomBuff(Player p) {
        List<PotionEffectType> good = List.of(PotionEffectType.STRENGTH, PotionEffectType.SPEED, PotionEffectType.REGENERATION, PotionEffectType.RESISTANCE, PotionEffectType.JUMP_BOOST, PotionEffectType.ABSORPTION);
        PotionEffectType e = good.get(R.nextInt(good.size()));
        effect(p, e, 200, 1);
        T.bar(p, "<light_purple>✦ " + T.pretty(e.getKey().getKey()) + " II");
        return self(p, Particle.WITCH, Sound.ENTITY_EVOKER_CAST_SPELL);
    }

    // ================================================================ the powers

    public static final List<Power> GEMS = List.of(
        new Power("ember", "Ember Gem", "gem", 0xFF6A2B, Material.RESIN_BRICK, "Fire Resistance",
            new Ability("Fireball Volley", 12, "3 fireballs where you look", p -> fireballs(p, 3)),
            new Ability("Flame Ring", 25, "Burn and push nearby foes", p -> { for (LivingEntity e : foes(p, 6)) e.setFireTicks(100); return aoe(p, 6, 4, null, 0, 0, Particle.FLAME, Sound.ITEM_FIRECHARGE_USE, new Vector(1.2, 0.5, 1.2)); })),
        new Power("gale", "Gale Gem", "gem", 0xBFEFFF, Material.PRISMARINE_CRYSTALS, "Speed + Jump Boost",
            new Ability("Dash", 6, "Burst forward", p -> dash(p, 2.2, Particle.CLOUD)),
            new Ability("Updraft", 22, "Launch nearby foes into the air", p -> aoe(p, 7, 0, PotionEffectType.SLOW_FALLING, 10, 0, Particle.GUST, Sound.ENTITY_BREEZE_WIND_BURST, new Vector(0.3, 1.3, 0.3)))),
        new Power("vital", "Vital Gem", "gem", 0xFF4D6D, Material.REDSTONE, "Regeneration",
            new Ability("Heal Burst", 30, "Heal yourself and trusted allies", p -> {
                heal(p, 10);
                for (Player o : p.getWorld().getPlayers()) if (o != p && o.getLocation().distanceSquared(p.getLocation()) < 64 && !foe(p, o)) heal(o, 6);
                return self(p, Particle.HEART, Sound.BLOCK_BEACON_POWER_SELECT, PotionEffectType.ABSORPTION, 200, 1); }),
            new Ability("Life Drain", 15, "Steal health from your target", Powers::drain)),
        new Power("stone", "Stone Gem", "gem", 0x8E8E8E, Material.FLINT, "Resistance",
            new Ability("Fortress", 35, "Huge defence for 6 seconds", p -> self(p, Particle.CRIT, Sound.BLOCK_ANVIL_LAND, PotionEffectType.RESISTANCE, 120, 2, PotionEffectType.ABSORPTION, 120, 2, PotionEffectType.SLOWNESS, 120, 0)),
            new Ability("Quake", 20, "Shake the ground: damage + slow", p -> aoe(p, 7, 5, PotionEffectType.SLOWNESS, 80, 2, Particle.BLOCK, Sound.ENTITY_WARDEN_ATTACK_IMPACT, new Vector(0.4, 0.4, 0.4)))),
        new Power("tide", "Tide Gem", "gem", 0x2B7BFF, Material.LAPIS_LAZULI, "Water Breathing + Dolphin's Grace",
            new Ability("Riptide Surge", 8, "Launch forward like a trident", p -> dash(p, 2.6, Particle.SPLASH)),
            new Ability("Whirlpool", 25, "Pull foes in and slow them", p -> {
                for (LivingEntity e : foes(p, 9)) push(e, p.getLocation().toVector().subtract(e.getLocation().toVector()).normalize().multiply(1.2).add(new Vector(0, 0.2, 0)));
                return aoe(p, 9, 2, PotionEffectType.SLOWNESS, 60, 1, Particle.BUBBLE_POP, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, null); })),
        new Power("fortune", "Fortune Gem", "gem", 0xFFD23F, Material.RAW_GOLD, "Haste II + Luck",
            new Ability("Treasure Sense", 30, "Reveal everyone within 40 blocks", p -> glow(p, 40)),
            new Ability("Golden Hour", 40, "Strength + Speed for 8 seconds", p -> self(p, Particle.WAX_ON, Sound.ENTITY_PLAYER_LEVELUP, PotionEffectType.STRENGTH, 160, 0, PotionEffectType.SPEED, 160, 1))),
        new Power("shadow", "Shadow Gem", "gem", 0x5A2B8A, Material.ECHO_SHARD, "Night Vision",
            new Ability("Vanish", 25, "Turn invisible for 6 seconds", p -> self(p, Particle.LARGE_SMOKE, Sound.ENTITY_ILLUSIONER_CAST_SPELL, PotionEffectType.INVISIBILITY, 120, 0, PotionEffectType.SPEED, 120, 0)),
            new Ability("Blackout", 30, "Blind nearby foes", p -> aoe(p, 8, 0, PotionEffectType.DARKNESS, 100, 0, Particle.SQUID_INK, Sound.ENTITY_WARDEN_SONIC_CHARGE, null) && blindAll(p))));

    public static final List<Power> GLITCHES = List.of(
        new Power("blink", "Blink", "glitch", 0xB04CFF, Material.ENDER_PEARL, "none",
            new Ability("Blink", 5, "Teleport 10 blocks forward", p -> { lastSpot.put(p.getUniqueId(), p.getLocation()); return blink(p, 10); }),
            new Ability("Rewind", 12, "Jump back to where you blinked from", Powers::blinkBack)),
        new Power("lag", "Lag Spike", "glitch", 0x57E8FF, Material.CLOCK, "none",
            new Ability("Lag Spike", 25, "Freeze nearby foes for 2.5 seconds", p -> aoe(p, 7, 0, PotionEffectType.SLOWNESS, 50, 9, Particle.ELECTRIC_SPARK, Sound.BLOCK_BEACON_DEACTIVATE, null)),
            new Ability("Overclock", 20, "Speed III for 5 seconds", p -> self(p, Particle.ELECTRIC_SPARK, Sound.BLOCK_BEACON_POWER_SELECT, PotionEffectType.SPEED, 100, 2, PotionEffectType.HASTE, 100, 1))),
        new Power("clone", "Clone", "glitch", 0x5CF2B4, Material.ARMOR_STAND, "none",
            new Ability("Clone", 45, "Two shadow wolves fight for you for 20s", Powers::decoys),
            new Ability("Swap", 10, "Swap places with a clone", Powers::swapWithClone)),
        new Power("gravity", "Gravity Bug", "glitch", 0xFFD23F, Material.FEATHER, "none",
            new Ability("Float", 22, "Nearby foes float helplessly", p -> aoe(p, 8, 0, PotionEffectType.LEVITATION, 50, 1, Particle.END_ROD, Sound.ENTITY_SHULKER_SHOOT, null)),
            new Ability("Moon Jump", 10, "Jump very high, land softly", p -> { push(p, new Vector(0, 1.6, 0)); return self(p, Particle.END_ROD, Sound.ENTITY_BREEZE_JUMP, PotionEffectType.SLOW_FALLING, 120, 0); })),
        new Power("packet", "Packet Loss", "glitch", 0xFF3B6B, Material.TNT_MINECART, "none",
            new Ability("Disconnect", 20, "Blast nearby foes far away", p -> aoe(p, 6, 3, null, 0, 0, Particle.EXPLOSION, Sound.ENTITY_GENERIC_EXPLODE, new Vector(2.2, 0.8, 2.2))),
            new Ability("Desync", 25, "Invisible for 4 seconds", p -> self(p, Particle.GLOW, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, PotionEffectType.INVISIBILITY, 80, 0))),
        new Power("corrupt", "Corrupt", "glitch", 0x9B3BD0, Material.WITHER_ROSE, "none",
            new Ability("Corrupt", 18, "Wither + nausea on your target", Powers::wither),
            new Ability("Random Buff", 30, "A random strong effect", Powers::randomBuff)));

    public static final List<Power> ELEMENTS = List.of(
        new Power("fire", "Fire", "element", 0xFF6A2B, Material.BLAZE_POWDER, "Fire Resistance",
            new Ability("Meteor", 18, "Rain 5 fireballs forward", p -> fireballs(p, 5)),
            new Ability("Flame Dash", 10, "Dash, burning foes you pass", p -> { dash(p, 2, Particle.FLAME); for (LivingEntity e : foes(p, 4)) e.setFireTicks(80); return true; })),
        new Power("water", "Water", "element", 0x2B7BFF, Material.HEART_OF_THE_SEA, "Water Breathing + Dolphin's Grace",
            new Ability("Tidal Wave", 20, "Wash foes away", p -> aoe(p, 8, 3, PotionEffectType.SLOWNESS, 40, 0, Particle.SPLASH, Sound.ENTITY_GENERIC_SPLASH, new Vector(1.6, 0.4, 1.6))),
            new Ability("Healing Rain", 35, "Regeneration II for 8 seconds", p -> self(p, Particle.DRIPPING_WATER, Sound.WEATHER_RAIN, PotionEffectType.REGENERATION, 160, 1))),
        new Power("earth", "Earth", "element", 0x7A5A3A, Material.MOSSY_COBBLESTONE, "Resistance",
            new Ability("Quake", 20, "Damage + slow everyone close", p -> aoe(p, 7, 5, PotionEffectType.SLOWNESS, 80, 2, Particle.BLOCK, Sound.ENTITY_WARDEN_ATTACK_IMPACT, new Vector(0.3, 0.5, 0.3))),
            new Ability("Stoneskin", 35, "Resistance III for 6 seconds", p -> self(p, Particle.CRIT, Sound.BLOCK_STONE_PLACE, PotionEffectType.RESISTANCE, 120, 2))),
        new Power("air", "Air", "element", 0xE8F7FF, Material.FEATHER, "Speed + no fall damage",
            new Ability("Gust", 8, "Three wind charges", Powers::wind),
            new Ability("Sky Leap", 12, "Leap up and glide down", p -> { push(p, new Vector(0, 1.5, 0)); return self(p, Particle.CLOUD, Sound.ENTITY_BREEZE_JUMP, PotionEffectType.SLOW_FALLING, 140, 0); })),
        new Power("lightning", "Lightning", "element", 0xFFF04A, Material.LIGHTNING_ROD, "Speed",
            new Ability("Thunder Strike", 20, "Call lightning on your target", p -> lightning(p, 32)),
            new Ability("Static Rush", 15, "Speed III and shock foes nearby", p -> { aoe(p, 5, 3, null, 0, 0, Particle.ELECTRIC_SPARK, Sound.ITEM_TRIDENT_THUNDER, null); return self(p, Particle.ELECTRIC_SPARK, Sound.BLOCK_BEACON_POWER_SELECT, PotionEffectType.SPEED, 100, 2); })),
        new Power("ice", "Ice", "element", 0x9FE7FF, Material.BLUE_ICE, "Frost-proof",
            new Ability("Freeze Ray", 15, "Freeze your target solid", Powers::freezeRay),
            new Ability("Blizzard", 25, "Snowball storm + slow", Powers::snowballs)));

    public static Power find(List<Power> list, String id) {
        for (Power p : list) if (p.id.equals(id)) return p;
        return null;
    }

    // ================================================================ gems as items

    public static ItemStack gemItem(String id) {
        Power g = find(GEMS, id);
        if (g == null) return null;
        return Items.make(g.icon, 1, "gem_" + g.id, T.hex(g.color) + "<b>◆ " + g.name, List.of(
            "Passive: <white>" + g.passive,
            "<yellow>F</yellow>: " + g.a1.name + " <dark_gray>(" + g.a1.cooldown + "s)",
            "<yellow>Sneak + F</yellow>: " + g.a2.name + " <dark_gray>(" + g.a2.cooldown + "s)",
            "<dark_gray>Keep it in your inventory. It never drops."));
    }

    public static String gemOf(ItemStack s) {
        String id = Items.id(s);
        return id != null && id.startsWith("gem_") ? id.substring(4) : null;
    }

    public static String carriedGem(Player p) {
        for (ItemStack s : p.getInventory().getContents()) { String g = gemOf(s); if (g != null) return g; }
        return null;
    }

    public static void ensureGem(Player p) {
        Profile pr = Store.I.profile(p);
        if (!pr.gem.isEmpty()) return;
        Power g = GEMS.get(R.nextInt(GEMS.size()));
        pr.gem = g.id;
        pr.gemEnergy = 3;
        Items.give(p, gemItem(g.id));
        T.toast(p, T.hex(g.color) + "◆ You got the " + g.name, "Passive: " + g.passive + ". F: " + g.a1.name + ", Sneak+F: " + g.a2.name);
    }

    static final Map<UUID, List<ItemStack>> heldGems = new HashMap<>();

    /** On death: gems never drop. They come back on respawn. */
    public static void takeGems(Player p, List<ItemStack> drops) {
        List<ItemStack> kept = new ArrayList<>();
        drops.removeIf(s -> { if (gemOf(s) != null) { kept.add(s.clone()); return true; } return false; });
        if (!kept.isEmpty()) heldGems.put(p.getUniqueId(), kept);
    }

    public static void giveBackGems(Player p) {
        List<ItemStack> l = heldGems.remove(p.getUniqueId());
        if (l != null) for (ItemStack s : l) Items.give(p, s);
    }

    public static boolean useShard(Player p) {
        Profile pr = Store.I.profile(p);
        if (pr.gemEnergy >= 5) { T.bar(p, "<red>Your gem is full of energy."); return false; }
        pr.gemEnergy++;
        T.bar(p, "<aqua>◆ Gem energy " + pr.gemEnergy + "/5");
        T.sound(p, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.3f);
        return true;
    }

    // ================================================================ glitch rolls

    public static void rollGlitch(Player p, boolean announce) {
        Profile pr = Store.I.profile(p);
        List<Power> pool = new ArrayList<>(GLITCHES);
        pool.removeIf(g -> g.id.equals(pr.glitch));
        Power g = pool.get(R.nextInt(pool.size()));
        pr.glitch = g.id;
        pr.glitchRolled = System.currentTimeMillis();
        if (announce) T.toast(p, T.hex(g.color) + "⚡ Glitch: " + g.name, "F: " + g.a1.name + " · Sneak+F: " + g.a2.name);
    }

    /** Reroll Token: a new power for the source you use now. */
    public static boolean reroll(Player p) {
        List<String> src = sources(p);
        Profile pr = Store.I.profile(p);
        if (src.isEmpty()) { T.bar(p, "<red>No power to reroll. Gem, Element or Glitch mode must be on."); return false; }
        String s = src.contains(pr.powerSource) ? pr.powerSource : src.get(0);
        switch (s) {
            case "gem" -> {
                String old = carriedGem(p);
                List<Power> pool = new ArrayList<>(GEMS);
                pool.removeIf(g -> g.id.equals(old));
                Power g = pool.get(R.nextInt(pool.size()));
                ItemStack[] c = p.getInventory().getContents();
                for (int i = 0; i < c.length; i++) if (gemOf(c[i]) != null) p.getInventory().setItem(i, null);
                pr.gem = g.id;
                Items.give(p, gemItem(g.id));
                T.toast(p, T.hex(g.color) + "🎲 New gem: " + g.name, "F: " + g.a1.name + " · Sneak+F: " + g.a2.name);
            }
            case "element" -> {
                List<Power> pool = new ArrayList<>(ELEMENTS);
                pool.removeIf(e -> e.id.equals(pr.element));
                Power e = pool.get(R.nextInt(pool.size()));
                pr.element = e.id;
                T.toast(p, T.hex(e.color) + "🎲 New element: " + e.name, "F: " + e.a1.name + " · Sneak+F: " + e.a2.name);
            }
            default -> rollGlitch(p, true);
        }
        pr.cooldowns.clear();
        T.sound(p, Sound.BLOCK_TRIAL_SPAWNER_OMINOUS_ACTIVATE, 0.7f, 1.4f);
        return true;
    }

    // ================================================================ passives (every second)

    public static void passives(Player p) {
        if (p.getGameMode() == GameMode.SPECTATOR) return;
        Profile pr = Store.I.profile(p);
        if (Modes.on(Modes.Mode.GEM_POWERS) && pr.gemEnergy > 0) {
            String g = carriedGem(p);
            if (g != null) switch (g) {
                case "ember" -> effect(p, PotionEffectType.FIRE_RESISTANCE, 60, 0);
                case "gale" -> { effect(p, PotionEffectType.SPEED, 60, 0); effect(p, PotionEffectType.JUMP_BOOST, 60, 0); }
                case "vital" -> { if (p.getTicksLived() % 80 < 20) effect(p, PotionEffectType.REGENERATION, 60, 0); }
                case "stone" -> effect(p, PotionEffectType.RESISTANCE, 60, 0);
                case "tide" -> { effect(p, PotionEffectType.WATER_BREATHING, 60, 0); effect(p, PotionEffectType.DOLPHINS_GRACE, 60, 0); }
                case "fortune" -> { effect(p, PotionEffectType.HASTE, 60, 1); effect(p, PotionEffectType.LUCK, 60, 0); }
                case "shadow" -> effect(p, PotionEffectType.NIGHT_VISION, 260, 0);
                default -> {}
            }
        }
        if (Modes.on(Modes.Mode.ELEMENTAL)) switch (pr.element) {
            case "fire" -> effect(p, PotionEffectType.FIRE_RESISTANCE, 60, 0);
            case "water" -> { effect(p, PotionEffectType.WATER_BREATHING, 60, 0); effect(p, PotionEffectType.DOLPHINS_GRACE, 60, 0); }
            case "earth" -> effect(p, PotionEffectType.RESISTANCE, 60, 0);
            case "air" -> { effect(p, PotionEffectType.SPEED, 60, 0); p.setFallDistance(0); }
            case "lightning" -> effect(p, PotionEffectType.SPEED, 60, 0);
            case "ice" -> p.setFreezeTicks(0);
            default -> {}
        }
    }

    // ================================================================ using abilities

    public static List<String> sources(Player p) {
        List<String> out = new ArrayList<>();
        Profile pr = Store.I.profile(p);
        if (Modes.on(Modes.Mode.GEM_POWERS) && carriedGem(p) != null) out.add("gem");
        if (Modes.on(Modes.Mode.ELEMENTAL) && !pr.element.isEmpty()) out.add("element");
        if (Modes.on(Modes.Mode.GLITCH_POWERS) && !pr.glitch.isEmpty()) out.add("glitch");
        return out;
    }

    public static Power active(Player p) {
        List<String> src = sources(p);
        if (src.isEmpty()) return null;
        Profile pr = Store.I.profile(p);
        String s = src.contains(pr.powerSource) ? pr.powerSource : src.get(0);
        return switch (s) {
            case "gem" -> find(GEMS, carriedGem(p));
            case "element" -> find(ELEMENTS, pr.element);
            default -> find(GLITCHES, pr.glitch);
        };
    }

    /** Switch between gem / element / glitch when more than one is on. */
    public static void cycleSource(Player p) {
        List<String> src = sources(p);
        if (src.size() < 2) { T.bar(p, "<gray>You only have one power source."); return; }
        Profile pr = Store.I.profile(p);
        int i = src.indexOf(pr.powerSource);
        pr.powerSource = src.get((i + 1) % src.size());
        Power pw = active(p);
        if (pw != null) T.bar(p, T.hex(pw.color) + "Using " + pw.name);
    }

    public static long cooldownLeft(Player p, Power pw, int slot) {
        Long until = Store.I.profile(p).cooldowns.get(pw.kind + ":" + slot);
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }

    public static void use(Player p, int slot) {
        if (p.getGameMode() == GameMode.SPECTATOR) return;
        Power pw = active(p);
        if (pw == null) { T.bar(p, "<red>No powers right now. An op can turn on Gem, Glitch or Elemental mode."); return; }
        Profile pr = Store.I.profile(p);
        if (pw.kind.equals("gem") && pr.gemEnergy <= 0) { T.bar(p, "<red>Your gem is out of energy. Use an Energy Shard."); return; }
        Ability a = slot == 1 ? pw.a1 : pw.a2;
        long left = cooldownLeft(p, pw, slot);
        if (left > 0) { T.bar(p, "<gray>" + a.name + " ready in " + (left / 1000 + 1) + "s"); return; }
        if (a.act.run(p)) {
            pr.cooldowns.put(pw.kind + ":" + slot, System.currentTimeMillis() + a.cooldown * 1000L);
            T.bar(p, T.hex(pw.color) + "✦ " + a.name);
            Economy.progress(p, "ability", 1);
        }
    }

    /** Action bar HUD, every second. */
    public static void hud(Player p) {
        if (T.quiet(p)) return;
        Power pw = active(p);
        if (pw == null) return;
        Profile pr = Store.I.profile(p);
        StringBuilder b = new StringBuilder(T.hex(pw.color) + "<b>" + pw.name + "</b>");
        if (pw.kind.equals("gem")) b.append(" <aqua>◆").append(pr.gemEnergy).append("/5");
        b.append(" <dark_gray>| <yellow>F</yellow> <white>").append(pw.a1.name).append(" ").append(cd(cooldownLeft(p, pw, 1)));
        b.append(" <dark_gray>| <yellow>⇧F</yellow> <white>").append(pw.a2.name).append(" ").append(cd(cooldownLeft(p, pw, 2)));
        p.sendActionBar(T.c(b.toString()));
    }

    static String cd(long ms) { return ms <= 0 ? "<green>✔" : "<red>" + (ms / 1000 + 1) + "s"; }
}
