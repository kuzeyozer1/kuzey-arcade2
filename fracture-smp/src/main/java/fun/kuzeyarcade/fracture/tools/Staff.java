package fun.kuzeyarcade.fracture.tools;

import fun.kuzeyarcade.fracture.FractureSMP;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.BannedPlayerEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;

import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Staff tools for operators: mute, temp-ban, kick, freeze, vanish and staff mode.
 * Vanished staff can't be seen by normal players (not in the world and not in the tab list); other operators still see them.
 * Staff mode = vanish + spectator; turning it off puts you back where you were, in your old game mode.
 */
public final class Staff {
    private Staff() {}

    /** Where frozen players have to stay. */
    static final Map<UUID, net.minecraft.util.math.Vec3d> FROZEN = new HashMap<>();

    public static class StaffState { public String mode = "survival"; public Data.Loc back; }

    // ------------------------------------------------------------------ checks used by other code

    public static boolean vanished(ServerPlayerEntity p) { return Data.I.vanished.contains(p.getUuidAsString()); }

    /** Can `viewer` see `target`? (Used by the tracking mixin and the tab list.) */
    public static boolean canSee(ServerPlayerEntity target, ServerPlayerEntity viewer) {
        return target == viewer || !vanished(target) || Msg.isOp(viewer);
    }

    /** Muted players can't chat. Returns false to block the message. */
    public static boolean allowChat(ServerPlayerEntity p) {
        Long until = Data.I.mutes.get(p.getUuidAsString());
        if (until == null) return true;
        if (until != 0 && until < System.currentTimeMillis()) { Data.I.mutes.remove(p.getUuidAsString()); Data.I.muteReasons.remove(p.getUuidAsString()); return true; }
        String why = Data.I.muteReasons.getOrDefault(p.getUuidAsString(), "");
        p.sendMessage(Msg.bad("You are muted" + (until == 0 ? "" : " for " + left(until - System.currentTimeMillis())) + (why.isEmpty() ? "." : ": " + why)), false);
        return false;
    }

    public static boolean frozen(net.minecraft.entity.player.PlayerEntity p) { return FROZEN.containsKey(p.getUuid()); }

