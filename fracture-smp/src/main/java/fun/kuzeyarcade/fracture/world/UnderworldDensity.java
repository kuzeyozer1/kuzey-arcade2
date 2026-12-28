package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.dynamic.CodecHolder;
import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.world.gen.densityfunction.DensityFunction;

/**
 * The shape of the Underworld (0..256). Most areas are giant flat halls with a floor and a roof, so the
 * builds, paths and the maze have room; the crimson, dripstone and deep areas are twisty caves.
 * Lava fills everything below y 28, so low floors (Fire Lake) become lava lakes.
 */
public final class UnderworldDensity implements DensityFunction.Base {
    public static final UnderworldDensity INSTANCE = new UnderworldDensity();
    public static final MapCodec<UnderworldDensity> CODEC = MapCodec.unit(INSTANCE);
    static final CodecHolder<UnderworldDensity> HOLDER = CodecHolder.of(CODEC);

    static final SimplexNoiseSampler CAVE = new SimplexNoiseSampler(new CheckedRandom(66_600_666L));
    static final SimplexNoiseSampler FLOOR = new SimplexNoiseSampler(new CheckedRandom(28_000_001L));
    static final SimplexNoiseSampler ROOF = new SimplexNoiseSampler(new CheckedRandom(28_000_002L));
    static final SimplexNoiseSampler CHASM = new SimplexNoiseSampler(new CheckedRandom(28_000_004L));
    static final SimplexNoiseSampler PILLAR = new SimplexNoiseSampler(new CheckedRandom(28_000_003L));

    private UnderworldDensity() {}

    @Override public double sample(NoisePos pos) {
        double x = pos.blockX(), y = pos.blockY(), z = pos.blockZ();
        return switch (Zones.under(x, z)) {
            case SOUL_SAND_VALLEY -> chasm(x, y, z, hall(x, y, z, 58, 8, 76, true));
            case CRIMSON -> caves(x, y, z, 0.3);
            case DRIPSTONE -> caves(x, y, z, 0.2);
            case DEEP -> chasm(x, y, z, hall(x, y, z, 46, 10, 90, true));
            case PATHS, HALL_OF_STATUES -> hall(x, y, z, 60, 3, 70, !(x * x + z * z < 300 * 300));
            case HAND_FOREST -> hall(x, y, z, 58, 5, 100, false);
            case SKULL_WASTES -> hall(x, y, z, 54, 9, 90, false);
            case WITHER_ROSE_FOREST -> hall(x, y, z, 56, 3, 64, true);
            case FLOWER_PATH -> hall(x, y, z, 60, 4, 62, true);
            case MAZE -> hall(x, y, z, 60, 0, 40, false);
            case CRYSTAL_WASTELANDS -> hall(x, y, z, 56, 8, 82, true);
            case SNOWY_FOREST -> hall(x, y, z, 62, 5, 90, true);
            case FIRE_WASTELANDS -> hall(x, y, z, 48, 6, 72, true);
            case FIRE_LAKE -> hall(x, y, z, 20, 6, 110, false);
            case ASTRAL -> astral(x, y, z);
            case BLANK_FOREST -> hall(x, y, z, 60, 4, 80, true);
            case BARREN_WASTELANDS -> hall(x, y, z, 52, 10, 72, true);
        };
    }

    /** Deep chasms: long cracks down to the lava. */
    static double chasm(double x, double y, double z, double d) {
        double c = Math.abs(CHASM.sample(x / 170.0, z / 170.0));
        if (c < 0.035 && y > 6) return Math.min(d, -(0.035 - c) * 30);
        return d;
    }

    /** The Astral: the land breaks into floating islands over the void, under an open dark sky. */
    static double astral(double x, double y, double z) {
        double n = CAVE.sample(x / 38.0, y / 14.0, z / 38.0) + 0.35 * CAVE.sample(x / 12.0, y / 6.0, z / 12.0);
        double band = Math.max(FarlandsDensity.bump(y, 70, 16), FarlandsDensity.bump(y, 120, 12));
        // further west = smaller, fewer islands
        double fade = Math.max(0, Math.min(0.5, (Zones.ASTRAL_EDGE - x) / 3000.0));
        return n + band - 0.8 - fade;
    }

    /** Twisty caves like the Nether's (more open = bigger caves). */
    static double caves(double x, double y, double z, double open) {
        double n = CAVE.sample(x / 80.0, y / 40.0, z / 80.0) + 0.5 * CAVE.sample(x / 28.0, y / 16.0, z / 28.0);
        double d = n + 0.2 - open;
        if (y < 28) d += (28 - y) * 0.12;
        if (y > 190) d += (y - 190) * 0.06;
        return d;
    }

    /** A big hall: a floor around floorY (+- bumps), a roof about `height` higher, and some pillars. */
    static double hall(double x, double y, double z, double floorY, double bumps, double height, boolean pillars) {
        double floor = floorY + bumps * FLOOR.sample(x / 70.0, z / 70.0);
        double roof = floor + height + 14 * ROOF.sample(x / 50.0, z / 50.0) - 8 * Math.abs(ROOF.sample(x / 9.0, z / 9.0));
        if (pillars && PILLAR.sample(x / 24.0, z / 24.0) > 0.82) return 1; // stone pillars from floor to roof
        if (y < floor) return (floor - y) / 6.0;
        if (y > roof) return (y - roof) / 6.0;
        return -Math.min(y - floor, roof - y) / 6.0;
    }

    @Override public double minValue() { return -40; }
    @Override public double maxValue() { return 40; }
    @Override public CodecHolder<? extends DensityFunction> getCodecHolder() { return HOLDER; }
}
