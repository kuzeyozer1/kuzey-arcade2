package fun.kuzeyarcade.fracturepaper;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;

import java.util.Random;

/** Orbital Core: a ring of TNT falls from the sky where you look. */
public final class Orbital {
    private Orbital() {}

    public static boolean strike(Player p) {
        Block b = p.getTargetBlockExact(120, FluidCollisionMode.NEVER);
        if (b == null) { T.bar(p, "<red>Look at a block (up to 120 away)."); return false; }
        Location c = b.getLocation().add(0.5, 1, 0.5);
        Claims.Claim cl = Claims.at(c);
        if (cl != null && !Claims.allowed(p, c)) { T.bar(p, "<red>That's " + cl.ownerName + "'s land."); return false; }
        if (Claims.nearSpawn(c) && !p.isOp()) { T.bar(p, "<red>Spawn is protected."); return false; }
        World w = c.getWorld();
        Random r = new Random();
        w.playSound(c, Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 4f, 0.6f);
        T.all("<gold>☄ " + p.getName() + " called an orbital strike!");
        // a beam of light first, then the TNT
        for (int i = 0; i < 40; i++) w.spawnParticle(Particle.END_ROD, c.clone().add(0, i, 0), 2, 0.1, 0.1, 0.1, 0);
        Bukkit.getScheduler().runTaskLater(FracturePlugin.get(), () -> {
            int[] rings = {1, 8, 14, 20};
            for (int ring = 0; ring < rings.length; ring++) {
                for (int i = 0; i < rings[ring]; i++) {
                    double a = i * Math.PI * 2 / rings[ring] + ring * 0.3;
                    double rad = ring * 2.6;
                    Location at = c.clone().add(Math.cos(a) * rad, 30 + r.nextInt(6), Math.sin(a) * rad);
                    w.spawn(at, TNTPrimed.class, t -> { t.setFuseTicks(52 + r.nextInt(14)); t.setSource(p); });
                }
            }
            w.playSound(c, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 4f, 0.8f);
        }, 30);
        Economy.progress(p, "strike", 1);
        return true;
    }
}