    public static void tick(MinecraftServer server) {
        if (FROZEN.isEmpty()) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            var at = FROZEN.get(p.getUuid());
            if (at == null) continue;
            if (p.squaredDistanceTo(at) > 0.04) p.requestTeleport(at.x, at.y, at.z);
            if (server.getTicks() % 40 == 0) Msg.bar(p, Msg.bad("A staff member froze you. Please wait."));
        }
    }

    /** A player joined: hide vanished staff from them, and tell staff they are still vanished. */
    public static void onJoin(ServerPlayerEntity joined, MinecraftServer server) {
        List<UUID> hidden = new ArrayList<>();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList())
            if (o != joined && !canSee(o, joined)) hidden.add(o.getUuid());
        if (!hidden.isEmpty()) joined.networkHandler.sendPacket(new PlayerRemoveS2CPacket(hidden));
        if (vanished(joined)) {
            if (!Msg.isOp(joined)) { Data.I.vanished.remove(joined.getUuidAsString()); return; } // lost op: no more vanish
            // Only fix the tab lists here. The player isn't in the world's tracking yet, and the
            // canBeSpectated mixin already keeps them from being sent to players who aren't ops.
            refresh(joined, server, false);
            joined.sendMessage(Msg.info("You are still vanished. /vanish to show yourself."), false);
        }
    }

    public static void onLeave(ServerPlayerEntity p) { FROZEN.remove(p.getUuid()); }

    /** After vanish changes: update the tab list and who is tracking this player. */
    static void refresh(ServerPlayerEntity p, MinecraftServer server) { refresh(p, server, true); }

    static void refresh(ServerPlayerEntity p, MinecraftServer server, boolean retrack) {
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            if (o == p) continue;
            if (canSee(p, o)) o.networkHandler.sendPacket(PlayerListS2CPacket.entryFromPlayer(List.of(p)));
            else o.networkHandler.sendPacket(new PlayerRemoveS2CPacket(List.of(p.getUuid())));
        }
        if (!retrack || p.isRemoved() || p.networkHandler == null) return;
        try {
            ((ServerWorld) p.getEntityWorld()).getChunkManager().chunkLoadingManager.updatePosition(p);
        } catch (RuntimeException e) {
            FractureSMP.LOG.warn("Couldn't update who can see {} after vanish: {}", p.getName().getString(), e.toString());
        }
    }

    // ------------------------------------------------------------------ commands

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("mute").requires(Msg::isOp).then(argument("player", EntityArgumentType.player())
            .executes(c -> mute(c, "", ""))
            .then(argument("time", StringArgumentType.word()).executes(c -> mute(c, Cmd.str(c, "time"), ""))
                .then(argument("reason", StringArgumentType.greedyString()).executes(c -> mute(c, Cmd.str(c, "time"), Cmd.str(c, "reason")))))));
        d.register(literal("unmute").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> {
            ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
            boolean was = Data.I.mutes.remove(t.getUuidAsString()) != null;
            Data.I.muteReasons.remove(t.getUuidAsString());
            if (was) t.sendMessage(Msg.good("You can chat again."), false);
            Msg.ok(c.getSource(), was ? t.getName().getString() + " can chat again." : t.getName().getString() + " wasn't muted.");
            return 1;
        })));
        d.register(literal("tempban").requires(Msg::isOp).then(argument("player", EntityArgumentType.player())
            .then(argument("time", StringArgumentType.word()).executes(c -> tempban(c, ""))
                .then(argument("reason", StringArgumentType.greedyString()).executes(c -> tempban(c, Cmd.str(c, "reason")))))));
        d.register(literal("freeze").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> {
            ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
            if (FROZEN.remove(t.getUuid()) != null) { t.sendMessage(Msg.good("You can move again."), false); Msg.ok(c.getSource(), t.getName().getString() + " can move again."); }
            else { FROZEN.put(t.getUuid(), t.getEntityPos()); t.sendMessage(Msg.bad("A staff member froze you."), false); Msg.ok(c.getSource(), "Froze " + t.getName().getString() + ". Run it again to unfreeze."); }
            return 1;
        })));
        d.register(literal("vanish").requires(Msg::isOp).executes(c -> { vanish(c.getSource().getPlayerOrThrow(), null); return 1; })
            .then(literal("on").executes(c -> { vanish(c.getSource().getPlayerOrThrow(), true); return 1; }))
            .then(literal("off").executes(c -> { vanish(c.getSource().getPlayerOrThrow(), false); return 1; })));
        d.register(literal("v").requires(Msg::isOp).executes(c -> { vanish(c.getSource().getPlayerOrThrow(), null); return 1; }));
        d.register(literal("staff").requires(Msg::isOp).executes(c -> { staffMode(c.getSource().getPlayerOrThrow()); return 1; })
            .then(literal("list").executes(Staff::list)));
    }

    static int mute(CommandContext<ServerCommandSource> c, String time, String reason) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
        long ms = time.isEmpty() ? 0 : parse(time);
        if (ms < 0) { Msg.bad(c.getSource(), "Use a time like 10m, 2h or 7d (or leave it out for forever)."); return 0; }
        Data.I.mutes.put(t.getUuidAsString(), ms == 0 ? 0L : System.currentTimeMillis() + ms);
        if (!reason.isEmpty()) Data.I.muteReasons.put(t.getUuidAsString(), reason); else Data.I.muteReasons.remove(t.getUuidAsString());
        t.sendMessage(Msg.bad("You were muted" + (ms == 0 ? "" : " for " + left(ms)) + (reason.isEmpty() ? "." : ": " + reason)), false);
        Msg.ok(c.getSource(), "Muted " + t.getName().getString() + (ms == 0 ? " until /unmute." : " for " + left(ms) + "."));
        return 1;
    }

    static int tempban(CommandContext<ServerCommandSource> c, String reason) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
        long ms = parse(Cmd.str(c, "time"));
        if (ms <= 0) { Msg.bad(c.getSource(), "Use a time like 30m, 12h or 7d."); return 0; }
        if (Msg.isOp(t)) { Msg.bad(c.getSource(), "You can't ban another operator."); return 0; }
        String why = reason.isEmpty() ? "Banned by staff" : reason;
        Date until = new Date(System.currentTimeMillis() + ms);
        MinecraftServer server = c.getSource().getServer();
        server.getPlayerManager().getUserBanList().add(new BannedPlayerEntry(new PlayerConfigEntry(t.getUuid(), t.getName().getString()),
            new Date(), c.getSource().getName(), until, why));
        t.networkHandler.disconnect(Text.literal("You are banned for " + left(ms) + ".\n").formatted(Formatting.RED).append(Text.literal(why).formatted(Formatting.GRAY)));
        Msg.ok(c.getSource(), "Banned " + t.getName().getString() + " for " + left(ms) + ". /pardon " + t.getName().getString() + " to undo.");
        return 1;
    }

    public static void vanish(ServerPlayerEntity p, Boolean want) {
        boolean now = vanished(p);
        boolean on = want == null ? !now : want;
        if (on == now) { Msg.bar(p, Msg.info(on ? "You are already vanished." : "You are already visible.")); return; }
        if (on) Data.I.vanished.add(p.getUuidAsString()); else Data.I.vanished.remove(p.getUuidAsString());
        MinecraftServer server = p.getEntityWorld().getServer();
        refresh(p, server);
        p.sendMessage(on ? Msg.info("You vanished. Normal players can't see you or find you in the tab list.") : Msg.good("You are visible again."), false);
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList())
            if (o != p && Msg.isOp(o)) o.sendMessage(Msg.ok(p.getName().getString() + (on ? " vanished." : " is visible again.")), false);
    }

    /** Staff mode: vanish + spectator. Off: back to where you were, in your old game mode. */
    static void staffMode(ServerPlayerEntity p) {
        String id = p.getUuidAsString();
        StaffState st = Data.I.staffMode.get(id);
        if (st == null) {
            st = new StaffState();
            st.mode = p.getGameMode().asString();
            st.back = Data.Loc.of(p);
            Data.I.staffMode.put(id, st);
            vanish(p, true);
            p.changeGameMode(GameMode.SPECTATOR);
            p.sendMessage(Msg.info("Staff mode on: you are vanished and flying through walls. /staff again to go back."), false);
        } else {
            Data.I.staffMode.remove(id);
            GameMode gm = GameMode.byId(st.mode, GameMode.SURVIVAL);
            if (st.back != null) {
                ServerWorld w = st.back.world(p.getEntityWorld().getServer());
                p.teleport(w, st.back.x, st.back.y, st.back.z, Set.of(), st.back.yaw, st.back.pitch, false);
            }
            p.changeGameMode(gm);
            vanish(p, false);
            p.sendMessage(Msg.good("Staff mode off: back where you were."), false);
        }
    }

    public static boolean inStaffMode(ServerPlayerEntity p) { return Data.I.staffMode.containsKey(p.getUuidAsString()); }

    static int list(CommandContext<ServerCommandSource> c) {
        MinecraftServer server = c.getSource().getServer();
        List<String> muted = new ArrayList<>();
        for (var e : Data.I.mutes.entrySet()) {
            var prof = server.getPlayerManager().getPlayer(UUID.fromString(e.getKey()));
            muted.add((prof != null ? prof.getName().getString() : e.getKey().substring(0, 8)) + (e.getValue() == 0 ? "" : " (" + left(e.getValue() - System.currentTimeMillis()) + ")"));
        }
        List<String> v = new ArrayList<>(), f = new ArrayList<>();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) { if (vanished(o)) v.add(o.getName().getString()); if (frozen(o)) f.add(o.getName().getString()); }
        Msg.ok(c.getSource(), "Muted: " + (muted.isEmpty() ? "nobody" : String.join(", ", muted)));
        Msg.ok(c.getSource(), "Vanished: " + (v.isEmpty() ? "nobody" : String.join(", ", v)) + " · Frozen: " + (f.isEmpty() ? "nobody" : String.join(", ", f)));
        return 1;
    }

    /** For the Staff tab in the menu. */
    public static Map<String, Object> info(ServerPlayerEntity viewer) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("vanished", vanished(viewer));
        m.put("staffMode", inStaffMode(viewer));
        List<Map<String, Object>> players = new ArrayList<>();
        for (ServerPlayerEntity o : viewer.getEntityWorld().getServer().getPlayerManager().getPlayerList()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("name", o.getName().getString());
            pm.put("op", Msg.isOp(o));
            Long mu = Data.I.mutes.get(o.getUuidAsString());
            pm.put("muted", mu != null && (mu == 0 || mu > System.currentTimeMillis()));
            pm.put("frozen", frozen(o));
            pm.put("vanished", vanished(o));
            players.add(pm);
        }
        m.put("players", players);
        return m;
    }

    // ------------------------------------------------------------------ time helpers

    /** "10m", "2h", "7d", "30s", "1w" -> milliseconds; -1 if it can't be read. */
    public static long parse(String s) {
        if (s == null || s.length() < 2) return -1;
        char u = Character.toLowerCase(s.charAt(s.length() - 1));
        long n;
        try { n = Long.parseLong(s.substring(0, s.length() - 1)); } catch (NumberFormatException e) { return -1; }
        if (n <= 0) return -1;
        return switch (u) { case 's' -> n * 1000; case 'm' -> n * 60_000; case 'h' -> n * 3_600_000; case 'd' -> n * 86_400_000; case 'w' -> n * 604_800_000; default -> -1; };
    }

    public static String left(long ms) {
        long m = Math.max(1, ms / 60_000);
        if (m < 60) return m + " min";
        long h = m / 60;
        if (h < 48) return h + " h";
        return (h / 24) + " days";
    }

    /** Tiny copy of cmd.Cmd.str (that one is package-private). */
    static final class Cmd { static String str(CommandContext<ServerCommandSource> c, String n) { return StringArgumentType.getString(c, n); } }
}
