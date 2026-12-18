package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

import java.util.*;

/** Clans: a name, a coloured chat tag, no friendly fire and shared land. */
public final class Clans {
    private Clans() {}

    public static final List<String> COLORS = List.of("aqua", "red", "gold", "yellow", "green", "dark_green", "blue", "dark_aqua", "light_purple", "dark_purple", "white", "gray");

    public static class Clan {
        public String name = "", tag = "", color = "aqua", leader = "";
        public Set<String> members = new TreeSet<>();
        public Set<String> invites = new TreeSet<>();
        public long created = 0;
        public long bank = 0;
    }

    /** The clan this player (uuid) is in, or null. */
    public static Clan of(String uuid) {
        if (uuid == null) return null;
        for (Clan c : Data.I.clans.values()) if (c.members.contains(uuid)) return c;
        return null;
    }

    public static boolean same(PlayerEntity a, PlayerEntity b) {
        if (a == null || b == null || a == b || !Plugins.on(Plugins.Plugin.CLANS)) return false;
        Clan c = of(a.getUuidAsString());
        return c != null && c.members.contains(b.getUuidAsString());
    }

    static String name(String uuid) { Profile p = Data.I.profiles.get(uuid); return p == null ? "?" : p.name; }

    static void tell(MinecraftServer server, Clan c, String title, String body) {
        for (String m : c.members) {
            ServerPlayerEntity o = server.getPlayerManager().getPlayer(UUID.fromString(m));
            if (o != null) { Msg.toast(o, title, body, "minecraft:shield"); Msg.sound(o, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.7f, 1.3f); }
        }
    }

    public static String create(ServerPlayerEntity p, String name, String tag) {
        String off = Plugins.off(Plugins.Plugin.CLANS); if (off != null) return off;
        if (of(p.getUuidAsString()) != null) return "You are already in a clan. /clan leave first.";
        if (!name.matches("[A-Za-z0-9_]{3,16}")) return "Clan names are 3-16 letters, numbers or _.";
        tag = tag.toUpperCase();
        if (!tag.matches("[A-Z0-9]{2,5}")) return "Tags are 2-5 letters or numbers.";
        if (Data.I.clans.containsKey(name)) return "That clan name is taken.";
        for (Clan c : Data.I.clans.values()) if (c.tag.equalsIgnoreCase(tag)) return "That tag is taken.";
        long cost = Config.I.coinsEnabled ? Config.I.clanCreateCost : 0;
        if (cost > 0 && !Economy.spend(p, cost)) return "Starting a clan costs " + cost + " " + Economy.COIN + ".";
        Clan c = new Clan();
        c.name = name; c.tag = tag; c.leader = p.getUuidAsString(); c.members.add(c.leader); c.created = System.currentTimeMillis();
        c.color = COLORS.get(Math.abs(name.hashCode()) % COLORS.size());
        Data.I.clans.put(name, c);
        Msg.toast(p, "⚑ Clan created", "[" + tag + "] " + name + ". Invite friends with /clan invite <player>", "minecraft:shield");
        Msg.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        Economy.unlock(p, "clan");
        return null;
    }

    public static String invite(ServerPlayerEntity p, ServerPlayerEntity target) {
        String off = Plugins.off(Plugins.Plugin.CLANS); if (off != null) return off;
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (!c.leader.equals(p.getUuidAsString())) return "Only the clan leader can invite.";
        if (c.members.size() >= Config.I.clanMaxMembers) return "Your clan is full (" + Config.I.clanMaxMembers + ").";
        if (of(target.getUuidAsString()) != null) return target.getName().getString() + " is already in a clan.";
        c.invites.add(target.getUuidAsString());
        Msg.toast(target, "⚑ Clan invite", p.getName().getString() + " invited you to [" + c.tag + "] " + c.name + ". /clan join " + c.name, "minecraft:shield");
        Msg.sound(target, SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 0.8f, 1.2f);
        return null;
    }

