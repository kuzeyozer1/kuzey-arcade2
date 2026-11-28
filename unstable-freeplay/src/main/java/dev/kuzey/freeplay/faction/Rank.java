package dev.kuzey.freeplay.faction;

/** Ranks go up with faction points (from quests, bounties, bosses and wars). */
public enum Rank {
	RECRUIT("Recruit", 0, 2),
	MEMBER("Member", 50, 4),
	CAPTAIN("Captain", 200, 8),
	GENERAL("General", 500, 14),
	LEGEND("Legend", 1200, 24);

	public final String display;
	public final int points, maxClaims;

	Rank(String display, int points, int maxClaims) { this.display = display; this.points = points; this.maxClaims = maxClaims; }

	public static Rank of(int points) {
		Rank r = RECRUIT;
		for (Rank k : values()) if (points >= k.points) r = k;
		return r;
	}

	public Rank next() { return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null; }

	/** Captains and up can declare wars and unclaim faction land. */
	public boolean canLead() { return ordinal() >= CAPTAIN.ordinal(); }
}
