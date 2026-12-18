package fun.kuzeyarcade.fracturepaper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Text helpers (MiniMessage). */
public final class T {
    private T() {}
    public static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<gradient:#7b5cff:#3fd0ff><b>Fracture</b></gradient> <dark_gray>»</dark_gray> ";
    public static final String COIN = "⛃";

    public static Component c(String s) { return MM.deserialize(s); }
    /** For item names and lore: no italics. */
    public static Component i(String s) { return MM.deserialize("<!i>" + s); }
    public static String esc(String s) { return MM.escapeTags(s); }

    public static void msg(CommandSender s, String m) { s.sendMessage(c(PREFIX + "<gray>" + m)); }
    public static void good(CommandSender s, String m) { s.sendMessage(c(PREFIX + "<green>" + m)); }
    public static void bad(CommandSender s, String m) { s.sendMessage(c(PREFIX + "<red>" + m)); }
    public static void all(String m) { Bukkit.broadcast(c(PREFIX + m)); }

    static final Map<UUID, Long> quiet = new HashMap<>();
    /** Action bar message that pauses the power HUD for a moment. */
    public static void bar(Player p, String m) { p.sendActionBar(c(m)); quiet.put(p.getUniqueId(), System.currentTimeMillis() + 2500); }
    public static boolean quiet(Player p) { Long q = quiet.get(p.getUniqueId()); return q != null && q > System.currentTimeMillis(); }

    public static void title(Player p, String title, String sub) {
        p.showTitle(Title.title(c(title), c(sub), Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(3), Duration.ofMillis(600))));
    }

    /** A "toast": title-less chat card plus a sound. */
    public static void toast(Player p, String head, String body) {
        p.sendMessage(c("<dark_gray>┃</dark_gray> " + head));
        if (body != null && !body.isEmpty()) p.sendMessage(c("<dark_gray>┃</dark_gray> <gray>" + body));
        sound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
    }

    public static void sound(Player p, Sound s, float v, float pitch) { p.playSound(p.getLocation(), s, v, pitch); }

    public static String time(long ms) {
        long s = ms / 1000;
        if (s >= 86400) return (s / 86400) + "d " + (s % 86400 / 3600) + "h";
        if (s >= 3600) return (s / 3600) + "h " + (s % 3600 / 60) + "m";
        if (s >= 60) return (s / 60) + "m " + (s % 60) + "s";
        return s + "s";
    }

    public static String pretty(String id) {
        StringBuilder b = new StringBuilder();
        for (String w : id.toLowerCase().split("_")) if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return b.toString().trim();
    }

    public static String hex(int rgb) { return String.format("<#%06x>", rgb & 0xFFFFFF); }
}
