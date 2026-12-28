package fun.kuzeyarcade.fracture.world;

import net.minecraft.block.*;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.math.Direction;

import static fun.kuzeyarcade.fracture.world.Draw.s;

/**
 * Building shapes for the landmarks, so they look like real castles, temples and houses instead of boxes:
 * pointed (gable) roofs, pyramid roofs, round towers with cone roofs, battlements, arches, buttresses and
 * timber-frame houses.
 */
final class Arch {
    private Arch() {}
    static final BlockState AIR = Blocks.AIR.getDefaultState();

    /** A stair whose tall side points `tall`. */
    static BlockState stair(Block b, Direction tall) { return b.getDefaultState().with(StairsBlock.FACING, tall); }
    /** An upside-down stair (for arches and the underside of eaves). */
    static BlockState stairTop(Block b, Direction tall) { return stair(b, tall).with(StairsBlock.HALF, BlockHalf.TOP); }
    static BlockState slab(Block b, boolean top) { return b.getDefaultState().with(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }

    /**
     * A pointed roof over x1..x2 / z1..z2 starting at height y, one block wider on each side.
     * ridgeX: the top line runs along X (the roof slopes down to the north and south). The two ends are closed with `fill`.
     */
    static void gable(Draw d, int x1, int z1, int x2, int z2, int y, Block stairs, Block slabB, BlockState fill, boolean ridgeX) {
        for (int k = 0; ; k++) {
            int yy = y + k;
            if (ridgeX) {
                int za = z1 - 1 + k, zb = z2 + 1 - k;
                if (za > zb) break;
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    if (za == zb) d.set(x, yy, za, slab(slabB, false));
                    else { d.set(x, yy, za, stair(stairs, Direction.SOUTH)); d.set(x, yy, zb, stair(stairs, Direction.NORTH)); }
                }
                for (int z = za + 1; z < zb; z++) { d.set(x1, yy, z, fill); d.set(x2, yy, z, fill); }
            } else {
                int xa = x1 - 1 + k, xb = x2 + 1 - k;
                if (xa > xb) break;
                for (int z = z1 - 1; z <= z2 + 1; z++) {
                    if (xa == xb) d.set(xa, yy, z, slab(slabB, false));
                    else { d.set(xa, yy, z, stair(stairs, Direction.EAST)); d.set(xb, yy, z, stair(stairs, Direction.WEST)); }
                }
                for (int x = xa + 1; x < xb; x++) { d.set(x, yy, z1, fill); d.set(x, yy, z2, fill); }
            }
        }
    }

