package fun.kuzeyarcade.fracturepaper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.*;

/** Clans: a tag in chat, no friendly fire, shared land and a coin bank. */
public final class Clans {
    private Clans() {}

    public static class Clan {
        public String name = "", tag = "", color = "aqua", leader = "";
        public List<String> members = new ArrayList<>();
        public Set<String> invites = new HashSet<>();
        public long created, bank;
    }

    public static final List<String> COLORS = List.of("red", "gold", "yellow", "green", "dark_green", "aqua", "dark_aqua", "blue", "light_purple", "dark_purple", "white", "gray");

    public static Clan of(String uuid) {
        if (!Plugins.on(Plugins.Plugin.CLANS)) return null;
        for (Clan c : Store.I.clans.values()) if (c.members.contains(uuid)) return c;
        return null;
    }
    public static Clan of(Player p) { return of(p.getUniqueId().toString()); }

    public static boolean same(Player a, Player b) { return sameIds(a.getUniqueId().toString(), b.getUniqueId().toString()); }
    public static boolean sameIds(String a, String b) {
        if (a.equals(b)) return false;
        Clan c = of(a);
        return c != null && c.members.contains(b);
    }

    public static Clan byName(String n) {
        for (Clan c : Store.I.clans.values()) if (c.name.equalsIgnoreCase(n) || c.tag.equalsIgnoreCase(n)) return c;
        return null;
    }

    public static String create(Player p, String name, String tag) {
        if (!Plugins.on(Plugins.Plugin.CLANS)) return "Clans are off.";
        if (of(p) != null) return "Leave your clan first.";
        if (!name.matches("[A-Za-z0-9_]{3,16}")) return "Clan names: 3-16 letters, numbers or _.";
        tag = tag.toUpperCase(Locale.ROOT);
        if (!tag.matches("[A-Z0-9]{2,5}")) return "Tags: 2-5 letters or numbers.";
        if (byName(name) != null || byName(tag) != null) return "That name or tag is taken.";
        if (!Economy.pay(p, Cfg.clanCost)) return "A clan costs " + Cfg.clanCost + " " + T.COIN + ".";
        Clan c = new Clan();
        c.name = name; c.tag = tag; c.leader = p.getUniqueId().toString(); c.created = System.currentTimeMillis();
        c.color = COLORS.get(new Random().nextInt(COLORS.size()));
        c.members.add(c.leader);
        Store.I.clans.put(name.toLowerCase(Locale.ROOT), c);
        T.all("<yellow>⚑ " + p.getName() + " founded the clan " + tagOf(c) + " " + name + "!");
        Economy.unlock(p, "clan");
        refresh(p);
        return null;
    }

    public static String tagOf(Clan c) { return "<" + c.color + ">[" + c.tag + "]</" + c.color + ">"; }

    public static String invite(Player p, Player t) {
        Clan c = of(p);
        if (c == null) return "You're not in a clan.";
        if (!c.leader.equals(p.getUniqueId().toString())) return "Only the leader can invite.";
        if (of(t) != null) return t.getName() + " is already in a clan.";
        if (c.members.size() >= Cfg.clanMax) return "Your clan is full (" + Cfg.clanMax + ").";
        c.invites.add(t.getUniqueId().toString());
        T.toast(t, "<yellow>⚑ Clan invite", p.getName() + " invited you to " + c.name + ". Type /clan join " + c.name);
        return null;
    }

    public static String join(Player p, String name) {
        if (of(p) != null) return "Leave your clan first.";
        Clan c = byName(name);
        if (c == null) return "No clan called " + name + ".";
        if (!c.invites.remove(p.getUniqueId().toString())) return "You need an invite from " + c.name + "'s leader.";
        if (c.members.size() >= Cfg.clanMax) return "That clan is full.";
        c.members.add(p.getUniqueId().toString());
        tell(c, "<green>" + p.getName() + " joined the clan!");
        Economy.unlock(p, "clan");
        refresh(p);
        return null;
    }

