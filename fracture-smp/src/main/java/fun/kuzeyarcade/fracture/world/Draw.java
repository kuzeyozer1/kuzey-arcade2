package fun.kuzeyarcade.fracture.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RedstoneLampBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;

/** Small drawing kit for building with blocks (boxes, balls, lamps...). Works while the world generates too. */
final class Draw {
    final WorldAccess w;
    final BlockPos.Mutable m = new BlockPos.Mutable();

    Draw(WorldAccess w) { this.w = w; }

    static BlockState s(Block b) { return b.getDefaultState(); }

    void set(int x, int y, int z, BlockState s) { w.setBlockState(m.set(x, y, z), s, Block.NOTIFY_LISTENERS); }
    /** No shape updates: for portal blocks, which break if their neighbours change. */
    void raw(int x, int y, int z, BlockState s) { w.setBlockState(m.set(x, y, z), s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }
    void set(int x, int y, int z, Block b) { set(x, y, z, b.getDefaultState()); }
    BlockState get(int x, int y, int z) { return w.getBlockState(m.set(x, y, z)); }
    boolean air(int x, int y, int z) { return get(x, y, z).isAir(); }
    boolean solid(int x, int y, int z) { BlockState b = get(x, y, z); return !b.isAir() && b.getFluidState().isEmpty() && !b.isReplaceable(); }

    /** Fill a box (corners included). */
    void box(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
    }
    void box(int x1, int y1, int z1, int x2, int y2, int z2, Block b) { box(x1, y1, z1, x2, y2, z2, b.getDefaultState()); }
    void clear(int x1, int y1, int z1, int x2, int y2, int z2) { box(x1, y1, z1, x2, y2, z2, Blocks.AIR); }

    /** Walls only (an empty room with floor and roof). */
    void room(int x1, int y1, int z1, int x2, int y2, int z2, BlockState wall, BlockState floor, BlockState roof) {
        clear(x1, y1, z1, x2, y2, z2);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            set(x, y1, z, floor);
            set(x, y2, z, roof);
            if (x == x1 || x == x2 || z == z1 || z == z2) for (int y = y1 + 1; y < y2; y++) set(x, y, z, wall);
        }
    }

    void disc(int cx, int y, int cz, double r, BlockState s) {
        int R = (int) Math.ceil(r);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) if (dx * dx + dz * dz <= r * r) set(cx + dx, y, cz + dz, s);
    }
    void ring(int cx, int y, int cz, double r, BlockState s) {
        int R = (int) Math.ceil(r);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d <= r && d > r - 1.2) set(cx + dx, y, cz + dz, s);
        }
    }
    void ball(int cx, int cy, int cz, double r, BlockState s) {
        int R = (int) Math.ceil(r);
        for (int dx = -R; dx <= R; dx++) for (int dy = -R; dy <= R; dy++) for (int dz = -R; dz <= R; dz++)
            if (dx * dx + dy * dy + dz * dz <= r * r) set(cx + dx, cy + dy, cz + dz, s);
    }
    /** A straight thick line from a to b. */
    void line(double x1, double y1, double z1, double x2, double y2, double z2, double r, BlockState s) {
        double len = Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1) + (z2 - z1) * (z2 - z1));
        int n = Math.max(1, (int) (len * 2));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double x = x1 + (x2 - x1) * t, y = y1 + (y2 - y1) * t, z = z1 + (z2 - z1) * t;
            if (r <= 0.5) set((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), s);
            else ball((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), r, s);
        }
    }

    /** Fill down under a spot so a build never floats (stops at solid ground, max `max` blocks). */
    void foundation(int x, int y, int z, BlockState s, int max) {
        for (int i = 0; i < max && !solid(x, y, z); i++, y--) set(x, y, z, s);
    }

    /** A redstone lamp that stays lit (a redstone block under it). */
    void lamp(int x, int y, int z) {
        set(x, y - 1, z, Blocks.REDSTONE_BLOCK);
        set(x, y, z, Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
    }
    /** A lit lamp hanging in a roof (redstone block above it). */
    void roofLamp(int x, int y, int z) {
        set(x, y + 1, z, Blocks.REDSTONE_BLOCK);
        set(x, y, z, Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
    }

    /** The floor of a hall: scanning down from `top`, the first air with solid ground under it (or MIN_VALUE). */
    int floor(int x, int z, int top, int bottom) {
        boolean seenAir = false;
        for (int y = top; y > bottom; y--) {
            BlockState b = get(x, y, z);
            if (b.isAir()) { seenAir = true; continue; }
            if (seenAir && b.getFluidState().isEmpty()) return y + 1;
            if (!b.getFluidState().isEmpty() && seenAir) return Integer.MIN_VALUE; // lava or water
        }
        return Integer.MIN_VALUE;
    }
    /** The roof above a floor (first solid going up, or MIN_VALUE). */
    int roof(int x, int y, int z, int max) {
        for (int i = 0; i < max; i++) if (!get(x, y + i, z).isAir()) return y + i;
        return Integer.MIN_VALUE;
    }
}
