package dev.kuzey.freeplay.build;

import dev.kuzey.freeplay.npc.Npcs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

import static dev.kuzey.freeplay.build.Blueprint.*;

/**
 * The mod's own buildings. Every one is designed here in code (no copied schematics):
 * Free Town, LAW Headquarters with a jail, the Mafia Hideout with a secret basement,
 * Cindercrest Citadel, and the Boss Colosseum.
 * <p>
 * Coordinates: (0,0,0) is the middle of the build at ground level; y=-1 is the ground block.
 */
public final class Structures {
	private Structures() {}

	/** Where an NPC should stand once a build is finished (relative to the origin). */
	public record NpcSpot(Npcs.Role role, int x, int y, int z, float yaw) {}

	/** A finished plan: the blocks, the NPCs, and the spots (name, offset, radius). */
	public record Plan(String name, Blueprint bp, List<NpcSpot> npcs, List<SpotDef> spots) {}

	public record SpotDef(String name, int x, int y, int z, int radius) {}

	/** Yaw for an NPC looking that way. */
	static final float SOUTH = 0, WEST = 90, NORTH = 180, EAST = -90;

	// =====================================================================
	// FREE TOWN: a round plaza with a fountain, town hall, bank, market and houses
	// =====================================================================
	public static Plan town(BlockPos o) {
		Blueprint b = new Blueprint(o);
		List<NpcSpot> npcs = new ArrayList<>();
		b.level(-27, -27, 27, 27, 0, 20, 6, Blocks.DIRT, Blocks.GRASS_BLOCK);

		// plaza + fountain
		b.disc(0, -1, 0, 12.5, Blocks.SMOOTH_STONE);
		b.ringBlocks(0, -1, 0, 9.5, 1, Blocks.POLISHED_ANDESITE);
		b.ringBlocks(0, -1, 0, 12.5, 1.2, Blocks.STONE_BRICKS);
		b.disc(0, -1, 0, 3.6, Blocks.STONE_BRICKS);
		b.ringBlocks(0, 0, 0, 3, 1.2, Blocks.STONE_BRICKS);
		b.disc(0, 0, 0, 2.9, Blocks.WATER);
		b.fill(0, 0, 0, 0, 3, 0, Blocks.CHISELED_STONE_BRICKS);
		b.set(0, 4, 0, Blocks.SEA_LANTERN);
		for (Direction d : Direction.Plane.HORIZONTAL) b.set(d.getStepX(), 3, d.getStepZ(), Blueprint.slab(Blocks.STONE_BRICK_SLAB, true));
		// lamp posts around the plaza
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * 2 * i / 8 + Math.PI / 8;
			b.lamp((int) Math.round(Math.cos(a) * 11), 0, (int) Math.round(Math.sin(a) * 11), Blocks.SPRUCE_FENCE, 3, Blocks.LANTERN);
		}
		// benches
		for (int s : new int[]{-1, 1}) {
			b.set(-6, 0, s * 6, stair(Blocks.SPRUCE_STAIRS, s > 0 ? Direction.SOUTH : Direction.NORTH, false));
			b.set(-5, 0, s * 6, stair(Blocks.SPRUCE_STAIRS, s > 0 ? Direction.SOUTH : Direction.NORTH, false));
			b.set(5, 0, s * 6, stair(Blocks.SPRUCE_STAIRS, s > 0 ? Direction.SOUTH : Direction.NORTH, false));
			b.set(6, 0, s * 6, stair(Blocks.SPRUCE_STAIRS, s > 0 ? Direction.SOUTH : Direction.NORTH, false));
		}
		// paths out of town
		b.path(0, 13, 0, 27, -1, Blocks.DIRT_PATH, 3);
		b.path(0, -13, 0, -14, -1, Blocks.DIRT_PATH, 3);
		b.path(-13, 0, -27, 0, -1, Blocks.DIRT_PATH, 3);
		b.path(13, 0, 14, 0, -1, Blocks.DIRT_PATH, 3);

