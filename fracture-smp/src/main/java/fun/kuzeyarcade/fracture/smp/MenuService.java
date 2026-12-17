package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.*;
import fun.kuzeyarcade.fracture.net.Net;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import fun.kuzeyarcade.fracture.orbital.RadarPattern;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.*;

/** Builds the data the control menu shows, and runs menu buttons. */
public final class MenuService {
    private MenuService() {}

    /** Players with the menu open get fresh data every second. */
    static final Set<UUID> WATCHING = new HashSet<>();

    public static void send(ServerPlayerEntity p, String tab, boolean open) {
        if (!ServerPlayNetworking.canSend(p, Net.MenuDataS2C.ID)) {
            if (open) p.sendMessage(Msg.info("The Fracture menu needs the mod on your game too. Commands: /bot, /orbital, /event, /home, /smp"), false);
            return;
        }
        if (open) WATCHING.add(p.getUuid());
        ServerPlayNetworking.send(p, new Net.MenuDataS2C(Config.gson().toJson(build(p)), open));
    }

    public static void closed(ServerPlayerEntity p) { WATCHING.remove(p.getUuid()); }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0 || WATCHING.isEmpty()) return;
        WATCHING.removeIf(id -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p == null) return true;
            send(p, "", false);
            return false;
        });
    }

    /** A menu button runs one of our commands as the player (all normal permission checks apply). */
    public static void action(ServerPlayerEntity p, String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        String root = c.split(" ")[0].toLowerCase();
        Set<String> allowed = Set.of("bot", "orbital", "event", "home", "sethome", "delhome", "homes", "spawn", "setspawn", "back",
            "tpa", "tpahere", "tpaccept", "tpdeny", "stats", "leaderboard", "smp", "fracture", "menuclose");
        if (!allowed.contains(root)) return;
        if (root.equals("menuclose")) { closed(p); return; }
        MinecraftServer server = p.getEntityWorld().getServer();
        server.getCommandManager().parseAndExecute(p.getCommandSource(), c);
        send(p, "", false);
    }

    static Map<String, Object> build(ServerPlayerEntity p) {
        MinecraftServer server = p.getEntityWorld().getServer();
        boolean op = Msg.isOp(p);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("me", p.getName().getString());
        m.put("op", op);
        m.put("online", server.getCurrentPlayerCount());
        m.put("maxPlayers", server.getMaxPlayerCount());
        m.put("mspt", Math.round(server.getAverageTickTime() * 10) / 10.0);
        List<String> names = new ArrayList<>();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) names.add(o.getName().getString());
        m.put("players", names);
        m.put("combat", CombatTag.secondsLeft(p));
        m.put("tpaRequests", Teleports.requestsFor(p.getUuid()));
        m.put("team", BotManager.playerTeam(p.getUuid()));

        Data.Stats s = Data.I.stats(p.getUuid(), p.getName().getString());
        m.put("stats", s);

        // homes
        List<Map<String, Object>> homes = new ArrayList<>();
        for (var e : Data.I.homes(p.getUuid()).entrySet())
            homes.add(Map.of("name", e.getKey(), "pos", e.getValue().pretty(), "dim", e.getValue().dim.replace("minecraft:", "")));
        m.put("homes", homes);
        m.put("maxHomes", Config.I.maxHomes);
        m.put("hasBack", Data.I.backs.containsKey(p.getUuidAsString()));

        // bots
        List<Map<String, Object>> bots = new ArrayList<>();
        for (BotEntity b : BotManager.all()) {
            if (b.isRemoved()) continue;
            Map<String, Object> bm = new LinkedHashMap<>();
            bm.put("name", b.botName);
            bm.put("difficulty", b.difficulty.name());
            bm.put("weapon", b.weapon);
            bm.put("armor", b.armor);
            bm.put("mode", b.mode.name());
            bm.put("team", b.team());
            bm.put("skin", b.skin());
            bm.put("hp", Math.round(b.getHealth()));
            bm.put("maxHp", Math.round(b.getMaxHealth()));
            bm.put("dist", b.getEntityWorld() == p.getEntityWorld() ? (int) b.distanceTo(p) : -1);
            bm.put("mine", p.getUuid().equals(b.owner));
            bots.add(bm);
        }
        m.put("bots", bots);
        m.put("botLimit", op ? Config.I.botLimitTotal : Config.I.botLimitPerPlayer);
        m.put("skins", BotManager.SKINS);
        m.put("weapons", BotManager.WEAPONS);
        m.put("armors", BotManager.ARMORS);
        m.put("builds", Schematic.available());
        m.put("activeBuilds", BuildTask.describe());

        // orbitals
        List<Map<String, Object>> cannons = new ArrayList<>();
        for (OrbitalType t : OrbitalType.values()) cannons.add(Map.of("id", t.name(), "title", t.title, "desc", t.desc));
        m.put("cannons", cannons);
        m.put("orbital", Data.I.orbital(p.getUuid()));
        List<String> pats = new ArrayList<>();
        for (RadarPattern r : RadarPattern.values()) pats.add(r.name());
        m.put("patterns", pats);
        m.put("mobs", new ArrayList<>(OrbitalManager.MOBS.keySet()));
        Long last = Data.I.lastStrike.get(p.getUuidAsString());
        long cd = op || last == null ? 0 : Math.max(0, Config.I.orbitalCooldownSeconds * 1000L - (System.currentTimeMillis() - last)) / 1000;
        m.put("cooldown", cd);
        m.put("cooldownMax", Config.I.orbitalCooldownSeconds);
        m.put("orbitalsAllowed", Config.I.orbitalsEnabled && (op || Config.I.orbitalsForEveryone));

        // Far Lands
        List<String> found = new ArrayList<>();
        Set<Integer> disc = Data.I.discovered.getOrDefault(p.getUuidAsString(), Set.of());
        synchronized (Data.I.outposts) {
            for (int i = 0; i < Data.I.outposts.size(); i++) if (op || disc.contains(i)) found.add(Data.I.outposts.get(i).pretty());
        }
        m.put("outposts", found);
        m.put("farLandsDistance", Config.I.outpostMinDistance);

        // events
        m.put("event", Events.info(p.getUuid()));

        // leaderboards
        Map<String, List<Map<String, Object>>> boards = new LinkedHashMap<>();
        boards.put("kills", top(st -> st.kills));
        boards.put("botKills", top(st -> st.botKills));
        boards.put("strikes", top(st -> st.strikes));
        boards.put("eventsWon", top(st -> st.eventsWon));
        boards.put("deaths", top(st -> st.deaths));
        m.put("boards", boards);

        if (op) {
            m.put("config", Config.I);
            m.put("banned", Data.I.bannedItems);
            m.put("enchantLimits", Data.I.enchantLimits);
            m.put("activeStrikes", OrbitalManager.activeStrikes());
        }
        return m;
    }

    static List<Map<String, Object>> top(java.util.function.ToIntFunction<Data.Stats> f) {
        List<Map<String, Object>> out = new ArrayList<>();
        Data.I.stats.values().stream().filter(s -> f.applyAsInt(s) > 0)
            .sorted((a, b) -> Integer.compare(f.applyAsInt(b), f.applyAsInt(a))).limit(10)
            .forEach(s -> out.add(Map.of("name", s.name, "value", f.applyAsInt(s))));
        return out;
    }
}
