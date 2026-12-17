package fun.kuzeyarcade.fracture.bot;

/** How strong a bot fights. Hard bots strafe, crit and chase with pearls, like a real player. */
public enum BotDifficulty {
    EASY(20, 0.27, 0.6f, 14, 0.0f, false, false, 0, false, "iron_sword", "none"),
    NORMAL(20, 0.30, 0.85f, 6, 0.35f, false, false, 1, false, "iron_sword", "iron"),
    HARD(20, 0.32, 1.0f, 2, 0.8f, true, true, 3, false, "diamond_sword", "diamond"),
    INSANE(24, 0.34, 1.2f, 0, 1.0f, true, true, 5, true, "netherite_sword", "netherite");

    public final double health, speed;
    public final float damageMult, critChance;
    public final int reaction, gapples;
    public final boolean strafe, pearls, totem;
    public final String weapon, armor;

    BotDifficulty(double health, double speed, float damageMult, int reaction, float critChance, boolean strafe, boolean pearls,
                  int gapples, boolean totem, String weapon, String armor) {
        this.health = health; this.speed = speed; this.damageMult = damageMult; this.reaction = reaction; this.critChance = critChance;
        this.strafe = strafe; this.pearls = pearls; this.gapples = gapples; this.totem = totem; this.weapon = weapon; this.armor = armor;
    }

    public static BotDifficulty parse(String s) {
        for (BotDifficulty d : values()) if (d.name().equalsIgnoreCase(s)) return d;
        return null;
    }
}
