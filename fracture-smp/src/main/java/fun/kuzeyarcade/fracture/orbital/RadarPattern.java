package fun.kuzeyarcade.fracture.orbital;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** The radar formations. Each returns flat x/z offsets around the target. */
public enum RadarPattern {
    EVEN, RINGS, DOUBLE_RINGS, ORIGINAL, FLOWER;

    public static RadarPattern parse(String s) {
        for (RadarPattern p : values()) if (p.name().equalsIgnoreCase(s)) return p;
        return null;
    }

    public List<Vec3d> points(int radius, int max) {
        List<Vec3d> out = new ArrayList<>();
        radius = Math.max(4, Math.min(40, radius));
        switch (this) {
            case EVEN -> {
                int step = 4;
                for (int x = -radius; x <= radius; x += step)
                    for (int z = -radius; z <= radius; z += step)
                        if (x * x + z * z <= radius * radius) out.add(new Vec3d(x, 0, z));
            }
            case RINGS -> {
                out.add(Vec3d.ZERO);
                for (int r = 4; r <= radius; r += 4) ring(out, r, 3.0, 0);
            }
            case DOUBLE_RINGS -> {
                out.add(Vec3d.ZERO);
                for (int r = 5; r <= radius; r += 6) { ring(out, r, 3.0, 0); ring(out, r + 1.6, 3.0, 0.5); }
            }
            case ORIGINAL -> {
                // golden-angle spiral: the classic "everything gets hit" shot
                double golden = Math.PI * (3 - Math.sqrt(5));
                int n = Math.max(12, (int) (radius * radius / 5.0));
                for (int i = 0; i < n; i++) {
                    double r = radius * Math.sqrt((i + 0.5) / n), a = i * golden;
                    out.add(new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
            }
            case FLOWER -> {
                out.add(Vec3d.ZERO);
                int petals = 5;
                for (double a = 0; a < Math.PI * 2; a += Math.PI / 60) {
                    double r = radius * Math.abs(Math.cos(petals / 2.0 * a));
                    if (r < 2) continue;
                    out.add(new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
                ring(out, 3, 2.5, 0);
            }
        }
        return thin(out, max);
    }

    private static void ring(List<Vec3d> out, double r, double spacing, double phase) {
        int n = Math.max(6, (int) Math.round(2 * Math.PI * r / spacing));
        for (int i = 0; i < n; i++) {
            double a = (i + phase) * 2 * Math.PI / n;
            out.add(new Vec3d(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
    }

    /** Keep the shape but never go over the TNT cap. */
    static List<Vec3d> thin(List<Vec3d> pts, int max) {
        if (pts.size() <= max) return pts;
        List<Vec3d> out = new ArrayList<>(max);
        double step = pts.size() / (double) max;
        for (int i = 0; i < max; i++) out.add(pts.get((int) (i * step)));
        return out;
    }
}
