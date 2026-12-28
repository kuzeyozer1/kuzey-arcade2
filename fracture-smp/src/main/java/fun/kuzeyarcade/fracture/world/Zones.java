package fun.kuzeyarcade.fracture.world;

import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;

/**
 * Splits the Far Lands and the Underworld into big areas ("zones"), each with its own land shape and biome.
 * The land shape (density) and the biome both ask this class, so they always agree.
 * The world is cut into cells (like a honeycomb); each cell gets one zone from its number.
 */
public final class Zones {
    private Zones() {}

    // ---------- Far Lands ----------
    public enum Far { NORMAL, FOREST, GLITCH, FLOWERY_PLAINS, RED_PLAINS, SPIKES, WAVY_LANDS, CHERRY, GRASS_HILLS, MIDNIGHT_FOREST,
        RAINBOW_FOREST, FABRIC, SKYSCRAPERS, RAVAGER_DESERT, GRAVEL_LANDS, SAND_HILLS, SAND, GRASS_CHUNKS, CHUNKLANDS, REPEATING,
        FLOATING, DECAY, GRID, VOID, NEGATIVE }
    /**
     * Like the real Far Lands, the land breaks more the further you go (+Z): after the signature walls come
     * these bands, one after the other, ending in the Voidlands. Behind you (-Z) are the Negative Far Lands.
     */
    public static final Far[] BANDS = { Far.FLOWERY_PLAINS, Far.RED_PLAINS, Far.SPIKES, Far.WAVY_LANDS, Far.CHERRY, Far.GRASS_HILLS,
        Far.MIDNIGHT_FOREST, Far.RAINBOW_FOREST, Far.FABRIC, Far.SKYSCRAPERS, Far.RAVAGER_DESERT, Far.GRAVEL_LANDS, Far.SAND_HILLS,
        Far.SAND, Far.GRASS_CHUNKS, Far.CHUNKLANDS, Far.REPEATING, Far.FLOATING, Far.DECAY, Far.GRID };
    public static final int BAND_START = 450, BAND = 350;
    static final SimplexNoiseSampler PATCH = new SimplexNoiseSampler(new CheckedRandom(5_150_515L));

    /** Middle of a band (for builds that belong to one band). */
    public static int bandZ(Far f) {
        for (int i = 0; i < BANDS.length; i++) if (BANDS[i] == f) return BAND_START + BAND * i + BAND / 2;
        return 0;
    }

    /** The land shape at x, z. */
    public static Far farShape(double x, double z) {
        double zz = z + 70 * PATCH.sample(x / 260.0, 3.0); // wavy borders between bands
        if (zz < -600) return Far.NEGATIVE;
        if (zz < BAND_START) return Far.NORMAL;
        int i = (int) ((zz - BAND_START) / BAND);
        return i < BANDS.length ? BANDS[i] : Far.VOID;
    }

    /** The biome at x, z (the signature walls have forest and glitch patches). */
    public static Far farBiome(double x, double z) {
        Far s = farShape(x, z);
        if (s != Far.NORMAL) return s;
        double p = PATCH.sample(x / 220.0, z / 220.0);
        if (p > 0.35) return Far.FOREST;
        if (p < -0.45) return Far.GLITCH;
        return Far.NORMAL;
    }

    // ---------- Underworld ----------
    public enum Under { HALL_OF_STATUES, PATHS, SOUL_SAND_VALLEY, FLOWER_PATH, CRYSTAL_WASTELANDS, SNOWY_FOREST, FIRE_WASTELANDS, FIRE_LAKE, ASTRAL, MAZE, BLANK_FOREST, BARREN_WASTELANDS, CRIMSON, DRIPSTONE, DEEP,
        HAND_FOREST, SKULL_WASTES, WITHER_ROSE_FOREST }

    /** The Underworld area at x, z. The middle (where the Soul Keepers live) is always The Paths. */
    public static Under under(double x, double z) {
        if (Math.abs(x) <= 9 && z >= 36 && z <= 128) return Under.HALL_OF_STATUES; // the sky changes colour as you walk past the statues
        if (x * x + z * z < MIDDLE * MIDDLE) return Under.PATHS;   // the Soul Keepers' lands: keep, Portal Hub, Ritual Castle, Respite
        if (x < ASTRAL_EDGE + 60 * PATCH.sample(z / 300.0, 7.0)) return Under.ASTRAL; // the western edge breaks into the void
        return RANDOM_UNDER[(int) Long.remainderUnsigned(cell(x, z, 360, 0x0DEE_9C0DL), RANDOM_UNDER.length)];
    }
    public static final int MIDDLE = 340, ASTRAL_EDGE = -1500;
    private static final Under[] RANDOM_UNDER = {
            Under.SOUL_SAND_VALLEY, Under.SOUL_SAND_VALLEY, Under.DEEP, Under.FLOWER_PATH, Under.CRYSTAL_WASTELANDS,
            Under.SNOWY_FOREST, Under.SNOWY_FOREST, Under.FIRE_WASTELANDS, Under.FIRE_LAKE, Under.FIRE_LAKE, Under.MAZE,
            Under.BLANK_FOREST, Under.BARREN_WASTELANDS, Under.CRIMSON, Under.DRIPSTONE, Under.PATHS,
            Under.HAND_FOREST, Under.SKULL_WASTES, Under.WITHER_ROSE_FOREST, Under.SOUL_SAND_VALLEY };
    /** The fire region has red crystals instead of green ones. */
    public static boolean fire(Under u) { return u == Under.FIRE_LAKE || u == Under.FIRE_WASTELANDS; }

    // ---------- cells ----------
    /** Number of the nearest cell point (each cell has one point, moved a bit at random). */
    static long cell(double x, double z, int size, long seed) {
        int cx = (int) Math.floor(x / size), cz = (int) Math.floor(z / size);
        double best = Double.MAX_VALUE; long id = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long h = hash(cx + dx, cz + dz, seed);
            double px = (cx + dx + 0.15 + 0.7 * ((h & 0xFFFF) / 65535.0)) * size;
            double pz = (cz + dz + 0.15 + 0.7 * (((h >>> 16) & 0xFFFF) / 65535.0)) * size;
            double d = (px - x) * (px - x) + (pz - z) * (pz - z);
            if (d < best) { best = d; id = h >>> 32; }
        }
        return id;
    }

    static long hash(long a, long b, long seed) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33; h *= 0xC4CEB9FE1A85EC53L; h ^= h >>> 33;
        return h;
    }
}