    public static String join(ServerPlayerEntity p, String name) {
        String off = Plugins.off(Plugins.Plugin.CLANS); if (off != null) return off;
        Clan c = Data.I.clans.get(name);
        if (c == null) return "No clan called " + name + ".";
        if (of(p.getUuidAsString()) != null) return "You are already in a clan.";
        if (!c.invites.contains(p.getUuidAsString())) return "You need an invite from " + name(c.leader) + ".";
        if (c.members.size() >= Config.I.clanMaxMembers) return "That clan is full.";
        c.invites.remove(p.getUuidAsString());
        c.members.add(p.getUuidAsString());
        tell(p.getEntityWorld().getServer(), c, "⚑ New member", p.getName().getString() + " joined [" + c.tag + "] " + c.name + "!");
        return null;
    }

    public static String leave(ServerPlayerEntity p) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (c.leader.equals(p.getUuidAsString())) {
            if (c.members.size() > 1) {
                c.members.remove(p.getUuidAsString());
                c.leader = c.members.iterator().next();
                tell(p.getEntityWorld().getServer(), c, "⚑ New leader", name(c.leader) + " now leads " + c.name + ".");
                return null;
            }
            return disband(p);
        }
        c.members.remove(p.getUuidAsString());
        tell(p.getEntityWorld().getServer(), c, "⚑ Member left", p.getName().getString() + " left the clan.");
        return null;
    }

    public static String kick(ServerPlayerEntity p, String who) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (!c.leader.equals(p.getUuidAsString())) return "Only the leader can kick.";
        for (String m : c.members) if (name(m).equalsIgnoreCase(who) && !m.equals(c.leader)) {
            c.members.remove(m);
            ServerPlayerEntity o = p.getEntityWorld().getServer().getPlayerManager().getPlayer(UUID.fromString(m));
            if (o != null) Msg.toast(o, "⚑ Kicked", "You were removed from " + c.name + ".", "minecraft:shield");
            return null;
        }
        return who + " isn't in your clan.";
    }

    public static String disband(ServerPlayerEntity p) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (!c.leader.equals(p.getUuidAsString()) && !Msg.isOp(p)) return "Only the leader can disband the clan.";
        tell(p.getEntityWorld().getServer(), c, "⚑ Clan disbanded", c.name + " is no more.");
        if (c.bank > 0) Economy.add(p, c.bank, "clan bank returned");
        Data.I.clans.remove(c.name);
        return null;
    }

    public static String color(ServerPlayerEntity p, String color) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (!c.leader.equals(p.getUuidAsString())) return "Only the leader can change the colour.";
        if (!COLORS.contains(color.toLowerCase())) return "Colours: " + String.join(", ", COLORS);
        c.color = color.toLowerCase();
        return null;
    }

    public static String deposit(ServerPlayerEntity p, long amount) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (amount <= 0) return "Pick an amount above 0.";
        if (!Economy.spend(p, amount)) return "You don't have that many coins.";
        c.bank += amount;
        tell(p.getEntityWorld().getServer(), c, "⚑ Clan bank", p.getName().getString() + " added " + amount + " " + Economy.COIN + " (bank: " + c.bank + ")");
        return null;
    }

    public static String withdraw(ServerPlayerEntity p, long amount) {
        Clan c = of(p.getUuidAsString());
        if (c == null) return "You are not in a clan.";
        if (!c.leader.equals(p.getUuidAsString())) return "Only the leader can take coins out.";
        if (amount <= 0 || amount > c.bank) return "The bank has " + c.bank + " " + Economy.COIN + ".";
        c.bank -= amount;
        Economy.add(p, amount, "from the clan bank");
        return null;
    }

    public static Map<String, Object> describe(Clan c, boolean full) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", c.name); m.put("tag", c.tag); m.put("color", c.color); m.put("leader", name(c.leader));
        m.put("size", c.members.size()); m.put("bank", c.bank);
        int kills = 0;
        for (String u : c.members) { Data.Stats s = Data.I.stats.get(u); if (s != null) kills += s.kills; }
        m.put("kills", kills);
        int land = 0;
        for (Claims.Claim cl : Data.I.claims.values()) if (c.members.contains(cl.owner)) land++;
        m.put("land", land);
        if (full) {
            List<String> mem = new ArrayList<>();
            for (String u : c.members) mem.add(name(u));
            m.put("members", mem);
        }
        return m;
    }
}
