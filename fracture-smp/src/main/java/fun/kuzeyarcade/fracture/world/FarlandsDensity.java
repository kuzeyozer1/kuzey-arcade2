package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.dynamic.CodecHolder;
import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.world.gen.densityfunction.DensityFunction;

/**
 * The shape of the Far Lands. Above 0 = solid, below 0 = air (or water under sea level).
 * Each area from {@link Zones} has its own shape:
 * Normal (giant walls, slits and tunnels), Negative (the walls hang upside down), Floating (layers of
 * islands), Spikes, Repeating (the same piece of land again and again), Cherry, Grass Hills, Sand Hills,
 * Sand, Grass Chunks (every chunk its own height), Chunklands (chunks floating in the air), Decay (land
 * full of holes), Grid (a giant lattice) and Void (nothing).
 */
public final class FarlandsDensity implements DensityFunction.Base {
    public static final FarlandsDensity INSTANCE = new FarlandsDensity();
    public static final MapCodec<FarlandsDensity> CODEC = MapCodec.unit(INSTANCE);
    static final CodecHolder<FarlandsDensity> HOLDER = CodecHolder.of(CODEC);

    // fixed seeds: every Fracture world has the same Far Lands (like the real ones are always at the same place)
    static final SimplexNoiseSampler WALL = new SimplexNoiseSampler(new CheckedRandom(9_301_337L));
    static final SimplexNoiseSampler SLIT = new SimplexNoiseSampler(new CheckedRandom(12_550_821L));
    static final SimplexNoiseSampler REGION = new SimplexNoiseSampler(new CheckedRandom(30_000_000L));
    static final SimplexNoiseSampler VALLEY = new SimplexNoiseSampler(new CheckedRandom(4_400_000L));
    static final SimplexNoiseSampler TUNNEL = new SimplexNoiseSampler(new CheckedRandom(77_777L));
    static final SimplexNoiseSampler HILL = new SimplexNoiseSampler(new CheckedRandom(12_630_000L));
    static final SimplexNoiseSampler SPIKE = new SimplexNoiseSampler(new CheckedRandom(12_575_000L));
    static final SimplexNoiseSampler ISLE = new SimplexNoiseSampler(new CheckedRandom(12_570_000L));
    static final SimplexNoiseSampler HOLE = new SimplexNoiseSampler(new CheckedRandom(12_800_000L));

    private FarlandsDensity() {}

    @Override public double sample(NoisePos pos) {
        double x = pos.blockX(), y = pos.blockY(), z = pos.blockZ();
        return switch (Zones.farShape(x, z)) {
            case NORMAL, FOREST, GLITCH -> walls(x, y, z);
            case NEGATIVE -> negative(x, y, z);
            case FLOWERY_PLAINS -> hills(x, y, z, 72, 6, 120);
            case RED_PLAINS -> hills(x, y, z, 70, 8, 80);
            case SPIKES -> spikes(x, y, z);
            case WAVY_LANDS -> wavy(x, y, z);
            case CHERRY -> hills(x, y, z, 70, 10, 90);
            case GRASS_HILLS -> hills(x, y, z, 82, 34, 130);
            case MIDNIGHT_FOREST, RAINBOW_FOREST -> hills(x, y, z, 72, 12, 100);
            case FABRIC -> fabric(x, y, z);
            case SKYSCRAPERS -> skyscrapers(x, y, z);
            case RAVAGER_DESERT -> hills(x, y, z, 66, 3, 70);
            case GRAVEL_LANDS -> hills(x, y, z, 74, 14, 90);
            case SAND_HILLS -> hills(x, y, z, 78, 28, 100);
            case SAND -> hills(x, y, z, 66, 4, 60);
            case GRASS_CHUNKS -> grassChunks(x, y, z);
            case CHUNKLANDS -> chunklands(x, y, z);
            case REPEATING -> walls(Math.floorMod((long) x, REPEAT) + 40000, y, Math.floorMod((long) z, REPEAT) + 40000);
            case FLOATING -> floating(x, y, z);
            case DECAY -> walls(x, y, z) - (HOLE.sample(x / 9.0, y / 7.0, z / 9.0) > 0.25 ? 1.4 : 0);
            case GRID -> grid(x, y, z);
            case VOID -> -1;
        };
    }

    /** The normal Far Lands: giant walls of land up to the sky, cut by thin flat slits and long tunnels. */
    static double walls(double x, double y, double z) {
        // which way do the walls run here? (blend near the border between regions = corner Far Lands)
        double r = REGION.sample(x / 900.0, z / 900.0);
        double k = Math.max(0, Math.min(1, r * 3 + 0.5));
        double a = x * k + z * (1 - k), b = z * k + x * (1 - k);
        double wall = WALL.sample(a / 21.0, y / 70.0, b / 400.0) + 0.5 * WALL.sample(a / 7.0, y / 26.0, b / 180.0);
        double slit = SLIT.sample(a / 11.0, y / 3.2, b / 120.0);
        double tun = Math.abs(TUNNEL.sample(a / 60.0, y / 9.0, b / 30.0));
        double d = 0.85 * wall + 0.55 * slit + 0.15;
        if (tun < 0.08) d -= 1.2 * (0.08 - tun) / 0.08;
        // valleys between the walls, so there is room to walk and build
        double v = VALLEY.sample(x / 260.0, z / 260.0);
        if (v > 0.05) d -= (v - 0.05) * 4.5 * clamp((y - 70) / 25.0);
        if (y < 20) d += (20 - y) * 0.12;
        if (y > 200) d -= (y - 200) / 45.0;
        return d;
    }

