package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.dynamic.CodecHolder;
import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.world.gen.densityfunction.DensityFunction;

/**
 * The shape of the Far Lands: giant walls of land that go up to the sky, cut by thin flat slits and
 * long tunnels, like the place where Minecraft's world generator "breaks". Above 0 = solid, below 0 = air
 * (or water under sea level, which floods the low tunnels).
 *
 * The walls run in long straight lines. In some regions they run north-south, in others east-west,
 * so where two regions meet you get the "corner" Far Lands: towers and floating stacks.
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

    private FarlandsDensity() {}

    @Override public double sample(NoisePos pos) {
        double x = pos.blockX(), y = pos.blockY(), z = pos.blockZ();
        // which way do the walls run here? (blend near the border between regions = corner Far Lands)
        double r = REGION.sample(x / 900.0, z / 900.0);
        double k = Math.max(0, Math.min(1, r * 3 + 0.5));
        double a = x * k + z * (1 - k), b = z * k + x * (1 - k);

        // the walls: change fast across them, slowly along them
        double wall = WALL.sample(a / 21.0, y / 70.0, b / 400.0)
                + 0.5 * WALL.sample(a / 7.0, y / 26.0, b / 180.0);
        // the flat slits: thin in height, long along the wall
        double slit = SLIT.sample(a / 11.0, y / 3.2, b / 120.0);
        // long tunnels through the walls
        double tun = Math.abs(TUNNEL.sample(a / 60.0, y / 9.0, b / 30.0));

        double d = 0.85 * wall + 0.55 * slit + 0.15;
        if (tun < 0.08) d -= 1.2 * (0.08 - tun) / 0.08;

        // valleys between the walls, so there is room to walk and build
        double v = VALLEY.sample(x / 260.0, z / 260.0);
        if (v > 0.05) d -= (v - 0.05) * 4.5 * Math.max(0, Math.min(1, (y - 70) / 25.0));

        // ground under everything, walls up to about y 250, nothing above
        if (y < 20) d += (20 - y) * 0.12;
        if (y > 200) d -= (y - 200) / 45.0;
        return d;
    }

    @Override public double minValue() { return -6; }
    @Override public double maxValue() { return 12; }
    @Override public CodecHolder<? extends DensityFunction> getCodecHolder() { return HOLDER; }
}
