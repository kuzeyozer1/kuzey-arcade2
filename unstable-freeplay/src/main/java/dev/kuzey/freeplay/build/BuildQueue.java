package dev.kuzey.freeplay.build;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Places blocks a few thousand per tick so building a whole town doesn't freeze the server.
 * Each job is a list of blocks plus something to do when it's finished (spawn NPCs, say "done").
 */
public class BuildQueue {
	public static final int BLOCKS_PER_TICK = 3000;

	static final class Job {
		final String name;
		final ServerLevel level;
		final long[] pos;
		final BlockState[] states;
		final int size;
		final Runnable whenDone;
		int at;

		Job(String name, ServerLevel level, Blueprint bp, Runnable whenDone) {
			this.name = name; this.level = level; this.whenDone = whenDone;
			this.size = bp.size();
			this.pos = bp.positions();
			this.states = bp.states();
		}
	}

	private final Deque<Job> jobs = new ArrayDeque<>();
	private long lastReport;

	public void add(String name, ServerLevel level, Blueprint bp, Runnable whenDone) {
		jobs.add(new Job(name, level, bp, whenDone));
		FreePlay.LOG.info("Queued build '{}' with {} blocks", name, bp.size());
	}

	public boolean busy() { return !jobs.isEmpty(); }

	public int waiting() { return jobs.size(); }

	public void tick(MinecraftServer server) {
		int budget = BLOCKS_PER_TICK;
		while (budget > 0 && !jobs.isEmpty()) {
			Job j = jobs.peek();
			BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
			while (budget > 0 && j.at < j.size) {
				m.set(BlockPos.getX(j.pos[j.at]), BlockPos.getY(j.pos[j.at]), BlockPos.getZ(j.pos[j.at]));
				BlockState s = j.states[j.at];
				if (j.level.getBlockState(m) != s) j.level.setBlock(m, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				j.at++;
				budget--;
			}
			if (j.at >= j.size) {
				jobs.poll();
				try { if (j.whenDone != null) j.whenDone.run(); } catch (Exception e) { FreePlay.LOG.error("After-build step failed for " + j.name, e); }
				Txt.all(server, "&a🏗 Finished building the &f" + j.name + "&a.");
				FreePlay.LOG.info("Finished building {} ({} blocks)", j.name, j.size);
			} else if (System.currentTimeMillis() - lastReport > 4000) {
				lastReport = System.currentTimeMillis();
				for (var p : server.getPlayerList().getPlayers()) if (FreePlay.isAdmin(p)) Txt.bar(p, "&eBuilding " + j.name + ": " + (j.at * 100 / j.size) + "%" + (jobs.size() > 1 ? " &7(+" + (jobs.size() - 1) + " more)" : ""));
			}
		}
	}

	public void clear() { jobs.clear(); }
}
