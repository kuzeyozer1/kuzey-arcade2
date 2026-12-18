package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.*;
import org.bukkit.projectiles.ProjectileSource;

import java.util.*;

/** Land claims: chunk protection. */
public final class Claims implements Listener {
    public static class Claim {
        public String owner = "", ownerName = "";
        public long since;
        public Set<String> trusted = new HashSet<>();
    }

    public static String key(Chunk c) { return c.getWorld().getName() + "|" + c.getX() + "|" + c.getZ(); }
    public static String key(Location l) { return l.getWorld().getName() + "|" + (l.getBlockX() >> 4) + "|" + (l.getBlockZ() >> 4); }

    public static Claim at(Location l) { return Plugins.on(Plugins.Plugin.LAND_CLAIMS) ? Store.I.claims.get(key(l)) : null; }

    public static int owned(String uuid) {
        int n = 0;
        for (Claim c : Store.I.claims.values()) if (c.owner.equals(uuid)) n++;
        return n;
    }

    public static int limit(Player p) { return Cfg.claimFreeChunks + Store.I.profile(p).extraClaims; }

    public static boolean nearSpawn(Location l) {
        Location s = l.getWorld().getSpawnLocation();
        return Math.abs((l.getBlockX() >> 4) - (s.getBlockX() >> 4)) <= Cfg.spawnProtect && Math.abs((l.getBlockZ() >> 4) - (s.getBlockZ() >> 4)) <= Cfg.spawnProtect && l.getWorld().getEnvironment() == World.Environment.NORMAL;
    }

    /** May this player change things here? */
    public static boolean allowed(Player p, Location l) {
        Claim c = at(l);
        if (c == null) return true;
        String id = p.getUniqueId().toString();
        if (c.owner.equals(id) || c.trusted.contains(id)) return true;
        if (p.isOp() && p.getGameMode() == GameMode.CREATIVE) return true;
        Player owner = Bukkit.getPlayer(UUID.fromString(c.owner));
        return Clans.sameIds(id, c.owner) || (owner != null && Clans.same(p, owner));
    }

    // ------------------------------------------------------------ commands

    public static String claim(Player p) { return claim(p, p.getLocation().getChunk(), true); }

    public static String claim(Player p, Chunk ch, boolean showBorder) {
        if (!Plugins.on(Plugins.Plugin.LAND_CLAIMS)) return "Land claims are off.";
        Location l = ch.getBlock(8, 64, 8).getLocation();
        Chunk here = p.getLocation().getChunk();
        if (ch.getWorld() != here.getWorld() || Math.abs(ch.getX() - here.getX()) > 4 || Math.abs(ch.getZ() - here.getZ()) > 4) return "You can only claim chunks within 4 of you.";
        String k = key(ch);
        Claim c = Store.I.claims.get(k);
        if (c != null) return c.owner.equals(p.getUniqueId().toString()) ? "You already own this chunk." : "This chunk belongs to " + c.ownerName + ".";
        if (nearSpawn(l) && !p.isOp()) return "Spawn can't be claimed.";
        String id = p.getUniqueId().toString();
        int have = owned(id);
        if (have >= limit(p)) {
            if (!Economy.pay(p, Cfg.claimChunkPrice)) return "You used all " + limit(p) + " claims. One more costs " + Cfg.claimChunkPrice + " " + T.COIN + ".";
            Store.I.profile(p).extraClaims++;
            T.bar(p, "<gold>-" + Cfg.claimChunkPrice + " " + T.COIN + " for an extra claim");
        }
        c = new Claim();
        c.owner = id; c.ownerName = p.getName(); c.since = System.currentTimeMillis();
        Store.I.claims.put(k, c);
        if (showBorder) show(p);
        T.sound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        if (owned(id) >= 9) Economy.unlock(p, "landlord");
        T.good(p, "Chunk claimed! (" + owned(id) + "/" + limit(p) + ")");
        return null;
    }

    public static String unclaim(Player p) { return unclaim(p, p.getLocation().getChunk()); }

    public static String unclaim(Player p, Chunk ch) {
        String k = key(ch);
        Claim c = Store.I.claims.get(k);
        if (c == null) return "This chunk isn't claimed.";
        if (!c.owner.equals(p.getUniqueId().toString()) && !p.isOp()) return "This isn't your land.";
        Store.I.claims.remove(k);
        T.good(p, "Chunk unclaimed.");
        return null;
    }

    public static String unclaimAll(Player p) {
        String id = p.getUniqueId().toString();
        int n = 0;
        for (var it = Store.I.claims.values().iterator(); it.hasNext(); ) if (it.next().owner.equals(id)) { it.remove(); n++; }
        T.good(p, "Removed " + n + " claims.");
        return null;
    }

    public static String trust(Player p, String name, boolean add) {
        String id = Store.I.uuidByName(name);
        if (id == null) return "No player called " + name + ".";
        String me = p.getUniqueId().toString();
        int n = 0;
        for (Claim c : Store.I.claims.values()) if (c.owner.equals(me)) { if (add) c.trusted.add(id); else c.trusted.remove(id); n++; }
        if (n == 0) return "You don't own any land yet. Use /claim first.";
        T.good(p, (add ? "Trusted " : "Untrusted ") + name + " on all " + n + " of your chunks.");
        return null;
    }

