package dev.kuzey.freeplay.build;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.npc.Npcs;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Puts the mod's buildings into the world: works out where they go, flattens the ground and queues the blocks.
 * Town goes at world spawn; the three faction bases and the Colosseum go around it.
 */
public class Builder {
	public static final int DISTANCE = 110;

	/** Every building: its name for commands, how to make its plan, and where it goes compared to the town. */
	public record Entry(String id, Function<BlockPos, Structures.Plan> plan, int dx, int dz) {}

	public static final Map<String, Entry> ALL = new LinkedHashMap<>();
	static {
		add(new Entry("town", Structures::town, 0, 0));
		add(new Entry("law", Structures::law, DISTANCE, 0));
		add(new Entry("mafia", Structures::mafia, -DISTANCE, 0));
		add(new Entry("cindercrest", Structures::cindercrest, 0, DISTANCE));
		add(new Entry("arena", Structures::arena, 0, -DISTANCE));
	}

	private static void add(Entry e) { ALL.put(e.id, e); }

	private final BuildQueue queue = new BuildQueue();

	public BuildQueue queue() { return queue; }

	/** The middle of the town: world spawn. */
	public BlockPos townCenter(ServerLevel level) { return level.getRespawnData().pos(); }

	/** A height for a building: the middle value of a few samples, so one tree or hole doesn't ruin it. */
	public static int groundY(ServerLevel level, int cx, int cz, int r) {
		int[] ys = new int[9];
		int i = 0;
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
			ys[i++] = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx * r, cz + dz * r);
		Arrays.sort(ys);
		int y = ys[4];
		return Math.max(level.getSeaLevel(), Math.min(y, level.getMaxY() - 40));
	}

	/** Build one thing at an exact spot (a player's position) or, if at is null, at its usual place. */
	public boolean build(MinecraftServer server, String id, BlockPos at) {
		Entry e = ALL.get(id);
		if (e == null) return false;
		ServerLevel level = server.overworld();
		BlockPos origin;
		if (at != null) origin = at;
		else {
			BlockPos c = townCenter(level);
			int x = c.getX() + e.dx, z = c.getZ() + e.dz;
			origin = new BlockPos(x, groundY(level, x, z, 14), z);
		}
		Structures.Plan plan = e.plan.apply(origin);
		for (Structures.SpotDef s : plan.spots())
			FreePlay.spots().set(s.name(), level.dimension().identifier().toString(), origin.offset(s.x(), s.y(), s.z()), s.radius(), true);
		queue.add(plan.name(), level, plan.bp(), () -> {
			int made = 0;
			for (Structures.NpcSpot n : plan.npcs()) if (Npcs.spawn(level, origin.offset(n.x(), n.y(), n.z()), n.role(), n.yaw()) != null) made++;
			FreePlay.LOG.info("Placed {} NPCs at the {}", made, plan.name());
		});
		Txt.all(server, "&e🏗 Building the &f" + plan.name() + " &eat " + origin.getX() + " " + origin.getY() + " " + origin.getZ() + "&e. This takes a moment.");
		return true;
	}

	public void buildAll(MinecraftServer server) {
		for (String id : ALL.keySet()) build(server, id, null);
		FreePlay.data().structuresBuilt = true;
		FreePlay.data().markDirty();
	}

	/**
	 * First start: only build in a brand-new world. A world that has been played a lot (like a downloaded
	 * recreation map) is left alone, and admins are told to use /freeplay setspot instead.
	 */
	public void firstStart(MinecraftServer server) {
		var d = FreePlay.data();
		if (d.structuresBuilt || !d.spots.isEmpty()) return;
		long age = server.overworld().getGameTime();
		if (d.autoBuild && age < 20 * 60 * 5) {
			FreePlay.LOG.info("New world: building Free Town and the faction bases");
			buildAll(server);
		} else {
			d.structuresBuilt = true; // don't ask again
			d.markDirty();
			FreePlay.LOG.info("This world isn't new, so nothing was built. Use /freeplay build all, or /freeplay setspot in your map.");
		}
	}
}
