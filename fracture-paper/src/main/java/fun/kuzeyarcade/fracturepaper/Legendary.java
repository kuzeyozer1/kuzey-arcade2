package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/** Six one-of-a-kind weapons. Each can only be forged once per server. */
public final class Legendary implements Listener {

    public static class Record {
        public String owner = "", ownerName = "", holder = "", holderName = "";
        public long time;
    }

    public enum Weapon {
        STORMCALLER("Stormcaller", Material.NETHERITE_SWORD, "<gradient:#fff04a:#57e8ff>", "Thunder Call", 12, "Calls 4 lightning bolts where you look (40 blocks).", "20% chance to strike your target with lightning.", "Speed I",
            Map.of(Material.NETHERITE_SWORD, 1, Material.LIGHTNING_ROD, 16, Material.COPPER_BLOCK, 16, Material.HEART_OF_THE_SEA, 1)),
        FROSTBITE("Frostbite", Material.NETHERITE_SWORD, "<gradient:#9fe7ff:#ffffff>", "Frost Nova", 15, "Freezes everyone within 7 blocks: damage and Slowness IV.", "Slows and freezes what you hit.", "Resistance I",
            Map.of(Material.NETHERITE_SWORD, 1, Material.BLUE_ICE, 32, Material.DIAMOND_BLOCK, 2, Material.POWDER_SNOW_BUCKET, 1)),
        VOIDREAVER("Voidreaver", Material.NETHERITE_SWORD, "<gradient:#b04cff:#3a1550>", "Void Step", 8, "Blink 14 blocks forward.", "Heals you a little on every hit.", "Night Vision",
            Map.of(Material.NETHERITE_SWORD, 1, Material.ENDER_EYE, 16, Material.SHULKER_SHELL, 4, Material.ECHO_SHARD, 4)),
        SUNFORGE("Sunforge", Material.NETHERITE_AXE, "<gradient:#ffcf40:#ff4a1a>", "Solar Flare", 14, "Blasts foes within 6 blocks into the air and sets them on fire.", "Sets your target on fire.", "Fire Resistance",
            Map.of(Material.NETHERITE_AXE, 1, Material.BLAZE_ROD, 16, Material.MAGMA_BLOCK, 32, Material.GOLD_BLOCK, 8)),
        TIDECALLER("Tidecaller", Material.TRIDENT, "<gradient:#2b7bff:#5cf2b4>", "Tidal Surge", 7, "Dash forward and blast foes in front of you (sneak + right-click).", "Extra knockback.", "Dolphin's Grace + Conduit Power",
            Map.of(Material.TRIDENT, 1, Material.PRISMARINE_SHARD, 32, Material.NAUTILUS_SHELL, 4, Material.HEART_OF_THE_SEA, 1)),
        SHADOWFANG("Shadowfang", Material.NETHERITE_SWORD, "<gradient:#5a2b8a:#111111>", "Shadow Cloak", 20, "Invisibility and Speed II for 6 seconds.", "Wither II, and +5 damage from behind.", "Jump Boost",
            Map.of(Material.NETHERITE_SWORD, 1, Material.WITHER_SKELETON_SKULL, 1, Material.INK_SAC, 32, Material.AMETHYST_SHARD, 16));

        public final String title, color, ability, abilityDesc, onHit, passive;
        public final Material base;
        public final int cooldown;
        public final Map<Material, Integer> cost;
        Weapon(String title, Material base, String color, String ability, int cooldown, String abilityDesc, String onHit, String passive, Map<Material, Integer> cost) {
            this.title = title; this.base = base; this.color = color; this.ability = ability; this.cooldown = cooldown; this.abilityDesc = abilityDesc; this.onHit = onHit; this.passive = passive;
            this.cost = new TreeMap<>(cost);
        }
        public String id() { return name().toLowerCase(Locale.ROOT); }
        public static Weapon parse(String s) {
            if (s == null) return null;
            for (Weapon w : values()) if (w.name().equalsIgnoreCase(s) || w.title.equalsIgnoreCase(s)) return w;
            return null;
        }
    }