    /** The Repeating Far Lands: the same piece of land (and the same builds) every REPEAT blocks. */
    public static final int REPEAT = 48;

    /** The Wavy Lands: stacked, crossing sine waves of grass. */
    static double wavy(double x, double y, double z) {
        double h = 74 + 10 * Math.sin(x / 13.0) + 10 * Math.sin(z / 17.0) + 6 * Math.sin((x + z) / 9.0);
        double top = 120 + 12 * Math.sin(x / 19.0 + 1) + 12 * Math.sin(z / 11.0);
        // a second, upper wave layer with a gap under it
        if (y > top - 8 && y < top) return Math.min(y - (top - 8), top - y) / 3.0;
        return (h - y) / 5.0;
    }

    /** The Fabric: woven strands of land, like threads. */
    static double fabric(double x, double y, double z) {
        if (y < 50) return (50 - y) / 6.0;
        if (y > 200) return -1;
        boolean warp = Math.floorMod((long) (x + 4 * Math.sin(y / 9.0)), 12) < 4;
        boolean weft = Math.floorMod((long) (z + 4 * Math.sin(y / 9.0 + 2)), 12) < 4;
        boolean layer = Math.floorMod((long) y, 24) < 8;
        return (warp && layer) || (weft && !layer && Math.floorMod((long) y, 24) < 16) ? 1 : -1;
    }

    /** The Skyscraper Lands: towers of stone at random heights, one per 16x16 lot. */
    static double skyscrapers(double x, double y, double z) {
        long h = Zones.hash(Math.floorDiv((long) x, 16), Math.floorDiv((long) z, 16), 12_600_000L);
        int lx = (int) Math.floorMod((long) x, 16), lz = (int) Math.floorMod((long) z, 16);
        double ground = 66;
        if (lx >= 3 && lx <= 12 && lz >= 3 && lz <= 12 && Long.remainderUnsigned(h, 4) != 0) ground = 90 + Long.remainderUnsigned(h >>> 8, 150);
        return (ground - y) / 4.0;
    }

    /** Upside-down Far Lands: the walls hang from the sky, with a flat sea floor under them. */
    static double negative(double x, double y, double z) {
        double d = walls(x, 290 - y, z) - 0.25;
        if (y < 58) d = Math.max(d, (58 - y) / 6.0);
        return d;
    }

    /** Layers of floating islands over the sea. */
    static double floating(double x, double y, double z) {
        double n = ISLE.sample(x / 46.0, y / 18.0, z / 46.0) + 0.4 * ISLE.sample(x / 14.0, y / 8.0, z / 14.0);
        double band = Math.max(bump(y, 95, 14), Math.max(bump(y, 145, 12), bump(y, 195, 10)));
        return n + band - 0.75; // nothing under the islands: a misty void
    }

    /** Tall thin spikes of stone. */
    static double spikes(double x, double y, double z) {
        double s = 1 - Math.abs(SPIKE.sample(x / 26.0, z / 26.0));
        double h = 62 + Math.pow(s, 9) * 210 + 6 * HILL.sample(x / 60.0, z / 60.0);
        return (h - y) / 6.0;
    }

    /** Smooth hills: base height, how tall, how wide. */
    static double hills(double x, double y, double z, double base, double amp, double width) {
        double h = base + amp * (HILL.sample(x / width, z / width) + 0.35 * HILL.sample(x / (width / 3), z / (width / 3)));
        return (h - y) / 8.0;
    }

    /** Every chunk is a flat block of land at its own height. */
    static double grassChunks(double x, double y, double z) {
        long h = Zones.hash(Math.floorDiv((long) x, 16), Math.floorDiv((long) z, 16), 12_645_000L);
        double top = 60 + Long.remainderUnsigned(h, 40);
        return (top - y) / 4.0;
    }

    /** Chunks of land floating in the air at different heights, over a low sea. */
    static double chunklands(double x, double y, double z) {
        long h = Zones.hash(Math.floorDiv((long) x, 16), Math.floorDiv((long) z, 16), 12_650_000L);
        if (y < 40) return (40 - y) / 6.0;
        if (Long.remainderUnsigned(h, 3) == 0) return -1; // empty chunk
        double bottom = 70 + Long.remainderUnsigned(h >>> 8, 110), top = bottom + 8 + Long.remainderUnsigned(h >>> 20, 20);
        return Math.min(y - bottom, top - y) / 4.0;
    }

    /** A giant lattice of beams, with a sea far below. */
    static double grid(double x, double y, double z) {
        if (y < 30) return (30 - y) / 6.0;
        if (y > 250) return -1;
        boolean bx = Math.floorMod((long) x, 32) < 4, by = Math.floorMod((long) y, 32) < 8, bz = Math.floorMod((long) z, 32) < 4;
        return (bx && by) || (by && bz) || (bx && bz) ? 1 : -1;
    }

    static double bump(double y, double c, double w) { return Math.max(0, 1 - Math.abs(y - c) / w); }
    static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    @Override public double minValue() { return -6; }
    @Override public double maxValue() { return 50; }
    @Override public CodecHolder<? extends DensityFunction> getCodecHolder() { return HOLDER; }
}
