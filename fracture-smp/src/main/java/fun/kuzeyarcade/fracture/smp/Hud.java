package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.stat.Stats;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Once a second: the little HUD panel (coins, hearts, powers) + walking / golden apple quest tracking. */
public final class Hud {
    private Hud() {}
    static final Map<UUID, Vec3d> lastPos = new HashMap<>();
    static final Map<UUID, Integer> lastGapples = new HashMap<>();

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Profile pr = Data.I.profile(p);
            // walking
            Vec3d now = p.getEntityPos(), before = lastPos.put(p.getUuid(), now);
            if (before != null && !p.isSpectator()) {
                double d = Math.sqrt(now.subtract(before).horizontalLengthSquared());
                if (d < 30) { pr.walked += d; if ((int) (pr.walked) / 10 != (int) (pr.walked - d) / 10) Economy.progress(p, "walk", 10); }
            }
            // golden apples eaten (vanilla statistic)
            int g = p.getStatHandler().getStat(Stats.USED.getOrCreateStat(Items.GOLDEN_APPLE)) + p.getStatHandler().getStat(Stats.USED.getOrCreateStat(Items.ENCHANTED_GOLDEN_APPLE));
            Integer gb = lastGapples.put(p.getUuid(), g);
            if (gb != null && g > gb) Economy.progress(p, "gapple", g - gb);

            if (!ServerPlayNetworking.canSend(p, Net.HudS2C.ID)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            if (Config.I.coinsEnabled) m.put("coins", pr.coins);
            if (Modes.on(Modes.Mode.LIFESTEAL)) m.put("hearts", pr.hearts);
            if (Modes.on(Modes.Mode.LAST_LIFE)) m.put("lives", pr.lives);
            if (pr.streak >= 2) m.put("streak", pr.streak);
            Long bounty = Data.I.bounties.get(p.getUuidAsString());
            if (bounty != null && bounty > 0) m.put("bounty", bounty);
            if (Modes.on(Modes.Mode.BOUNTY_HUNTERS) && !pr.bountyTarget.isEmpty()) {
                ServerPlayerEntity t = server.getPlayerManager().getPlayer(UUID.fromString(pr.bountyTarget));
                if (t != null) m.put("target", t.getName().getString());
            }
            if (pr.eliminated) m.put("out", true);
            Map<String, Object> pw = Powers.hud(p);
            if (pw != null) m.put("power", pw);
            ServerPlayNetworking.send(p, new Net.HudS2C(Config.gson().toJson(m)));
        }
    }
}