    /** Show chunk borders with particles for 10 seconds. */
    public static void show(Player p) {
        Chunk ch = p.getLocation().getChunk();
        final int[] t = {0};
        Bukkit.getScheduler().runTaskTimer(FracturePlugin.get(), task -> {
            if (!p.isOnline() || ++t[0] > 20) { task.cancel(); return; }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                Chunk c = p.getWorld().getChunkAt(ch.getX() + dx, ch.getZ() + dz);
                Claim cl = Store.I.claims.get(key(c));
                if (cl == null) continue;
                Color col = cl.owner.equals(p.getUniqueId().toString()) ? Color.LIME : allowed(p, c.getBlock(0, 64, 0).getLocation()) ? Color.AQUA : Color.RED;
                int x0 = c.getX() << 4, z0 = c.getZ() << 4;
                double y = p.getLocation().getY() + 0.5;
                for (int i = 0; i <= 16; i += 2) {
                    for (double[] pt : new double[][]{{x0 + i, z0}, {x0 + i, z0 + 16}, {x0, z0 + i}, {x0 + 16, z0 + i}})
                        p.spawnParticle(Particle.DUST, pt[0], y, pt[1], 1, 0, 0.3, 0, 0, new Particle.DustOptions(col, 1.5f));
                }
            }
        }, 0, 10);
    }

    // ------------------------------------------------------------ protection

    static boolean deny(Player p, Location l) {
        if (allowed(p, l)) return false;
        Claim c = at(l);
        T.bar(p, "<red>✖ This is " + c.ownerName + "'s land.");
        return true;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void brk(BlockBreakEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW)
    public void use(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (e.getAction() == org.bukkit.event.block.Action.PHYSICAL || e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            if (e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && !b.getType().isInteractable() && !risky(e.getItem())) return;
            if (deny(e.getPlayer(), b.getLocation())) e.setCancelled(true);
        }
    }

    /** Items that change blocks or place entities when used on a block. */
    static boolean risky(org.bukkit.inventory.ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE") || n.endsWith("SPAWN_EGG") || n.endsWith("_BOAT") || n.endsWith("_RAFT") || n.endsWith("MINECART")
            || n.equals("FLINT_AND_STEEL") || n.equals("FIRE_CHARGE") || n.equals("BONE_MEAL") || n.equals("ARMOR_STAND") || n.equals("END_CRYSTAL") || n.equals("ITEM_FRAME") || n.equals("GLOW_ITEM_FRAME") || n.equals("PAINTING") || n.equals("BRUSH") || n.equals("HONEYCOMB") || n.equals("SHEARS");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void bucket(PlayerBucketEmptyEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void bucket2(PlayerBucketFillEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void useEntity(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof Player || e.getRightClicked() instanceof Enemy) return;
        if (deny(e.getPlayer(), e.getRightClicked().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void hurt(EntityDamageByEntityEvent e) {
        Entity v = e.getEntity();
        if (v instanceof Player || v instanceof Enemy) return;
        Player p = attacker(e.getDamager());
        if (p != null && deny(p, v.getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void hanging(HangingBreakByEntityEvent e) {
        Player p = e.getRemover() == null ? null : attacker(e.getRemover());
        if (p != null && deny(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void boom(EntityExplodeEvent e) { e.blockList().removeIf(b -> at(b.getLocation()) != null); }

    @EventHandler(ignoreCancelled = true)
    public void boom2(BlockExplodeEvent e) { e.blockList().removeIf(b -> at(b.getLocation()) != null); }

    @EventHandler(ignoreCancelled = true)
    public void piston(BlockPistonExtendEvent e) {
        Claim from = at(e.getBlock().getLocation());
        for (Block b : e.getBlocks()) {
            Claim to = at(b.getRelative(e.getDirection()).getLocation());
            if (to != null && (from == null || !from.owner.equals(to.owner))) { e.setCancelled(true); return; }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void flow(BlockFromToEvent e) {
        Claim to = at(e.getToBlock().getLocation());
        if (to == null) return;
        Claim from = at(e.getBlock().getLocation());
        if (from == null || !from.owner.equals(to.owner)) e.setCancelled(true);
    }

    static Player attacker(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr) { ProjectileSource s = pr.getShooter(); if (s instanceof Player p) return p; }
        if (d instanceof TNTPrimed t && t.getSource() instanceof Player p) return p;
        return null;
    }

    // ------------------------------------------------------------ "entering ..." messages

    static final Map<UUID, String> lastOwner = new HashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void move(PlayerMoveEvent e) {
        if (e.getFrom().getBlockX() >> 4 == e.getTo().getBlockX() >> 4 && e.getFrom().getBlockZ() >> 4 == e.getTo().getBlockZ() >> 4 && e.getFrom().getWorld() == e.getTo().getWorld()) return;
        Claim c = at(e.getTo());
        String now = c == null ? "" : c.owner;
        String before = lastOwner.put(e.getPlayer().getUniqueId(), now);
        if (before == null || before.equals(now)) return;
        if (c == null) T.bar(e.getPlayer(), "<gray>⛰ Wilderness");
        else T.bar(e.getPlayer(), (allowed(e.getPlayer(), e.getTo()) ? "<green>" : "<gold>") + "⌂ Entering " + c.ownerName + "'s land");
    }
}
