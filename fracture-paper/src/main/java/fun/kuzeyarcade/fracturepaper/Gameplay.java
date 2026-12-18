package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Vein Miner, Timber, Player Heads, Dragon Egg, Sit and the portable ender chest. */
public final class Gameplay implements Listener {
    static final Set<UUID> busy = new HashSet<>();

    static boolean ore(Material m) {
        return Tag.COAL_ORES.isTagged(m) || Tag.IRON_ORES.isTagged(m) || Tag.COPPER_ORES.isTagged(m) || Tag.GOLD_ORES.isTagged(m) || Tag.REDSTONE_ORES.isTagged(m)
            || Tag.LAPIS_ORES.isTagged(m) || Tag.DIAMOND_ORES.isTagged(m) || Tag.EMERALD_ORES.isTagged(m) || m == Material.NETHER_QUARTZ_ORE;
    }

    static List<Block> connected(Block start, int max, java.util.function.Predicate<Block> ok, boolean upOnly) {
        List<Block> out = new ArrayList<>();
        Set<Block> seen = new HashSet<>();
        Deque<Block> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start);
        while (!q.isEmpty() && out.size() < max) {
            Block b = q.poll();
            if (b != start) out.add(b);
            for (int dx = -1; dx <= 1; dx++) for (int dy = upOnly ? 0 : -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Block n = b.getRelative(dx, dy, dz);
                if (seen.add(n) && ok.test(n)) q.add(n);
            }
        }
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void brk(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (busy.contains(p.getUniqueId()) || p.getGameMode() == GameMode.CREATIVE) return;
        Block b = e.getBlock();
        ItemStack tool = p.getInventory().getItemInMainHand();
        Material type = b.getType();
        Store.I.profile(p).blocksMined++;
        Economy.progress(p, "mine", 1);

        if (Plugins.on(Plugins.Plugin.VEIN_MINER) && p.isSneaking() && Tag.ITEMS_PICKAXES.isTagged(tool.getType()) && ore(type)) {
            List<Block> vein = connected(b, Cfg.veinMax, n -> n.getType() == type, false);
            if (!vein.isEmpty()) run(p, vein, "vein");
        } else if (Plugins.on(Plugins.Plugin.TIMBER) && !p.isSneaking() && Tag.ITEMS_AXES.isTagged(tool.getType()) && Tag.LOGS.isTagged(type)) {
            List<Block> logs = connected(b, Cfg.timberMax, n -> Tag.LOGS.isTagged(n.getType()) && n.getY() >= b.getY(), true);
            int leaves = 0;
            for (Block l : logs) for (BlockFace f : new BlockFace[]{BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                Block n = l.getRelative(f);
                if (n.getBlockData() instanceof Leaves lv && !lv.isPersistent()) leaves++;
            }
            if (leaves >= 3 && !logs.isEmpty()) run(p, logs, "timber");
        }
    }

    static void run(Player p, List<Block> blocks, String quest) {
        busy.add(p.getUniqueId());
        int n = 0;
        try {
            for (Block x : blocks) {
                if (p.getInventory().getItemInMainHand().getType().isAir()) break; // tool broke
                if (p.breakBlock(x)) n++;
            }
        } finally { busy.remove(p.getUniqueId()); }
        if (n > 0) {
            Economy.progress(p, quest, n + 1);
            T.bar(p, quest.equals("vein") ? "<aqua>⛏ Vein Miner: " + (n + 1) + " ores" : "<green>🪓 Timber: " + (n + 1) + " logs");
        }
    }

    // ------------------------------------------------------------ player heads

    public static ItemStack head(Player victim, Player killer) {
        ItemStack h = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta m = (SkullMeta) h.getItemMeta();
        m.setOwningPlayer(victim);
        m.displayName(T.i("<yellow>" + victim.getName() + "'s Head"));
        m.lore(List.of(T.i("<gray>Slain by " + killer.getName()), T.i("<dark_gray>" + new java.text.SimpleDateFormat("yyyy-MM-dd").format(new Date()))));
        h.setItemMeta(m);
        return h;
    }

    // ------------------------------------------------------------ dragon egg

    static NamespacedKey eggKey() { return new NamespacedKey(FracturePlugin.get(), "dragon_egg"); }

    public static void eggScan() {
        Player holder = null;
        if (Plugins.on(Plugins.Plugin.DRAGON_EGG))
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getGameMode() != GameMode.SPECTATOR && p.getInventory().contains(Material.DRAGON_EGG)) { holder = p; break; }
        for (Player p : Bukkit.getOnlinePlayers()) {
            AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
            if (a == null) continue;
            boolean has = a.getModifier(eggKey()) != null;
            if (p == holder) {
                if (!has) a.addModifier(new AttributeModifier(eggKey(), 8, AttributeModifier.Operation.ADD_NUMBER));
                Powers.effect(p, PotionEffectType.STRENGTH, 60, 0);
                Powers.effect(p, PotionEffectType.REGENERATION, 60, 0);
                Powers.effect(p, PotionEffectType.GLOWING, 60, 0);
            } else if (has) {
                a.removeModifier(eggKey());
                if (p.getHealth() > a.getValue()) p.setHealth(a.getValue());
            }
        }
        String id = holder == null ? "" : holder.getUniqueId().toString();
        if (holder != null && !id.equals(Store.I.eggHolder)) T.all("<light_purple>🥚 " + holder.getName() + " has the Dragon Egg! <gray>Strength, Regeneration and +4 hearts, but they glow.");
        if (holder != null) Store.I.eggHolder = id;
    }

