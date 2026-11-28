package dev.kuzey.freeplay.build;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A drawing toolkit for buildings. Everything is relative to an origin; the last block written
 * to a spot wins. Blocks are kept in the order they were first written, so floors go in before walls.
 */
public class Blueprint {
	private final BlockPos origin;
	private final Map<Long, BlockState> blocks = new LinkedHashMap<>();

	public Blueprint(BlockPos origin) { this.origin = origin; }

	public BlockPos origin() { return origin; }

	public BlockPos at(int x, int y, int z) { return origin.offset(x, y, z); }

	public int size() { return blocks.size(); }

	long[] positions() {
		long[] out = new long[blocks.size()];
		int i = 0;
		for (long k : blocks.keySet()) out[i++] = k;
		return out;
	}

	BlockState[] states() { return blocks.values().toArray(new BlockState[0]); }

	// ---------- single blocks ----------
	public Blueprint set(int x, int y, int z, BlockState s) {
		long k = origin.offset(x, y, z).asLong();
		blocks.remove(k); // re-insert so later writes also go later
		blocks.put(k, s);
		return this;
	}

	public Blueprint set(int x, int y, int z, Block b) { return set(x, y, z, b.defaultBlockState()); }

	// ---------- boxes ----------
	public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
		for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
			for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
				for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
		return this;
	}

	public Blueprint fill(int x1, int y1, int z1, int x2, int y2, int z2, Block b) { return fill(x1, y1, z1, x2, y2, z2, b.defaultBlockState()); }

	public Blueprint air(int x1, int y1, int z1, int x2, int y2, int z2) { return fill(x1, y1, z1, x2, y2, z2, Blocks.AIR); }

	/** Four walls (no floor or roof). */
	public Blueprint walls(int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
		fill(x1, y1, z1, x2, y2, z1, b);
		fill(x1, y1, z2, x2, y2, z2, b);
		fill(x1, y1, z1, x1, y2, z2, b);
		fill(x2, y1, z1, x2, y2, z2, b);
		return this;
	}

	/** Walls with corner pillars of another block. */
	public Blueprint framedWalls(int x1, int y1, int z1, int x2, int y2, int z2, Block wall, Block pillar) {
		walls(x1, y1, z1, x2, y2, z2, wall);
		for (int[] c : new int[][]{{x1, z1}, {x1, z2}, {x2, z1}, {x2, z2}}) fill(c[0], y1, c[1], c[0], y2, c[1], pillar);
		return this;
	}

	/** A room: floor, walls, ceiling and air inside. */
	public Blueprint room(int x1, int y1, int z1, int x2, int y2, int z2, Block wall, Block floor, Block ceiling) {
		air(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1);
		fill(x1, y1, z1, x2, y1, z2, floor);
		fill(x1, y2, z1, x2, y2, z2, ceiling);
		walls(x1, y1 + 1, z1, x2, y2 - 1, z2, wall);
		return this;
	}

	/** Glass panes every few blocks along a wall at height y (both long sides and short sides). */
	public Blueprint windows(int x1, int z1, int x2, int z2, int y, int every, Block pane) {
		for (int x = x1 + 2; x <= x2 - 2; x += every) { set(x, y, z1, pane); set(x, y, z2, pane); set(x, y + 1, z1, pane); set(x, y + 1, z2, pane); }
		for (int z = z1 + 2; z <= z2 - 2; z += every) { set(x1, y, z, pane); set(x2, y, z, pane); set(x1, y + 1, z, pane); set(x2, y + 1, z, pane); }
		return this;
	}

	// ---------- round things ----------
	public Blueprint disc(int cx, int y, int cz, double r, Block b) {
		int ri = (int) Math.ceil(r);
		for (int x = -ri; x <= ri; x++) for (int z = -ri; z <= ri; z++) if (x * x + z * z <= r * r) set(cx + x, y, cz + z, b);
		return this;
	}

	public Blueprint ringBlocks(int cx, int y, int cz, double r, double thickness, Block b) {
		int ri = (int) Math.ceil(r + thickness);
		for (int x = -ri; x <= ri; x++) for (int z = -ri; z <= ri; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d >= r && d < r + thickness) set(cx + x, y, cz + z, b);
		}
		return this;
	}

	/** A round tower: hollow, with a floor, battlements on top and a cone-ish roof if wanted. */
	public Blueprint tower(int cx, int y, int cz, int r, int h, Block wall, Block floor, Block top) {
		for (int dy = 0; dy < h; dy++) {
			ringBlocks(cx, y + dy, cz, r - 0.5, 1.2, wall);
			if (dy > 0) disc(cx, y + dy, cz, r - 0.8, Blocks.AIR);
		}
		disc(cx, y, cz, r - 0.5, floor);
		disc(cx, y + h, cz, r + 0.5, floor);
		for (int i = 0; i < 16; i += 2) {
			double a = Math.PI * 2 * i / 16;
			set(cx + (int) Math.round(Math.cos(a) * r), y + h + 1, cz + (int) Math.round(Math.sin(a) * r), top);
		}
		return this;
	}

	public Blueprint dome(int cx, int y, int cz, int r, Block b) {
		for (int x = -r; x <= r; x++) for (int dy = 0; dy <= r; dy++) for (int z = -r; z <= r; z++) {
			double d = Math.sqrt(x * x + dy * dy + z * z);
			if (d <= r && d > r - 1.1) set(cx + x, y + dy, cz + z, b);
		}
		return this;
	}

	// ---------- roofs ----------
	/** A sloped roof along the x axis made of stairs, with slabs on the ridge. */
	public Blueprint gableRoof(int x1, int z1, int x2, int z2, int y, Block stairs, Block slab, Block gable) {
		int depth = z2 - z1;
		int half = depth / 2;
		for (int i = 0; i <= half; i++) {
			for (int x = x1 - 1; x <= x2 + 1; x++) {
				set(x, y + i, z1 - 1 + i, stair(stairs, Direction.SOUTH, false));
				set(x, y + i, z2 + 1 - i, stair(stairs, Direction.NORTH, false));
			}
			if (i > 0) for (int z = z1 - 1 + i + 1; z <= z2 + 1 - i - 1; z++) { set(x1, y + i - 1, z, gable); set(x2, y + i - 1, z, gable); }
		}
		if (depth % 2 == 0) for (int x = x1 - 1; x <= x2 + 1; x++) set(x, y + half + 1, z1 + half, slab(slab, false));
		return this;
	}

	/** A flat roof with a low wall (parapet) around it. */
	public Blueprint flatRoof(int x1, int z1, int x2, int z2, int y, Block roof, Block edge) {
		fill(x1, y, z1, x2, y, z2, roof);
		walls(x1, y + 1, z1, x2, y + 1, z2, edge);
		return this;
	}

	// ---------- details ----------
	public static BlockState stair(Block b, Direction facing, boolean upsideDown) {
		BlockState s = b.defaultBlockState();
		if (s.hasProperty(StairBlock.FACING)) s = s.setValue(StairBlock.FACING, facing);
		if (upsideDown && s.hasProperty(StairBlock.HALF)) s = s.setValue(StairBlock.HALF, Half.TOP);
		return s;
	}

	public static BlockState slab(Block b, boolean top) {
		BlockState s = b.defaultBlockState();
		if (s.hasProperty(SlabBlock.TYPE)) s = s.setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
		return s;
	}

	public static BlockState facing(Block b, Direction d) {
		BlockState s = b.defaultBlockState();
		if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
		return s;
	}

	public static BlockState hanging(Block lantern) {
		BlockState s = lantern.defaultBlockState();
		if (s.hasProperty(LanternBlock.HANGING)) s = s.setValue(LanternBlock.HANGING, true);
		return s;
	}

	public static BlockState axis(Block b, Direction.Axis a) {
		BlockState s = b.defaultBlockState();
		if (s.hasProperty(BlockStateProperties.AXIS)) s = s.setValue(BlockStateProperties.AXIS, a);
		return s;
	}

	public Blueprint door(int x, int y, int z, Block door, Direction facing) {
		BlockState lower = door.defaultBlockState();
		if (lower.hasProperty(DoorBlock.FACING)) lower = lower.setValue(DoorBlock.FACING, facing);
		set(x, y, z, lower.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
		set(x, y + 1, z, lower.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
		return this;
	}

	/** A lamp post: fence, then a lantern on top. */
	public Blueprint lamp(int x, int y, int z, Block post, int h, Block lantern) {
		fill(x, y, z, x, y + h - 1, z, post);
		set(x, y + h, z, lantern);
		return this;
	}

	public Blueprint chainLantern(int x, int y, int z, int chain, Block lantern) {
		for (int i = 0; i < chain; i++) set(x, y - i, z, Blocks.IRON_CHAIN);
		set(x, y - chain, z, hanging(lantern));
		return this;
	}

	/** A straight path of blocks, 3 wide, from (x1,z1) to (x2,z2) at height y (only along one axis). */
	public Blueprint path(int x1, int z1, int x2, int z2, int y, Block b, int width) {
		int w = width / 2;
		if (x1 == x2) fill(x1 - w, y, Math.min(z1, z2), x1 + w, y, Math.max(z1, z2), b);
		else fill(Math.min(x1, x2), y, z1 - w, Math.max(x1, x2), y, z1 + w, b);
		return this;
	}

	/** Levels the ground: clears everything above y (up to "clear" blocks) and fills under it with "base". */
	public Blueprint level(int x1, int z1, int x2, int z2, int y, int clear, int below, Block base, Block top) {
		fill(x1, y - below, z1, x2, y - 2, z2, base);
		fill(x1, y - 1, z1, x2, y - 1, z2, top);
		air(x1, y, z1, x2, y + clear, z2);
		return this;
	}

	/** Same, but round. */
	public Blueprint levelRound(int cx, int cz, int r, int y, int clear, int below, Block base, Block top) {
		for (int dy = -below; dy <= -2; dy++) disc(cx, y + dy, cz, r, base);
		disc(cx, y - 1, cz, r, top);
		for (int dy = 0; dy <= clear; dy++) disc(cx, y + dy, cz, r, Blocks.AIR);
		return this;
	}
}
