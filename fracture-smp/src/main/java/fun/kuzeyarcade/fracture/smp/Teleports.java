package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Homes, /spawn, /back and /tpa, with a short "don't move" warm-up and combat-tag checks. */
public final class Teleports {
    private Teleports() {}

    record Pending(ServerPlayerEntity p, Data.Loc to, String label, Vec3d start, int ticksLeft) {}
    record Request(UUID from, UUID to, boolean here, long at) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final List<Request> REQUESTS = new ArrayList<>();

    /** Start a teleport. Ops are instant. Returns an error or null. */
    public static String go(ServerPlayerEntity p, Data.Loc to, String label) {
        if (CombatTag.isTagged(p)) return "You can't teleport while in combat (" + CombatTag.secondsLeft(p) + "s).";
        int delay = Msg.isOp(p) ? 0 : Config.I.teleportDelaySeconds * 20;
        if (delay <= 0) { now(p, to, label); return null; }
        PENDING.put(p.getUuid(), new Pending(p, to, label, p.getEntityPos(), delay));
        Msg.bar(p, Text.literal("Teleporting to " + label + " in " + Config.I.teleportDelaySeconds + "s, don't move...").formatted(Formatting.AQUA));
        return null;
    }

    public static void now(ServerPlayerEntity p, Data.Loc to, String label) {
        Data.I.backs.put(p.getUuidAsString(), Data.Loc.of(p));
        ServerWorld w = to.world(p.getEntityWorld().getServer());
        p.getEntityWorld().spawnParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.8, 0.4, 0.5);
        p.teleport(w, to.x, to.y, to.z, Set.of(), to.yaw, to.pitch, false);
        p.fallDistance = 0;
        w.playSound(null, to.x, to.y, to.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1.2f);
        Msg.bar(p, Text.literal("✔ Teleported to " + label).formatted(Formatting.GREEN));
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Pending pd = e.getValue();
            ServerPlayerEntity p = pd.p;
            if (p.isRemoved() || !p.isAlive()) { it.remove(); continue; }
            if (p.getEntityPos().squaredDistanceTo(pd.start) > 0.6 || CombatTag.isTagged(p)) {
                Msg.bar(p, Text.literal("✖ Teleport cancelled (you moved or got hit)").formatted(Formatting.RED));
                it.remove(); continue;
            }
            int left = pd.ticksLeft - 1;
            if (left <= 0) { it.remove(); now(p, pd.to, pd.label); continue; }
            if (left % 20 == 0) Msg.bar(p, Text.literal("Teleporting in " + left / 20 + "...").formatted(Formatting.AQUA));
            e.setValue(new Pending(p, pd.to, pd.label, pd.start, left));
        }
        long now = System.currentTimeMillis();
        REQUESTS.removeIf(r -> now - r.at > 60_000);
    }

    // ---- tpa
    public static String request(ServerPlayerEntity from, ServerPlayerEntity to, boolean here) {
        if (!Config.I.tpaEnabled) return "/tpa is turned off.";
        if (from == to) return "You can't teleport to yourself.";
        REQUESTS.removeIf(r -> r.from.equals(from.getUuid()) && r.to.equals(to.getUuid()));
        REQUESTS.add(new Request(from.getUuid(), to.getUuid(), here, System.currentTimeMillis()));
        Msg.toast(to, here ? "✉ Teleport here?" : "✉ Teleport request", from.getName().getString() + (here ? " wants you to come to them" : " wants to come to you") + ". /tpaccept or /tpdeny", "minecraft:ender_pearl");
        to.sendMessage(Msg.info(from.getName().getString() + (here ? " asked you to teleport to them." : " wants to teleport to you.") + " Type /tpaccept or /tpdeny (60s)."), false);
        return null;
    }

    public static String answer(ServerPlayerEntity target, boolean accept) {
        Request r = null;
        for (int i = REQUESTS.size() - 1; i >= 0; i--) if (REQUESTS.get(i).to.equals(target.getUuid())) { r = REQUESTS.remove(i); break; }
        if (r == null) return "No teleport requests.";
        ServerPlayerEntity from = target.getEntityWorld().getServer().getPlayerManager().getPlayer(r.from);
        if (from == null) return "That player left.";
        if (!accept) { from.sendMessage(Msg.bad(target.getName().getString() + " said no."), false); return null; }
        if (r.here) go(target, Data.Loc.of(from), from.getName().getString());
        else go(from, Data.Loc.of(target), target.getName().getString());
        return null;
    }

    public static int requestsFor(UUID to) {
        int n = 0;
        for (Request r : REQUESTS) if (r.to.equals(to)) n++;
        return n;
    }
}
