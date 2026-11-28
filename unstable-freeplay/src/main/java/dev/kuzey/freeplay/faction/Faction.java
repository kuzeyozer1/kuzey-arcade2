package dev.kuzey.freeplay.faction;

import net.minecraft.ChatFormatting;

/** The groups you can belong to. FREE means no faction. */
public enum Faction {
	LAW("The LAW", "LAW", ChatFormatting.BLUE, "&9", "Keep order: arrest wanted players and collect bounties.",
			"Resistance in your own land"),
	MAFIA("The Mafia", "MAFIA", ChatFormatting.DARK_RED, "&4", "Run the black market and take bribes. Crime pays... sometimes.",
			"Speed in your own land"),
	CINDERCREST("Cindercrest", "CINDER", ChatFormatting.GOLD, "&6", "The rising kingdom of fire. Build the biggest army in the land.",
			"Fire Resistance in your own land"),
	FREE("Free", "FREE", ChatFormatting.GRAY, "&7", "No faction. Go wherever you like.", "None");

	public final String display, tag, color, motto, perk;
	public final ChatFormatting format;

	Faction(String display, String tag, ChatFormatting format, String color, String motto, String perk) {
		this.display = display; this.tag = tag; this.format = format; this.color = color; this.motto = motto; this.perk = perk;
	}

	public boolean real() { return this != FREE; }

	public static Faction parse(String s) {
		if (s == null) return FREE;
		switch (s.toLowerCase()) {
			case "law": case "the_law": return LAW;
			case "mafia": return MAFIA;
			case "cindercrest": case "cinder": return CINDERCREST;
			case "free": case "none": return FREE;
			default:
				try { return valueOf(s.toUpperCase()); } catch (IllegalArgumentException e) { return null; }
		}
	}
}
