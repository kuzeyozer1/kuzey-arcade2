package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.Config;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;

import java.util.*;

/**
 * Keeps the server smooth when there are lots of bots.
 * - Bots with no player within 80 blocks fall asleep (they only stand still and wait).
 * - When a tick takes too long, bots think less often (every 2nd or 4th tick) and structure building slows down or pauses.
 * - Bots never plan a new path every tick (see BotEntity.moveTo).
 * - Only the bots nearest to players think (30 by default, fewer when busy).
 * - Very busy: old dropped items and stuck arrows are cleaned up.
 */
public final class LagStopper {
    private LagStopper() {}

    /** 0 = smooth, 1 = busy, 2 = very busy. */
    public static int level = 0;
    public static double mspt = 0;
    public static int sleeping = 0, awake = 0;
    private static int calmFor = 0;

    public static boolean on() { return Config.I.lagStopper; }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        mspt = server.getAverageNanosPerTick() / 1_000_000.0;
        int want = !on() ? 0 : mspt > 45 ? 2 : mspt > 32 ? 1 : 0;
        if (want >= level) { level = want; calmFor = 0; }
        else if (++calmFor >= 5) { level = want; calmFor = 0; } // calm for 5 seconds before speeding back up
        // only the bots nearest to players may think; busy servers allow fewer
        List<BotEntity> bots = new ArrayList<>(BotManager.all());
        Map<BotEntity, Double> dist = new HashMap<>();
        for (BotEntity b : bots) dist.put(b, nearestPlayerSq(b));
        bots.sort(Comparator.comparingDouble(dist::get));
        int cap = !on() ? Integer.MAX_VALUE : Math.max(4, Config.I.lagMaxAwakeBots / (level == 2 ? 3 : level == 1 ? 2 : 1));
        int s = 0, a = 0, i = 0;
        for (BotEntity b : bots) {
            b.overCap = i++ >= cap && b.mode != BotMode.FOLLOW && b.mode != BotMode.BUILD && b.battle.isEmpty(); // battle bots all keep fighting
            if (b.asleep || b.overCap) s++; else a++;
        }
        sleeping = s; awake = a;
        if (level == 2 && server.getTicks() % 100 == 0) cleanUp(server);
    }

    static double nearestPlayerSq(BotEntity b) {
        double best = Double.MAX_VALUE;
        for (PlayerEntity p : b.getEntityWorld().getPlayers()) if (!p.isSpectator()) best = Math.min(best, p.squaredDistanceTo(b));
        return best;
    }

    /** Very busy: remove old dropped items (over 2 minutes) and arrows stuck in the ground. */
    static void cleanUp(MinecraftServer server) {
        int n = 0;
        for (ServerWorld w : server.getWorlds()) {
            List<Entity> gone = new ArrayList<>();
            for (Entity e : w.iterateEntities()) {
                if (e instanceof ItemEntity it && it.getItemAge() > 2400) gone.add(e);
                else if (e instanceof PersistentProjectileEntity arrow && arrow.age > 200 && arrow.getVelocity().lengthSquared() < 0.001) gone.add(e);
            }
            for (Entity e : gone) { e.discard(); n++; }
        }
        if (n > 0) fun.kuzeyarcade.fracture.FractureSMP.LOG.info("Lag stopper cleaned up {} old items and arrows", n);
    }

    /** Should this bot run its brain this tick? */
    static boolean think(BotEntity b, ServerWorld w) {
        if (!on()) { b.asleep = false; return true; }
        if ((b.age + b.getId()) % 20 == 0) b.asleep = b.mode != BotMode.BUILD && b.mode != BotMode.FOLLOW && !playerNear(b, w, 80);
        if (b.asleep || b.overCap) return false;
        int every = level == 2 ? 4 : level == 1 ? 2 : 1;
        return (b.age + b.getId()) % every == 0;
    }

    static boolean playerNear(BotEntity b, ServerWorld w, double r) {
        for (PlayerEntity p : w.getPlayers()) if (!p.isSpectator() && p.squaredDistanceTo(b) < r * r) return true;
        return false;
    }

    /** How much of each tick (in nanoseconds) structure building may use. */
    public static long pasteBudgetNs() {
        if (!on()) return 20_000_000L;
        return level == 2 ? 0 : level == 1 ? 4_000_000L : 12_000_000L;
    }
}
