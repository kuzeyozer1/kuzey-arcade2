package dev.kuzey.freeplay.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Run something a few ticks from now (warning circles before a meteor lands, countdowns...). */
public final class Later {
	private Later() {}

	private record Job(long at, Runnable run) {}

	private static final List<Job> JOBS = new ArrayList<>();
	private static long now;

	public static void run(int ticks, Runnable r) { JOBS.add(new Job(now + Math.max(1, ticks), r)); }

	public static void tick() {
		now++;
		if (JOBS.isEmpty()) return;
		List<Job> due = new ArrayList<>();
		for (Iterator<Job> it = JOBS.iterator(); it.hasNext(); ) { Job j = it.next(); if (j.at <= now) { due.add(j); it.remove(); } }
		for (Job j : due) {
			try { j.run.run(); } catch (Exception e) { dev.kuzey.freeplay.FreePlay.LOG.error("Delayed task failed", e); }
		}
	}

	public static void clear() { JOBS.clear(); }
}