    public static String leave(Player p) {
        Clan c = of(p);
        if (c == null) return "You're not in a clan.";
        String id = p.getUniqueId().toString();
        c.members.remove(id);
        if (c.members.isEmpty()) { Store.I.clans.values().remove(c); T.msg(p, "The clan " + c.name + " was closed."); }
        else {
            if (c.leader.equals(id)) { c.leader = c.members.get(0); tell(c, "<yellow>" + Store.nameOf(c.leader) + " is the new leader."); }
            tell(c, "<red>" + p.getName() + " left the clan.");
        }
        refresh(p);
        return null;
    }

    public static String kick(Player p, String name) {
        Clan c = of(p);
        if (c == null || !c.leader.equals(p.getUniqueId().toString())) return "Only a clan leader can kick.";
        String id = Store.I.uuidByName(name);
        if (id == null || !c.members.contains(id) || id.equals(c.leader)) return name + " isn't a member you can kick.";
        c.members.remove(id);
        tell(c, "<red>" + name + " was kicked.");
        Player t = Bukkit.getPlayer(UUID.fromString(id));
        if (t != null) { T.bad(t, "You were kicked from " + c.name + "."); refresh(t); }
        return null;
    }

    public static String disband(Player p) {
        Clan c = of(p);
        if (c == null || !c.leader.equals(p.getUniqueId().toString())) return "Only a clan leader can disband.";
        if (c.bank > 0) Economy.add(p, c.bank, "clan bank");
        Store.I.clans.values().remove(c);
        T.all("<red>⚑ The clan " + c.name + " was disbanded.");
        for (String m : c.members) { Player t = Bukkit.getPlayer(UUID.fromString(m)); if (t != null) refresh(t); }
        return null;
    }

    public static String color(Player p, String col) {
        Clan c = of(p);
        if (c == null || !c.leader.equals(p.getUniqueId().toString())) return "Only a clan leader can change the colour.";
        col = col.toLowerCase(Locale.ROOT);
        if (!COLORS.contains(col)) return "Colours: " + String.join(", ", COLORS);
        c.color = col;
        for (String m : c.members) { Player t = Bukkit.getPlayer(UUID.fromString(m)); if (t != null) refresh(t); }
        return null;
    }

    public static String deposit(Player p, long n) {
        Clan c = of(p);
        if (c == null) return "You're not in a clan.";
        if (n <= 0 || !Economy.pay(p, n)) return "You don't have " + n + " " + T.COIN + ".";
        c.bank += n;
        tell(c, "<gold>" + p.getName() + " put " + n + " " + T.COIN + " in the bank (" + c.bank + ").");
        return null;
    }

    public static String withdraw(Player p, long n) {
        Clan c = of(p);
        if (c == null || !c.leader.equals(p.getUniqueId().toString())) return "Only the leader can take from the bank.";
        if (n <= 0 || c.bank < n) return "The bank has " + c.bank + " " + T.COIN + ".";
        c.bank -= n;
        Economy.add(p, n, "from the clan bank");
        return null;
    }

    public static void chat(Player p, String msg) {
        Clan c = of(p);
        if (c == null) { T.bad(p, "You're not in a clan."); return; }
        tell(c, "<white>" + p.getName() + ": <gray>" + T.esc(msg));
    }

    static void tell(Clan c, String m) {
        for (String id : c.members) {
            Player t = Bukkit.getPlayer(UUID.fromString(id));
            if (t != null) { t.sendMessage(T.c(tagOf(c) + " " + m)); T.sound(t, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.4f, 1.5f); }
        }
    }

    /** The name in chat and the tab list: [TAG] Title Name. */
    public static void refresh(Player p) {
        Clan c = of(p);
        Profile pr = Store.I.profile(p);
        Component name = Component.text(p.getName());
        if (pr.title != null && !pr.title.isEmpty()) name = T.c("<gray>" + T.esc(pr.title) + "</gray> ").append(name);
        if (c != null) name = T.c(tagOf(c) + " ").append(name);
        p.displayName(name);
        p.playerListName(name);
    }

    public static NamedTextColor named(Clan c) {
        NamedTextColor n = NamedTextColor.NAMES.value(c.color);
        return n == null ? NamedTextColor.AQUA : n;
    }
}
