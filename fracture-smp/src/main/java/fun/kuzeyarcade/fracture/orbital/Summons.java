package fun.kuzeyarcade.fracture.orbital;

import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Things summoned by cannons (mobs, guards, stalkers, pearls) vanish after their time is up. */
public final class Summons {
    private Summons() {}
    private record Entry(Entity e, long until) {}
    private static final List<Entry> LIST = new ArrayList<>();
    private static long now = 0;

    public static void track(Entity e, int ticks) { LIST.add(new Entry(e, now + ticks)); }

    public static void tick() {
        now++;
        Iterator<Entry> it = LIST.iterator();
        while (it.hasNext()) {
            Entry en = it.next();
            if (en.e.isRemoved()) { it.remove(); continue; }
            if (now >= en.until) {
                if (en.e.getEntityWorld() instanceof ServerWorld w)
                    w.spawnParticles(ParticleTypes.POOF, en.e.getX(), en.e.getY() + 1, en.e.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                en.e.discard();
                it.remove();
            }
        }
    }
}
