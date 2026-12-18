package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

/** Homes, spawn and teleport requests, with a 3 second warm-up. */
public final class Homes {
    private Homes() {}
    static final Map<UUID, UUID> requests = new HashMap<>(); // target -> asker
    static final Set<UUID> warming = new HashSet<>();

    public static String set(Player p, String name) {
        if (!Plugins.on(Plugins.Plugin.HOMES)) return "Homes are off.";
        name = name.toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_]{1,16}")) return "Home names: 1-16 letters or numbers.";
        Profile pr = Store.I.profile(p);
        if (!pr.homes.containsKey(name) && pr.homes.size() >= Cfg.maxHomes) return "You can have " + Cfg.maxHomes + " homes. Delete one with /delhome.";
        pr.homes.put(name, Store.loc(p.getLocation()));
        T.good(p, "Home '" + name + "' set.");
        return null;
    }

    public static String go(Player p, String name) {
        if (!Plugins.on(Plugins.Plugin.HOMES)) return "Homes are off.";
        Profile pr = Store.I.profile(p);
        if (pr.homes.isEmpty()) return "You have no homes. Use /sethome.";
        String key = name == null ? pr.homes.keySet().iterator().next() : name.toLowerCase(Locale.ROOT);
        Location l = Store.loc(pr.homes.get(key));
        if (l == null) return "No home called " + key + ". Your homes: " + String.join(", ", pr.homes.keySet());
        warmup(p, l, "home " + key);
        return null;
    }

    public static String del(Player p, String name) {
        if (Store.I.profile(p).homes.remove(name.toLowerCase(Locale.ROOT)) == null) return "No home called " + name + ".";
        T.good(p, "Home deleted.");
        return null;
    }

    public static Location spawn() {
        Location l = Store.loc(Store.I.spawn);
        return l != null ? l : Bukkit.getWorlds().get(0).getSpawnLocation().add(0.5, 0, 0.5);
    }

    public static String tpa(Player p, Player t) {
        if (!Plugins.on(Plugins.Plugin.HOMES)) return "Teleports are off.";
        if (p == t) return "That's you!";
        requests.put(t.getUniqueId(), p.getUniqueId());
        T.toast(t, "<aqua>➜ " + p.getName() + " wants to teleport to you", "/tpaccept or /tpdeny (60s)");
        Bukkit.getScheduler().runTaskLater(FracturePlugin.get(), () -> requests.remove(t.getUniqueId(), p.getUniqueId()), 1200);
        T.good(p, "Request sent to " + t.getName() + ".");
        return null;
    }

    public static String accept(Player t, boolean yes) {
        UUID a = requests.remove(t.getUniqueId());
        Player asker = a == null ? null : Bukkit.getPlayer(a);
        if (asker == null) return "No teleport request.";
        if (!yes) { T.bad(asker, t.getName() + " said no."); return null; }
        warmup(asker, t.getLocation(), t.getName());
        T.good(t, "Accepted.");
        return null;
    }

    public static void warmup(Player p, Location to, String what) {
        if (!warming.add(p.getUniqueId())) return;
        Location start = p.getLocation();
        T.bar(p, "<aqua>Teleporting to " + what + " in 3s. Don't move!");
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline()) { warming.remove(p.getUniqueId()); cancel(); return; }
                if (p.getLocation().getWorld() != start.getWorld() || p.getLocation().distanceSquared(start) > 1.5) { warming.remove(p.getUniqueId()); T.bar(p, "<red>Teleport cancelled: you moved."); cancel(); return; }
                p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 20, 0.4, 0.8, 0.4, 0.3);
                if (++t >= 6) {
                    warming.remove(p.getUniqueId());
                    p.teleport(to);
                    T.sound(p, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
                    cancel();
                }
            }
        }.runTaskTimer(FracturePlugin.get(), 10, 10);
    }
}
