package dev.kuzey.freeplay.boss;

import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.List;
import java.util.Locale;

/** The four bosses. Each one is a normal mob made huge and strong, with its own powers (see BossManager). */
public enum BossType {
	EMBER_TYRANT("&6&lThe Ember Tyrant", EntityType.WITHER_SKELETON, 400, 2.2, 14, 12, 0.30, BossEvent.BossBarColor.YELLOW,
		250, 60, "Drops Cinder Shards and maybe an Ember Blade.",
		List.of("Fire Ring: burns everyone close", "Meteor Rain: watch for warning circles", "Phase 2: calls Blaze guards")),
	ENFORCER("&9&lThe Enforcer", EntityType.VINDICATOR, 360, 2.0, 12, 16, 0.34, BossEvent.BossBarColor.BLUE,
		250, 60, "Drops handcuffs, a Law Baton or a Rally Horn.",
		List.of("Charge: runs you down", "Lockdown: slows everyone near", "Phase 2: calls Deputies")),
	DON("&4&lThe Don", EntityType.PIGLIN_BRUTE, 340, 1.8, 13, 10, 0.33, BossEvent.BossBarColor.RED,
		300, 60, "Drops Coin Bags and maybe a Shadow Dagger.",
		List.of("Hitmen: calls bodyguards", "Gold Rain: falling gold hurts", "Vanish: disappears and strikes from behind", "Phase 2: steals coins with each hit")),
	UNSTABLE("&5&lTHE UNSTABLE", EntityType.HUSK, 1400, 4.0, 22, 20, 0.30, BossEvent.BossBarColor.PURPLE,
		1000, 200, "Always drops the Unstable Core.",
		List.of("Shockwave: throws everyone back", "Void Pull: drags you in", "Storm: lightning strikes", "Phase 2: gets angry and fast", "Phase 3: blinks around the arena"));

	public final String title;
	public final EntityType<? extends Mob> entity;
	public final double health, scale, damage, armor, speed;
	public final BossEvent.BossBarColor color;
	public final int coins, points;
	public final String hint;
	public final List<String> powers;

	BossType(String title, EntityType<? extends Mob> entity, double health, double scale, double damage, double armor, double speed,
			BossEvent.BossBarColor color, int coins, int points, String hint, List<String> powers) {
		this.title = title; this.entity = entity; this.health = health; this.scale = scale; this.damage = damage; this.armor = armor;
		this.speed = speed; this.color = color; this.coins = coins; this.points = points; this.hint = hint; this.powers = powers;
	}

	public String id() { return name().toLowerCase(Locale.ROOT); }

	public String tag() { return "usmp_boss_" + id(); }

	public static BossType parse(String s) {
		for (BossType t : values()) if (t.id().equalsIgnoreCase(s) || t.name().replace("_", "").equalsIgnoreCase(s)) return t;
		return switch (s.toLowerCase(Locale.ROOT)) { case "tyrant", "ember" -> EMBER_TYRANT; case "enforcer" -> ENFORCER; case "don" -> DON; case "unstable" -> UNSTABLE; default -> null; };
	}
}