    public static ItemStack make(Weapon w) {
        ItemStack s = new ItemStack(w.base);
        ItemMeta m = s.getItemMeta();
        m.displayName(T.i(w.color + "<b>" + w.title + "</b></gradient>"));
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        lore.add(T.i("<gold>★ LEGENDARY ★ <dark_gray>one of a kind"));
        lore.add(T.i("<yellow>" + (w == Weapon.TIDECALLER ? "Sneak + right-click" : "Right-click") + ": <white>" + w.ability + " <dark_gray>(" + w.cooldown + "s)"));
        for (String l : Gui.wrap(w.abilityDesc)) lore.add(T.i("<gray>" + l));
        lore.add(T.i("<yellow>On hit: <gray>" + w.onHit));
        lore.add(T.i("<yellow>While held: <gray>" + w.passive));
        lore.add(T.i("<dark_gray>Unbreakable · fireproof · drops on death"));
        m.lore(lore);
        m.setUnbreakable(true);
        m.setFireResistant(true);
        m.setEnchantmentGlintOverride(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        if (w.base == Material.TRIDENT) { m.addEnchant(Enchantment.IMPALING, 5, true); m.addEnchant(Enchantment.LOYALTY, 3, true); }
        else m.addEnchant(Enchantment.SHARPNESS, 5, true);
        m.getPersistentDataContainer().set(Items.ID, PersistentDataType.STRING, w.id());
        s.setItemMeta(m);
        return s;
    }

    public static Weapon of(ItemStack s) { String id = Items.id(s); return id == null ? null : Weapon.parse(id); }

    // ------------------------------------------------------------ forging

    public static String forge(Player p, Weapon w) {
        if (!Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) return "Legendary weapons are off.";
        Record r = Store.I.legendary.get(w.id());
        if (r != null) return w.title + " was already forged by " + r.ownerName + ". " + (r.holderName.isEmpty() ? "" : r.holderName + " holds it now.");
        for (var e : w.cost.entrySet()) if (Items.count(p, e.getKey()) < e.getValue())
            return "You need " + e.getValue() + "x " + T.pretty(e.getKey().name()) + " (you have " + Items.count(p, e.getKey()) + ").";
        for (var e : w.cost.entrySet()) Items.take(p, e.getKey(), e.getValue());
        r = new Record();
        r.owner = r.holder = p.getUniqueId().toString();
        r.ownerName = r.holderName = p.getName();
        r.time = System.currentTimeMillis();
        Store.I.legendary.put(w.id(), r);
        Items.give(p, make(w));
        for (Player o : Bukkit.getOnlinePlayers()) {
            T.title(o, w.color + "<b>" + w.title + "</gradient>", "<gray>was forged by " + p.getName());
            T.sound(o, Sound.BLOCK_END_PORTAL_SPAWN, 0.6f, 1.2f);
        }
        T.all("<gold>★ " + p.getName() + " forged the legendary " + w.color + w.title + "</gradient>!");
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 120, 0.6, 1, 0.6, 0.4);
        Economy.unlock(p, "legend");
        Store.save();
        return null;
    }