    /**
     * Opens a flat ceiling at yCeil (between the walls x1..x2) so you see the pointed gable roof from inside, and adds
     * stone ribs (pointed arches) every `every` blocks along Z, like the ceiling of a church.
     */
    static void vault(Draw d, int x1, int z1, int x2, int z2, int yCeil, int every, Block ribStairs, BlockState rib) {
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++) d.set(x, yCeil, z, AIR);
        for (int z = z1 + 2; z < z2 - 1; z += every) {
            for (int k = 0; ; k++) {
                int xa = x1 + 1 + k, xb = x2 - 1 - k, yy = yCeil + k;
                if (xa > xb) break;
                if (xa == xb) { d.set(xa, yy, z, rib); break; }
                d.set(xa, yy, z, stairTop(ribStairs, Direction.WEST));
                d.set(xb, yy, z, stairTop(ribStairs, Direction.EAST));
            }
            for (int h = 1; h <= 2; h++) { d.set(x1 + 1, yCeil - h, z, rib); d.set(x2 - 1, yCeil - h, z, rib); } // the ribs come down the walls a little
        }
    }

    /** A chandelier: a chain hanging from the ceiling with a ring of lanterns. */
    static void chandelier(Draw d, int x, int yTop, int z, int len, BlockState light) {
        for (int i = 0; i < len; i++) d.set(x, yTop - i, z, Worlds.chain());
        int y = yTop - len;
        BlockState hang = light.getBlock().getDefaultState().with(LanternBlock.HANGING, true);
        d.set(x, y, z, hang);
        for (Direction dir : Direction.Type.HORIZONTAL) d.set(x + dir.getOffsetX(), y, z + dir.getOffsetZ(), hang);
        for (Direction dir : Direction.Type.HORIZONTAL) d.set(x + dir.getOffsetX(), y + 1, z + dir.getOffsetZ(), Blocks.IRON_BARS.getDefaultState());
    }

    /** A four-sided pyramid roof (like a hat on a square tower). */
    static void pyramid(Draw d, int x1, int z1, int x2, int z2, int y, Block stairs, BlockState top) {
        for (int k = 0; ; k++) {
            int xa = x1 - 1 + k, xb = x2 + 1 - k, za = z1 - 1 + k, zb = z2 + 1 - k, yy = y + k;
            if (xa > xb || za > zb) { break; }
            if (xa == xb || za == zb || xb - xa < 1 || zb - za < 1) { d.box(xa, yy, za, xb, yy, zb, top); d.set((xa + xb) / 2, yy + 1, (za + zb) / 2, top); break; }
            for (int x = xa; x <= xb; x++) { d.set(x, yy, za, stair(stairs, Direction.SOUTH)); d.set(x, yy, zb, stair(stairs, Direction.NORTH)); }
            for (int z = za + 1; z < zb; z++) { d.set(xa, yy, z, stair(stairs, Direction.EAST)); d.set(xb, yy, z, stair(stairs, Direction.WEST)); }
        }
    }

    /** A pointed cone (the roof of a round tower). */
    static void cone(Draw d, int cx, int y, int cz, double r, int h, BlockState s) {
        for (int i = 0; i < h; i++) {
            double rr = r * (1 - (double) i / h);
            if (rr < 0.7) d.set(cx, y + i, cz, s); else d.disc(cx, y + i, cz, rr, s);
        }
    }

    /**
     * A round tower: hollow, with floors, arrow slits, an overhanging top, and either a cone roof or battlements.
     * Returns the y just above the top.
     */
    static int tower(Draw d, int cx, int fy, int cz, int r, int h, BlockState wall, BlockState trim, BlockState roof, BlockState tip) {
        for (int yy = 0; yy <= h; yy++) {
            if (r >= 3) d.disc(cx, fy + yy, cz, r - 1, yy % 6 == 0 ? trim : AIR);
            d.ring(cx, fy + yy, cz, r, yy % 7 == 6 ? trim : wall);
            if (r < 3) d.disc(cx, fy + yy, cz, r - 0.5, wall);
        }
        if (r >= 3) for (int yy = 4; yy < h - 1; yy += 5) for (Direction dir : Direction.Type.HORIZONTAL) {
            d.set(cx + dir.getOffsetX() * r, fy + yy, cz + dir.getOffsetZ() * r, AIR);
            d.set(cx + dir.getOffsetX() * r, fy + yy + 1, cz + dir.getOffsetZ() * r, AIR);
        }
        int top = fy + h + 1;
        d.ring(cx, top, cz, r + 1, trim);           // the overhang
        d.disc(cx, top, cz, r, trim);
        if (roof != null) {
            int ch = (int) Math.round(r * 2.4) + 3;
            cone(d, cx, top + 1, cz, r + 1.4, ch, roof);
            if (tip != null) d.set(cx, top + 1 + ch, cz, tip);
            return top + ch + 2;
        }
        for (int i = 0; i < 16; i++) { // battlements on top
            double a = i * Math.PI / 8;
            if (i % 2 == 0) d.set(cx + (int) Math.round(Math.cos(a) * (r + 1)), top + 1, cz + (int) Math.round(Math.sin(a) * (r + 1)), wall);
        }
        if (tip != null) d.set(cx, top + 1, cz, tip);
        return top + 2;
    }

    /** Battlements (up, down, up...) along the edge of a rectangle. */
    static void crenels(Draw d, int x1, int z1, int x2, int z2, int y, BlockState s) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            if (x != x1 && x != x2 && z != z1 && z != z2) continue;
            if (((x + z) & 1) == 0) d.set(x, y, z, s);
        }
    }

    /** A wall buttress sticking out `out` way: tall next to the wall, lower further out, with stair caps. */
    static void buttress(Draw d, int x, int fy, int z, Direction out, int h, BlockState s, Block stairs) {
        int ox = out.getOffsetX(), oz = out.getOffsetZ();
        for (int k = 1; k <= h; k++) d.set(x + ox, fy + k, z + oz, s);
        d.set(x + ox, fy + h + 1, z + oz, stair(stairs, out.getOpposite()));
        int h2 = h / 2;
        for (int k = 1; k <= h2; k++) d.set(x + 2 * ox, fy + k, z + 2 * oz, s);
        d.set(x + 2 * ox, fy + h2 + 1, z + 2 * oz, stair(stairs, out.getOpposite()));
    }

    /**
     * An arched doorway through a wall: `along` is the direction the wall runs (the opening is 2*hw+1 wide), h tall.
     * The top corners get upside-down stairs, so the opening is rounded.
     */
    static void archway(Draw d, int x, int y, int z, int hw, int h, Direction along, Block stairs, int depth, Direction through) {
        int ax = along.getOffsetX(), az = along.getOffsetZ(), tx = through.getOffsetX(), tz = through.getOffsetZ();
        for (int t = 0; t < depth; t++) for (int a = -hw; a <= hw; a++) for (int k = 0; k < h; k++)
            d.set(x + ax * a + tx * t, y + k, z + az * a + tz * t, AIR);
        for (int t = 0; t < depth; t++) {
            d.set(x - ax * hw + tx * t, y + h - 1, z - az * hw + tz * t, stairTop(stairs, along.getOpposite()));
            d.set(x + ax * hw + tx * t, y + h - 1, z + az * hw + tz * t, stairTop(stairs, along));
        }
    }

    /** A round window (rose window) in a wall that faces north/south (plane x/y) or east/west (plane z/y). */
    static void rose(Draw d, int cx, int cy, int cz, int r, boolean planeX, BlockState glass, BlockState frame) {
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
            double dd = Math.sqrt(a * a + b * b);
            if (dd > r + 0.3) continue;
            BlockState st = dd > r - 0.8 || a == 0 || b == 0 ? frame : glass;
            if (planeX) d.set(cx + a, cy + b, cz, st); else d.set(cx, cy + b, cz + a, st);
        }
    }

    /** Material set for a timber house. */
    record Style(BlockState wall, BlockState frame, BlockState base, BlockState floor, Block roofStairs, Block roofSlab, BlockState gableFill, BlockState glass) {}
    static final Style VILLAGE = new Style(s(Blocks.WHITE_TERRACOTTA), s(Blocks.SPRUCE_LOG), s(Blocks.COBBLESTONE), s(Blocks.SPRUCE_PLANKS),
            Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, s(Blocks.SPRUCE_PLANKS), s(Blocks.GLASS_PANE));
    static final Style SOUL = new Style(s(Blocks.DEEPSLATE_BRICKS), s(Blocks.DARK_OAK_LOG), s(Blocks.POLISHED_BLACKSTONE_BRICKS), s(Blocks.DARK_OAK_PLANKS),
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, s(Blocks.DARK_OAK_PLANKS), s(Blocks.IRON_BARS));

    /**
     * A timber-frame house over x1..x2, z1..z2 with a stone base, log corners and beams, windows, a door on side `door`,
     * a pointed roof along its long side and a chimney. Floor at fy, walls h high.
     */
    static void house(Draw d, int x1, int fy, int z1, int x2, int z2, int h, Style st, Direction door, boolean chimney) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            d.foundation(x, fy - 1, z, st.base, 10);
            d.set(x, fy, z, st.floor);
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            boolean corner = (x == x1 || x == x2) && (z == z1 || z == z2);
            for (int k = 1; k <= h; k++) {
                BlockState b;
                if (!edge) b = AIR;
                else if (corner || k == h) b = st.frame;
                else if (k == 1) b = st.base;
                else b = st.wall;
                d.set(x, fy + k, z, b);
            }
            if (edge && !corner && h >= 4) { // windows (not next to the corners)
                boolean side = x == x1 || x == x2;
                int i = side ? z - z1 : x - x1, len = side ? z2 - z1 : x2 - x1;
                if (i % 3 == 2 && i < len - 1) { d.set(x, fy + 2, z, st.glass); if (h >= 5) d.set(x, fy + 3, z, st.glass); }
            }
        }
        boolean ridgeX = (x2 - x1) >= (z2 - z1);
        gable(d, x1, z1, x2, z2, fy + h + 1, st.roofStairs, st.roofSlab, st.gableFill, ridgeX);
        // the door
        int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
        int dx = door == Direction.EAST ? x2 : door == Direction.WEST ? x1 : mx;
        int dz = door == Direction.SOUTH ? z2 : door == Direction.NORTH ? z1 : mz;
        d.set(dx, fy + 1, dz, AIR); d.set(dx, fy + 2, dz, AIR);
        d.set(dx + door.getOffsetX(), fy + 3, dz + door.getOffsetZ(), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        d.set(dx + door.getOffsetX(), fy + 4, dz + door.getOffsetZ(), stair(st.roofStairs, door.getOpposite()));
        d.set(mx, fy + h - 1, mz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        d.set(mx, fy + h, mz, st.frame);
        if (chimney) {
            int cx = ridgeX ? x2 - 1 : mx, cz = ridgeX ? mz : z2 - 1;
            int ry = fy + h + 1 + Math.min(x2 - x1, z2 - z1) / 2 + 2;
            for (int y = fy + 1; y <= ry; y++) d.set(cx, y, cz, s(Blocks.BRICKS));
            d.set(cx, ry + 1, cz, s(Blocks.CAMPFIRE));
        }
    }

    /** A Greek column: base, round-looking shaft and a capital. */
    static void column(Draw d, int x, int y, int z, int h, BlockState shaft, BlockState cap, Block capStairs) {
        for (int k = 0; k < h; k++) d.set(x, y + k, z, k == 0 || k == h - 1 ? cap : shaft);
        for (Direction dir : Direction.Type.HORIZONTAL) {
            d.set(x + dir.getOffsetX(), y, z + dir.getOffsetZ(), stair(capStairs, dir.getOpposite()));
            d.set(x + dir.getOffsetX(), y + h - 1, z + dir.getOffsetZ(), stairTop(capStairs, dir.getOpposite()));
        }
    }
}