    // ------------------------------------------------------------ sit

    static final String SEAT = "fracture_seat";

    public static boolean sit(Player p, Location at) {
        if (p.isInsideVehicle()) return false;
        ItemDisplay seat = at.getWorld().spawn(at, ItemDisplay.class, d -> { d.addScoreboardTag(SEAT); d.setPersistent(false); });
        seat.addPassenger(p);
        T.bar(p, "<gray>Sneak to stand up.");
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void clickSeat(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || !Plugins.on(Plugins.Plugin.SIT)) return;
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        if (b == null || p.isSneaking() || !p.getInventory().getItemInMainHand().getType().isAir()) return;
        boolean ok = b.getBlockData() instanceof Stairs st && st.getHalf() == Bisected.Half.BOTTOM
            || b.getBlockData() instanceof Slab sl && sl.getType() == Slab.Type.BOTTOM;
        if (!ok || !b.getRelative(BlockFace.UP).isPassable() || p.getLocation().distanceSquared(b.getLocation().add(0.5, 0.5, 0.5)) > 9) return;
        for (Entity en : b.getWorld().getNearbyEntities(b.getLocation().add(0.5, 0.5, 0.5), 0.5, 0.5, 0.5)) if (en.getScoreboardTags().contains(SEAT)) return;
        e.setCancelled(true);
        Location at = b.getLocation().add(0.5, 0.45, 0.5);
        at.setYaw(p.getLocation().getYaw());
        sit(p, at);
    }

    @EventHandler
    public void stand(EntityDismountEvent e) {
        if (!e.getDismounted().getScoreboardTags().contains(SEAT)) return;
        Entity seat = e.getDismounted();
        Entity who = e.getEntity();
        Bukkit.getScheduler().runTask(FracturePlugin.get(), () -> {
            seat.remove();
            if (who.isValid() && who instanceof Player p && p.isOnline()) p.teleport(p.getLocation().add(0, 0.6, 0));
        });
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        Entity v = e.getPlayer().getVehicle();
        if (v != null && v.getScoreboardTags().contains(SEAT)) { v.eject(); v.remove(); }
    }

    @EventHandler
    public void load(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) if (en.getScoreboardTags().contains(SEAT) && en.getPassengers().isEmpty()) en.remove();
    }
}