    public static void menu(Player p) {
        if (!Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) { T.bad(p, "Legendary weapons are off."); return; }
        Gui g = new Gui(4, "<dark_gray>⚒ Legendary Forge");
        int[] slots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < Weapon.values().length; i++) {
            Weapon w = Weapon.values()[i];
            Record r = Store.I.legendary.get(w.id());
            List<String> lore = new ArrayList<>();
            lore.add("<yellow>" + w.ability + " <dark_gray>(" + w.cooldown + "s)");
            for (String l : Gui.wrap(w.abilityDesc)) lore.add(l);
            lore.add("<yellow>On hit: <gray>" + w.onHit);
            lore.add("<yellow>While held: <gray>" + w.passive);
            lore.add("");
            if (r != null) { lore.add("<red>Forged by " + r.ownerName); if (!r.holderName.isEmpty()) lore.add("<red>Held by " + r.holderName); }
            else {
                lore.add("<white>Ingredients:");
                for (var e : w.cost.entrySet()) {
                    int have = Items.count(p, e.getKey());
                    lore.add((have >= e.getValue() ? "<green>✔ " : "<red>✖ ") + e.getValue() + "x " + T.pretty(e.getKey().name()) + " <dark_gray>(" + Math.min(have, e.getValue()) + ")");
                }
                lore.add("");
                lore.add("<green>Click to forge!");
            }
            ItemStack icon = Gui.icon(w.base, 1, w.color + "<b>" + w.title + "</gradient>", lore);
            if (r == null) Gui.glow(icon);
            g.set(slots[i], icon, c -> { String err = forge(c.p(), w); if (err != null) T.bad(c.p(), err); else c.p().closeInventory(); });
        }
        g.set(27, Gui.icon(Material.OAK_DOOR, "<gray>Back to menu"), c -> Menu.main(c.p()));
        g.set(31, Gui.icon(Material.BOOK, "<yellow>Rules", "Only ONE of each weapon can exist.", "Kill the holder to take it.", "It drops when they die and can't", "burn, break or be sold."));
        g.fill(Material.BLACK_STAINED_GLASS_PANE);
        g.show(p);
    }

    // ------------------------------------------------------------ abilities

    static final Map<String, Long> cooldowns = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGH)
    public void use(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player p = e.getPlayer();
        Weapon w = of(p.getInventory().getItemInMainHand());
        if (w == null || !Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) return;
        if (w == Weapon.TIDECALLER && !p.isSneaking()) return; // normal throw
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
        e.setCancelled(true);
        String k = p.getUniqueId() + ":" + w.id();
        long left = cooldowns.getOrDefault(k, 0L) - System.currentTimeMillis();
        if (left > 0) { T.bar(p, "<gray>" + w.ability + " ready in " + (left / 1000 + 1) + "s"); return; }
        if (ability(p, w)) {
            cooldowns.put(k, System.currentTimeMillis() + w.cooldown * 1000L);
            p.setCooldown(w.base, w.cooldown * 20);
            T.bar(p, w.color + "✦ " + w.ability + "</gradient>");
        }
    }

    static boolean ability(Player p, Weapon w) {
        World world = p.getWorld();
        switch (w) {
            case STORMCALLER -> {
                Block b = p.getTargetBlockExact(40);
                if (b == null) { T.bar(p, "<red>Look at a block within 40 blocks."); return false; }
                Random r = new Random();
                for (int i = 0; i < 4; i++) {
                    Location at = b.getLocation().add(0.5 + r.nextGaussian() * 2, 1, 0.5 + r.nextGaussian() * 2);
                    Bukkit.getScheduler().runTaskLater(FracturePlugin.get(), () -> world.strikeLightning(at), i * 6L);
                }
                return true;
            }
            case FROSTBITE -> {
                for (LivingEntity e : Powers.foes(p, 7)) { e.damage(5, p); Powers.effect(e, PotionEffectType.SLOWNESS, 80, 3); e.setFreezeTicks(300); }
                Powers.ring(p.getLocation(), 7, Particle.SNOWFLAKE);
                Powers.ring(p.getLocation(), 4, Particle.SNOWFLAKE);
                Powers.snd(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.7f);
                return true;
            }
            case VOIDREAVER -> { return Powers.blink(p, 14); }
            case SUNFORGE -> {
                for (LivingEntity e : Powers.foes(p, 6)) { e.damage(7, p); e.setFireTicks(100); Powers.push(e, new Vector(0, 1.1, 0)); }
                Powers.ring(p.getLocation(), 6, Particle.FLAME);
                world.spawnParticle(Particle.LAVA, p.getLocation(), 30, 2, 0.5, 2, 0);
                Powers.snd(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.6f);
                return true;
            }
            case TIDECALLER -> {
                Powers.dash(p, 1.8, Particle.SPLASH);
                Vector look = p.getLocation().getDirection();
                for (LivingEntity e : Powers.foes(p, 8)) {
                    Vector to = e.getLocation().toVector().subtract(p.getLocation().toVector());
                    if (to.clone().normalize().dot(look) < 0.5) continue;
                    e.damage(4, p);
                    Powers.push(e, look.clone().multiply(1.4).setY(0.4));
                }
                world.spawnParticle(Particle.BUBBLE_POP, p.getLocation().add(look.clone().multiply(3)), 60, 1.5, 1, 1.5, 0.1);
                return true;
            }
            case SHADOWFANG -> { return Powers.self(p, Particle.LARGE_SMOKE, Sound.ENTITY_ILLUSIONER_CAST_SPELL, PotionEffectType.INVISIBILITY, 120, 0, PotionEffectType.SPEED, 120, 1); }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void hit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity t)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK && e.getCause() != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        Weapon w = of(p.getInventory().getItemInMainHand());
        if (w == null || !Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) return;
        switch (w) {
            case STORMCALLER -> { if (Math.random() < 0.2) t.getWorld().strikeLightningEffect(t.getLocation()); if (Math.random() < 0.2) t.damage(3); }
            case FROSTBITE -> { Powers.effect(t, PotionEffectType.SLOWNESS, 60, 1); t.setFreezeTicks(Math.max(t.getFreezeTicks(), 160)); }
            case VOIDREAVER -> Powers.heal(p, 2.5);
            case SUNFORGE -> t.setFireTicks(Math.max(t.getFireTicks(), 80));
            case TIDECALLER -> Bukkit.getScheduler().runTask(FracturePlugin.get(), () -> Powers.push(t, p.getLocation().getDirection().setY(0).normalize().multiply(0.9).setY(0.35)));
            case SHADOWFANG -> {
                Powers.effect(t, PotionEffectType.WITHER, 60, 1);
                Vector facing = t.getLocation().getDirection().setY(0);
                Vector toAttacker = p.getLocation().toVector().subtract(t.getLocation().toVector()).setY(0);
                if (facing.lengthSquared() > 0 && toAttacker.lengthSquared() > 0 && facing.normalize().dot(toAttacker.normalize()) < -0.3) {
                    e.setDamage(e.getDamage() + 5);
                    T.bar(p, "<dark_purple>✦ Backstab! +5");
                }
            }
        }
    }

    /** Every 2 seconds: held passives and who holds what. */
    public static void scan() {
        if (!Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Weapon held = of(p.getInventory().getItemInMainHand());
            if (held != null) switch (held) {
                case STORMCALLER -> Powers.effect(p, PotionEffectType.SPEED, 60, 0);
                case FROSTBITE -> Powers.effect(p, PotionEffectType.RESISTANCE, 60, 0);
                case VOIDREAVER -> Powers.effect(p, PotionEffectType.NIGHT_VISION, 260, 0);
                case SUNFORGE -> Powers.effect(p, PotionEffectType.FIRE_RESISTANCE, 60, 0);
                case TIDECALLER -> { Powers.effect(p, PotionEffectType.DOLPHINS_GRACE, 60, 0); Powers.effect(p, PotionEffectType.CONDUIT_POWER, 60, 0); }
                case SHADOWFANG -> Powers.effect(p, PotionEffectType.JUMP_BOOST, 60, 1);
            }
            for (ItemStack s : p.getInventory().getContents()) {
                Weapon w = of(s);
                if (w == null) continue;
                Record r = Store.I.legendary.computeIfAbsent(w.id(), k -> { Record n = new Record(); n.owner = p.getUniqueId().toString(); n.ownerName = p.getName(); n.time = System.currentTimeMillis(); return n; });
                if (!r.holder.equals(p.getUniqueId().toString())) {
                    String before = r.holderName;
                    r.holder = p.getUniqueId().toString();
                    r.holderName = p.getName();
                    T.all("<gold>⚔ " + p.getName() + " now holds " + w.color + w.title + "</gradient>" + (before.isEmpty() ? "" : " <gray>(taken from " + before + ")"));
                }
            }
        }
    }

    public static String free(Weapon w) {
        if (Store.I.legendary.remove(w.id()) == null) return w.title + " hasn't been forged.";
        return null;
    }

    // keep dropped legendaries safe
    @EventHandler
    public void spawn(ItemSpawnEvent e) {
        if (of(e.getEntity().getItemStack()) != null) { e.getEntity().setUnlimitedLifetime(true); e.getEntity().setInvulnerable(true); e.getEntity().setGlowing(true); }
    }

    @EventHandler
    public void despawn(ItemDespawnEvent e) { if (of(e.getEntity().getItemStack()) != null) e.setCancelled(true); }
}