		// town hall (north)
		b.room(-7, 0, -25, 7, 7, -15, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS);
		for (int x : new int[]{-7, -3, 3, 7}) { b.fill(x, 1, -15, x, 6, -15, Blocks.OAK_LOG); b.fill(x, 1, -25, x, 6, -25, Blocks.OAK_LOG); }
		b.fill(-7, 1, -20, -7, 6, -20, Blocks.OAK_LOG);
		b.fill(7, 1, -20, 7, 6, -20, Blocks.OAK_LOG);
		b.windows(-7, -25, 7, -15, 3, 3, Blocks.GLASS_PANE);
		b.gableRoof(-7, -25, 7, -15, 7, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.OAK_PLANKS);
		b.air(-1, 1, -15, 1, 3, -15);
		b.fill(-1, 0, -14, 1, 0, -14, stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, false));
		b.fill(0, 1, -24, 0, 1, -16, Blocks.RED_CARPET);
		b.fill(-6, 1, -24, 6, 3, -24, Blocks.BOOKSHELF);
		b.set(0, 1, -22, facing(Blocks.LECTERN, Direction.SOUTH));
		for (int x : new int[]{-5, -3, 3, 5}) for (int z = -21; z <= -17; z += 2) b.set(x, 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH, false));
		b.chainLantern(0, 6, -20, 1, Blocks.LANTERN);
		b.chainLantern(-4, 6, -20, 1, Blocks.LANTERN);
		b.chainLantern(4, 6, -20, 1, Blocks.LANTERN);
		// town bell on a frame by the door
		b.fill(-3, 0, -13, -3, 3, -13, Blocks.SPRUCE_FENCE);
		b.fill(3, 0, -13, 3, 3, -13, Blocks.SPRUCE_FENCE);
		b.fill(-3, 4, -13, 3, 4, -13, Blocks.SPRUCE_SLAB);
		b.set(0, 3, -13, Blocks.BELL);
		npcs.add(new NpcSpot(Npcs.Role.GUIDE, 0, 0, -9, SOUTH));

		// bank (east)
		b.room(15, 0, -6, 25, 7, 6, Blocks.SMOOTH_QUARTZ, Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_QUARTZ);
		for (int[] c : new int[][]{{15, -6}, {15, 6}, {25, -6}, {25, 6}, {15, -2}, {15, 2}}) b.fill(c[0], 0, c[1], c[0], 7, c[1], Blocks.QUARTZ_PILLAR);
		b.flatRoof(15, -6, 25, 6, 7, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_SLAB);
		b.fill(15, 8, -6, 25, 8, -6, Blocks.CHISELED_QUARTZ_BLOCK);
		b.air(15, 1, -1, 15, 3, 1);
		b.windows(15, -6, 25, 6, 2, 3, Blocks.GLASS_PANE);
		b.fill(14, 0, -1, 14, 0, 1, stair(Blocks.QUARTZ_STAIRS, Direction.EAST, false));
		b.fill(20, 1, -4, 20, 1, 4, Blocks.SMOOTH_QUARTZ);   // counter
		b.fill(20, 2, -4, 20, 2, 4, Blueprint.slab(Blocks.QUARTZ_SLAB, false));
		b.set(20, 1, 0, Blocks.AIR);
		b.set(20, 2, 0, Blocks.AIR);
		b.set(20, 1, 0, Blocks.OAK_TRAPDOOR);
		b.fill(23, 1, -5, 24, 2, -4, Blocks.GOLD_BLOCK);    // the vault
		b.fill(23, 1, 4, 24, 2, 5, Blocks.GOLD_BLOCK);
		b.fill(24, 1, -1, 24, 1, 1, Blocks.CHEST);
		b.chainLantern(18, 6, 0, 1, Blocks.LANTERN);
		b.chainLantern(22, 6, 0, 1, Blocks.LANTERN);
		npcs.add(new NpcSpot(Npcs.Role.BANKER, 22, 1, 0, WEST));

		// market stalls (south)
		Block[] roofs = {Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.BLUE_WOOL};
		int[] sx = {-13, -7, 5, 11};
		for (int i = 0; i < sx.length; i++) {
			int x = sx[i];
			b.fill(x, 0, 15, x + 3, 0, 18, Blocks.SPRUCE_PLANKS);
			for (int[] c : new int[][]{{x, 15}, {x + 3, 15}, {x, 18}, {x + 3, 18}}) b.fill(c[0], 1, c[1], c[0], 3, c[1], Blocks.SPRUCE_FENCE);
			b.fill(x - 1, 4, 14, x + 4, 4, 19, roofs[i]);
			b.fill(x, 5, 15, x + 3, 5, 18, roofs[i]);
			b.fill(x + 1, 1, 15, x + 2, 1, 15, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
			b.set(x + 1, 1, 18, Blocks.BARREL);
			b.set(x + 2, 1, 18, i % 2 == 0 ? Blocks.HAY_BLOCK : Blocks.COMPOSTER);
		}
		npcs.add(new NpcSpot(Npcs.Role.MERCHANT, -12, 1, 17, NORTH));
		npcs.add(new NpcSpot(Npcs.Role.STOREKEEPER, 6, 1, 17, NORTH));

		// four little houses
		house(b, -23, -23, Blocks.COBBLESTONE, Blocks.OAK_STAIRS, Direction.SOUTH);
		house(b, 16, 16, Blocks.BRICKS, Blocks.SPRUCE_STAIRS, Direction.NORTH);
		house(b, -23, 15, Blocks.MUD_BRICKS, Blocks.DARK_OAK_STAIRS, Direction.NORTH);
		house(b, -23, -8, Blocks.STONE_BRICKS, Blocks.SPRUCE_STAIRS, Direction.EAST);
		// trees and flowers
		for (int[] t : new int[][]{{-17, 8}, {18, -15}, {12, -22}, {-14, -12}, {22, 11}}) tree(b, t[0], t[1]);
		for (int[] f : new int[][]{{-9, 9}, {9, 9}, {-9, -9}, {9, -9}, {-4, 10}, {4, 10}}) b.set(f[0], 0, f[1], (f[0] + f[1]) % 2 == 0 ? Blocks.POPPY : Blocks.DANDELION);

		List<SpotDef> spots = List.of(new SpotDef("town", 0, 0, 0, 28));
		return new Plan("Free Town", b, npcs, spots);
	}

	private static void house(Blueprint b, int x, int z, Block wall, Block roof, Direction door) {
		b.room(x, 0, z, x + 7, 5, z + 6, wall, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS);
		for (int[] c : new int[][]{{x, z}, {x + 7, z}, {x, z + 6}, {x + 7, z + 6}}) b.fill(c[0], 1, c[1], c[0], 4, c[1], Blocks.OAK_LOG);
		b.gableRoof(x, z, x + 7, z + 6, 5, roof, Blocks.OAK_SLAB, wall);
		b.windows(x, z, x + 7, z + 6, 2, 3, Blocks.GLASS_PANE);
		int dx = x + 3, dz = z + 3;
		switch (door) {
			case SOUTH -> b.door(dx, 1, z + 6, Blocks.OAK_DOOR, Direction.SOUTH);
			case NORTH -> b.door(dx, 1, z, Blocks.OAK_DOOR, Direction.NORTH);
			case EAST -> b.door(x + 7, 1, dz, Blocks.OAK_DOOR, Direction.EAST);
			default -> b.door(x, 1, dz, Blocks.OAK_DOOR, Direction.WEST);
		}
		b.set(x + 1, 1, z + 1, Blocks.CRAFTING_TABLE);
		b.set(x + 2, 1, z + 1, Blocks.CHEST);
		b.set(x + 6, 1, z + 1, Blocks.RED_WOOL);
		b.set(x + 6, 1, z + 2, Blocks.RED_WOOL);
		b.chainLantern(x + 4, 4, z + 3, 0, Blocks.LANTERN);
	}

	private static void tree(Blueprint b, int x, int z) {
		b.fill(x, 0, z, x, 4, z, Blocks.OAK_LOG);
		for (int dy = 3; dy <= 5; dy++) {
			int r = dy == 5 ? 1 : 2;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
				if ((dx != 0 || dz != 0 || dy == 5) && !(Math.abs(dx) == 2 && Math.abs(dz) == 2)) b.set(x + dx, dy, z + dz, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
		}
	}

	// =====================================================================
	// LAW HEADQUARTERS: white and blue station with a jail wing
	// =====================================================================
	public static Plan law(BlockPos o) {
		Blueprint b = new Blueprint(o);
		List<NpcSpot> npcs = new ArrayList<>();
		b.level(-20, -21, 20, 17, 0, 22, 6, Blocks.STONE, Blocks.SMOOTH_STONE);
		// courtyard paving + path
		b.fill(-16, -1, 9, 16, -1, 17, Blocks.POLISHED_ANDESITE);
		b.path(0, 9, 0, 17, -1, Blocks.LIGHT_GRAY_CONCRETE, 5);

		// main building, two floors
		b.room(-13, 0, -8, 13, 6, 8, Blocks.WHITE_CONCRETE, Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_STONE);
		b.room(-13, 6, -8, 13, 11, 8, Blocks.WHITE_CONCRETE, Blocks.SMOOTH_STONE, Blocks.SMOOTH_STONE);
		b.walls(-13, 5, -8, 13, 5, 8, Blocks.BLUE_CONCRETE);
		b.walls(-13, 11, -8, 13, 11, 8, Blocks.BLUE_CONCRETE);
		b.framedWalls(-13, 1, -8, 13, 10, 8, Blocks.WHITE_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE);
		b.walls(-13, 5, -8, 13, 5, 8, Blocks.BLUE_CONCRETE);
		b.windows(-13, -8, 13, 8, 2, 3, Blocks.BLUE_STAINED_GLASS_PANE);
		b.windows(-13, -8, 13, 8, 8, 3, Blocks.BLUE_STAINED_GLASS_PANE);
		b.flatRoof(-13, -8, 13, 8, 12, Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE_SLAB);
		// police lights on the roof
		b.set(-11, 13, 6, Blocks.REDSTONE_LAMP);
		b.set(11, 13, 6, Blocks.SEA_LANTERN);
		// front door + steps + sign of the LAW (blue stripe and banners)
		b.air(-1, 1, 8, 1, 3, 8);
		b.fill(-2, 0, 9, 2, 0, 9, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
		b.fill(-2, 4, 8, 2, 4, 8, Blocks.BLUE_CONCRETE);
		for (int x : new int[]{-4, 4}) { b.set(x, 4, 9, Blocks.SEA_LANTERN); }
		for (int x : new int[]{-15, 15}) { b.fill(x, 0, 12, x, 9, 12, Blocks.IRON_BARS); b.set(x, 10, 12, Blocks.BLUE_BANNER); }
		// ground floor: front desk, Sheriff's office, armory corner
		b.fill(0, 1, 2, 0, 1, 7, Blocks.BLUE_CARPET);
		b.fill(-3, 1, -1, 3, 1, -1, Blocks.POLISHED_DIORITE);
		b.fill(-3, 2, -1, 3, 2, -1, Blueprint.slab(Blocks.POLISHED_ANDESITE_SLAB, false));
		b.set(0, 1, -1, Blocks.AIR); b.set(0, 2, -1, Blocks.AIR);
		b.set(0, 1, -1, Blocks.OAK_TRAPDOOR);
		npcs.add(new NpcSpot(Npcs.Role.SHERIFF, 0, 1, -3, SOUTH));
		b.fill(-12, 1, -7, -8, 3, -7, Blocks.BOOKSHELF);
		b.set(-10, 1, -5, facing(Blocks.LECTERN, Direction.SOUTH));
		// armory (east side)
		b.fill(8, 1, -7, 12, 1, -7, Blocks.BARREL);
		b.set(12, 1, -5, Blocks.ANVIL);
		b.set(12, 1, -3, Blocks.SMITHING_TABLE);
		b.set(12, 1, -1, Blocks.GRINDSTONE);
		b.fill(8, 1, 6, 12, 2, 7, Blocks.IRON_BLOCK);
		npcs.add(new NpcSpot(Npcs.Role.QUARTERMASTER, 10, 1, -4, WEST));
		// stairs up (a ladder in the west corner)
		for (int y = 1; y <= 6; y++) b.set(-12, y, 7, facing(Blocks.LADDER, Direction.NORTH));
		b.set(-12, 6, 7, facing(Blocks.LADDER, Direction.NORTH));
		b.set(-12, 7, 7, facing(Blocks.LADDER, Direction.NORTH));
		// top floor: meeting room with a long table
		b.fill(-6, 7, -1, 6, 7, 1, Blocks.POLISHED_DIORITE);
		for (int x = -5; x <= 5; x += 2) { b.set(x, 7, -2, stair(Blocks.QUARTZ_STAIRS, Direction.SOUTH, false)); b.set(x, 7, 2, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, false)); }
		for (int x = -9; x <= 9; x += 6) b.chainLantern(x, 10, 0, 0, Blocks.LANTERN);
		for (int x = -9; x <= 9; x += 6) b.chainLantern(x, 5, 3, 0, Blocks.LANTERN);

		// jail wing (north, behind the main building), only door is through the station
		b.room(-11, 0, -20, 11, 6, -9, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS);
		b.air(-1, 1, -9, 1, 3, -8);
		b.fill(-10, 1, -12, 10, 4, -12, Blocks.IRON_BARS);       // cell fronts
		for (int x : new int[]{-4, 4}) b.fill(x, 1, -19, x, 5, -12, Blocks.STONE_BRICKS); // cell walls
		b.fill(-3, 1, -19, 3, 1, -19, Blocks.SMOOTH_STONE_SLAB);   // beds (slabs)
		b.set(-9, 1, -18, Blocks.CAULDRON);
		b.set(9, 1, -18, Blocks.CAULDRON);
		for (int x : new int[]{-7, 0, 7}) b.chainLantern(x, 5, -16, 0, Blocks.LANTERN);
		b.chainLantern(0, 5, -10, 0, Blocks.LANTERN);
		b.fill(-10, 3, -20, 10, 3, -20, Blocks.IRON_BARS);       // high little windows
		npcs.add(new NpcSpot(Npcs.Role.WARDEN, 6, 1, -10, NORTH));

		List<SpotDef> spots = List.of(new SpotDef("law", 0, 1, 0, 25), new SpotDef("jail", 0, 1, -16, 5));
		return new Plan("LAW Headquarters", b, npcs, spots);
	}

	// =====================================================================
	// MAFIA HIDEOUT: a dark warehouse, the Don's office, and a hidden basement
	// =====================================================================
	public static Plan mafia(BlockPos o) {
		Blueprint b = new Blueprint(o);
		List<NpcSpot> npcs = new ArrayList<>();
		b.level(-16, -14, 16, 16, 0, 18, 12, Blocks.STONE, Blocks.COARSE_DIRT);
		b.fill(-13, -1, 9, 13, -1, 15, Blocks.GRAVEL);

		// the warehouse
		b.room(-11, 0, -8, 11, 8, 8, Blocks.DEEPSLATE_BRICKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS);
		for (int x = -11; x <= 11; x += 5) { b.fill(x, 1, -8, x, 7, -8, Blocks.STRIPPED_DARK_OAK_LOG); b.fill(x, 1, 8, x, 7, 8, Blocks.STRIPPED_DARK_OAK_LOG); }
		b.gableRoof(-11, -8, 11, 8, 8, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.DEEPSLATE_BRICKS);
		b.windows(-11, -8, 11, 8, 4, 4, Blocks.RED_STAINED_GLASS_PANE);
		// big door
		b.air(-2, 1, 8, 2, 4, 8);
		b.fill(-2, 4, 8, 2, 4, 8, Blocks.DARK_OAK_PLANKS);
		b.fill(-3, 5, 9, 3, 5, 9, Blocks.DARK_OAK_SLAB);
		b.set(-3, 4, 9, Blocks.LANTERN); b.set(3, 4, 9, Blocks.LANTERN);
		// red carpet to the Don's desk
		b.fill(-1, 1, -6, 1, 1, 7, Blocks.RED_CARPET);
		b.fill(-4, 1, -5, 4, 1, -5, Blocks.DARK_OAK_PLANKS);  // desk
		b.fill(-4, 2, -5, 4, 2, -5, Blocks.DARK_OAK_SLAB);
		b.set(0, 1, -5, Blocks.AIR); b.set(0, 2, -5, Blocks.AIR);
		b.set(0, 1, -5, Blocks.DARK_OAK_TRAPDOOR);
		b.fill(-10, 1, -7, 10, 3, -7, Blocks.BOOKSHELF);
		b.set(0, 1, -7, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false));
		b.set(-2, 3, -7, Blocks.GOLD_BLOCK); b.set(2, 3, -7, Blocks.GOLD_BLOCK);
		npcs.add(new NpcSpot(Npcs.Role.CONSIGLIERE, 2, 1, -3, SOUTH));
		// crates everywhere (barrels and stacked wood)
		for (int[] c : new int[][]{{-9, 2}, {-9, 4}, {-8, 6}, {8, 2}, {9, 4}, {9, 6}, {-6, 6}}) { b.set(c[0], 1, c[1], Blocks.BARREL); if ((c[0] + c[1]) % 2 == 0) b.set(c[0], 2, c[1], Blocks.BARREL); }
		b.fill(6, 1, 0, 7, 2, 1, Blocks.SPRUCE_PLANKS);
		for (int x = -7; x <= 7; x += 7) b.chainLantern(x, 7, 0, 1, Blocks.LANTERN);

		// secret basement: the hatch hides behind crates in the corner
		b.room(-10, -9, -7, 10, -1, 7, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS);
		for (int y = -8; y <= -1; y++) b.set(9, y, 6, facing(Blocks.LADDER, Direction.NORTH));
		b.set(9, 0, 6, Blocks.DARK_OAK_TRAPDOOR);
		b.set(9, 0, 7, Blocks.DEEPSLATE_BRICKS);
		b.set(10, 1, 7, Blocks.BARREL);
		// the vault
		b.fill(-9, -8, -6, -6, -6, -6, Blocks.GOLD_BLOCK);
		b.fill(-9, -8, -5, -9, -7, -3, Blocks.GOLD_BLOCK);
		b.fill(-8, -8, 6, -4, -8, 6, Blocks.CHEST);
		b.fill(-3, -8, -1, 3, -8, 1, Blocks.POLISHED_BLACKSTONE);  // the table
		for (int x = -2; x <= 2; x += 2) { b.set(x, -8, -2, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false)); b.set(x, -8, 2, stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false)); }
		b.fill(-4, -8, 3, 4, -8, 5, Blocks.RED_CARPET);
		for (int x = -6; x <= 6; x += 6) b.chainLantern(x, -2, 0, 0, Blocks.SOUL_LANTERN);
		b.set(8, -8, -5, Blocks.BREWING_STAND);
		npcs.add(new NpcSpot(Npcs.Role.FIXER, 5, -8, -3, WEST));

		// the parking lot: a black "car" and a getaway boat-crate
		b.fill(-11, 0, 11, -7, 0, 13, Blocks.BLACK_CONCRETE);
		b.fill(-10, 1, 11, -8, 1, 13, Blocks.BLACK_CONCRETE);
		b.set(-11, 0, 11, Blocks.COAL_BLOCK); b.set(-7, 0, 11, Blocks.COAL_BLOCK); b.set(-11, 0, 13, Blocks.COAL_BLOCK); b.set(-7, 0, 13, Blocks.COAL_BLOCK);
		b.fill(-10, 1, 12, -8, 1, 12, Blocks.TINTED_GLASS);
		for (int x : new int[]{-13, 13}) b.lamp(x, 0, 14, Blocks.DARK_OAK_FENCE, 3, Blocks.LANTERN);

		List<SpotDef> spots = List.of(new SpotDef("mafia", 0, 1, 0, 21));
		return new Plan("Mafia Hideout", b, npcs, spots);
	}

	// =====================================================================
	// CINDERCREST CITADEL: a black stone fortress with fire towers and a forge
	// =====================================================================
	public static Plan cindercrest(BlockPos o) {
		Blueprint b = new Blueprint(o);
		List<NpcSpot> npcs = new ArrayList<>();
		b.level(-22, -22, 22, 24, 0, 30, 6, Blocks.BLACKSTONE, Blocks.BLACKSTONE);
		b.fill(-15, -1, -15, 15, -1, 15, Blocks.POLISHED_BLACKSTONE);
		// curtain wall with battlements
		b.walls(-17, 0, -17, 17, 7, 17, Blocks.POLISHED_BLACKSTONE_BRICKS);
		b.walls(-17, 8, -17, 17, 8, 17, Blocks.BLACKSTONE);
		for (int i = -17; i <= 17; i += 2) { b.set(i, 9, -17, Blocks.BLACKSTONE_WALL); b.set(i, 9, 17, Blocks.BLACKSTONE_WALL); b.set(-17, 9, i, Blocks.BLACKSTONE_WALL); b.set(17, 9, i, Blocks.BLACKSTONE_WALL); }
		// walkway inside the wall
		b.fill(-16, 7, -16, 16, 7, -16, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB);
		// gate (south)
		b.air(-2, 0, 17, 2, 5, 17);
		b.fill(-3, 6, 17, 3, 6, 17, Blocks.GILDED_BLACKSTONE);
		b.fill(-3, 0, 17, -3, 6, 17, Blocks.CHISELED_POLISHED_BLACKSTONE);
		b.fill(3, 0, 17, 3, 6, 17, Blocks.CHISELED_POLISHED_BLACKSTONE);
		b.fill(-2, -1, 17, 2, -1, 24, Blocks.POLISHED_BLACKSTONE_BRICKS);
		for (int z = 19; z <= 24; z += 5) { b.set(-3, 0, z, Blocks.MAGMA_BLOCK); b.set(3, 0, z, Blocks.MAGMA_BLOCK); b.set(-3, 1, z, Blocks.CAMPFIRE); b.set(3, 1, z, Blocks.CAMPFIRE); }
		// four towers with fire on top
		for (int[] c : new int[][]{{-17, -17}, {17, -17}, {-17, 17}, {17, 17}}) {
			b.tower(c[0], 0, c[1], 4, 13, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.BLACKSTONE_WALL);
			b.set(c[0], 14, c[1], Blocks.MAGMA_BLOCK);
			b.set(c[0], 15, c[1], Blocks.CAMPFIRE);
			b.set(c[0] + 4, 12, c[1], Blocks.ORANGE_BANNER);
			b.set(c[0], 1, c[1], Blocks.SHROOMLIGHT);
		}
		// the keep
		b.room(-8, 0, -12, 8, 13, 4, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.BLACKSTONE);
		b.framedWalls(-8, 1, -12, 8, 12, 4, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE);
		b.windows(-8, -12, 8, 4, 3, 4, Blocks.ORANGE_STAINED_GLASS_PANE);
		b.windows(-8, -12, 8, 4, 8, 4, Blocks.ORANGE_STAINED_GLASS_PANE);
		b.flatRoof(-8, -12, 8, 4, 13, Blocks.BLACKSTONE, Blocks.BLACKSTONE_WALL);
		b.air(-1, 1, 4, 1, 4, 4);
		b.fill(-1, 5, 4, 1, 5, 4, Blocks.GILDED_BLACKSTONE);
		// the forge inside
		b.fill(-7, 0, -11, 7, 0, -9, Blocks.MAGMA_BLOCK);
		b.set(-5, 1, -10, Blocks.LAVA_CAULDRON);
		b.set(5, 1, -10, Blocks.LAVA_CAULDRON);
		b.set(-3, 1, -11, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
		b.set(-2, 1, -11, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
		b.set(2, 1, -11, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
		b.set(3, 1, -11, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
		b.set(0, 1, -11, Blocks.ANVIL);
		b.set(-6, 1, -5, Blocks.SMITHING_TABLE);
		b.set(6, 1, -5, Blocks.ANVIL);
		b.set(6, 1, -3, Blocks.GRINDSTONE);
		for (int x = -4; x <= 4; x += 4) b.chainLantern(x, 12, -4, 2, Blocks.LANTERN);
		b.fill(0, 1, -8, 0, 1, 3, Blocks.ORANGE_CARPET);
		npcs.add(new NpcSpot(Npcs.Role.FORGEMASTER, 0, 1, -7, SOUTH));
		npcs.add(new NpcSpot(Npcs.Role.SMITH, 5, 1, -4, WEST));
		// courtyard: lines of magma and fire bowls
		for (int x = -13; x <= 13; x += 26) for (int z = -13; z <= 13; z += 6) { b.set(x, -1, z, Blocks.MAGMA_BLOCK); b.set(x, 0, z, Blocks.SOUL_CAMPFIRE); }
		for (int x = -12; x <= 12; x += 4) b.set(x, -1, 10, Blocks.SHROOMLIGHT);

		List<SpotDef> spots = List.of(new SpotDef("cindercrest", 0, 0, 0, 28));
		return new Plan("Cindercrest Citadel", b, npcs, spots);
	}

	// =====================================================================
	// BOSS COLOSSEUM: a round sand arena with rising stands and four tunnels
	// =====================================================================
	public static Plan arena(BlockPos o) {
		Blueprint b = new Blueprint(o);
		List<NpcSpot> npcs = new ArrayList<>();
		b.levelRound(0, 0, 32, 0, 26, 6, Blocks.STONE, Blocks.SMOOTH_STONE);
		b.disc(0, -1, 0, 19.5, Blocks.SAND);
		b.disc(0, -2, 0, 19.5, Blocks.SANDSTONE);
		// summoning circle in the middle
		b.disc(0, -1, 0, 4, Blocks.SMOOTH_SANDSTONE);
		b.ringBlocks(0, -1, 0, 3, 0.9, Blocks.CRYING_OBSIDIAN);
		b.set(0, -1, 0, Blocks.CHISELED_STONE_BRICKS);
		// the arena wall and the stands, going up and out
		for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d < 19.5 || d >= 28.5) continue;
			int h;
			if (d < 20.5) h = 4;                       // the wall the fighters face
			else if (d < 27.5) h = 4 + (int) (d - 20.5); // stands
			else h = 13;                               // outer wall
			b.fill(x, 0, z, x, h - 1, z, d < 20.5 ? Blocks.STONE_BRICKS : d >= 27.5 ? Blocks.STONE_BRICKS : Blocks.SMOOTH_STONE);
			if (d >= 20.5 && d < 27.5) b.set(x, h - 1, z, (x * 7 + z * 3) % 5 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
			if (d >= 27.5 && (x + z) % 2 == 0) b.set(x, 13, z, Blocks.STONE_BRICK_WALL);
		}
		b.ringBlocks(0, 4, 0, 19.5, 1, Blocks.STONE_BRICK_WALL);  // railing around the pit
		// four tunnels in
		for (Direction d : Direction.Plane.HORIZONTAL) {
			for (int r = 19; r <= 29; r++) for (int w = -1; w <= 1; w++) {
				int x = d.getStepX() * r + d.getStepZ() * w, z = d.getStepZ() * r + d.getStepX() * w;
				b.fill(x, 0, z, x, 2, z, Blocks.AIR);
				b.set(x, -1, z, Blocks.STONE_BRICKS);
			}
			int lx = d.getStepX() * 22, lz = d.getStepZ() * 22;
			b.set(lx + d.getStepZ() * 2, 2, lz + d.getStepX() * 2, Blocks.SOUL_LANTERN);
			b.set(lx - d.getStepZ() * 2, 2, lz - d.getStepX() * 2, Blocks.SOUL_LANTERN);
		}
		// tall pillars with fire around the outside
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * 2 * i / 8 + Math.PI / 8;
			int x = (int) Math.round(Math.cos(a) * 30), z = (int) Math.round(Math.sin(a) * 30);
			b.fill(x, 0, z, x, 14, z, Blocks.QUARTZ_PILLAR);
			b.set(x, 15, z, Blocks.SOUL_CAMPFIRE);
		}
		// banners of all three factions above the north stand
		b.set(-4, 14, -28, Blocks.BLUE_BANNER);
		b.set(0, 14, -28, Blocks.ORANGE_BANNER);
		b.set(4, 14, -28, Blocks.RED_BANNER);
		npcs.add(new NpcSpot(Npcs.Role.ARENA_MASTER, 4, 0, 31, NORTH));
		List<SpotDef> spots = List.of(new SpotDef("arena", 0, 0, 0, 19), new SpotDef("arena_area", 0, 0, 0, 33));
		return new Plan("Boss Colosseum", b, npcs, spots);
	}
}
