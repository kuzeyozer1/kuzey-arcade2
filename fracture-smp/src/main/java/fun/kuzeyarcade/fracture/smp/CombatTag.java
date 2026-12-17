package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Hit a player (or get hit) and you're "in combat": no teleports, and logging out kills you. */
public final class CombatTag {
    private CombatTag() {}
    private static final Map<UUID, Long> UNTIL = new HashMap<>();

    public static void tag(ServerPlayerEntity p) {
        if (!Config.I.combatLogEnabled || p.isCreative()) return;
        boolean was = isTagged(p);
        UNTIL.put(p.getUuid(), System.currentTimeMillis() + Config.I.combatTagSeconds * 1000L);
        if (!was) Msg.bar(p, Text.literal("⚔ You are in combat! Don't log out.").formatted(Formatting.RED, Formatting.BOLD));
    }

    public static boolean isTagged(ServerPlayerEntity p) {
        Long u = UNTIL.get(p.getUuid());
        return u != null && u > System.currentTimeMillis();
    }

    public static int secondsLeft(ServerPlayerEntity p) {
        Long u = UNTIL.get(p.getUuid());
        return u == null ? 0 : (int) Math.max(0, (u - System.currentTimeMillis() + 999) / 1000);
    }

    public static void clear(ServerPlayerEntity p) { UNTIL.remove(p.getUuid()); }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Long u = UNTIL.get(p.getUuid());
            if (u == null) continue;
            int left = secondsLeft(p);
            if (left <= 0) { UNTIL.remove(p.getUuid()); Msg.bar(p, Text.literal("✔ You are out of combat").formatted(Formatting.GREEN)); }
            else Msg.bar(p, Text.literal("⚔ In combat: " + left + "s").formatted(Formatting.RED));
        }
    }

    /** Called when someone leaves. Combat loggers die and drop their stuff. */
    public static void onLeave(ServerPlayerEntity p) {
        if (!isTagged(p)) return;
        UNTIL.remove(p.getUuid());
        p.damage(p.getEntityWorld(), p.getDamageSources().genericKill(), Float.MAX_VALUE);
        p.getEntityWorld().getServer().getPlayerManager().broadcast(Msg.bad(p.getName().getString() + " logged out in combat and died!"), false);
    }
}
