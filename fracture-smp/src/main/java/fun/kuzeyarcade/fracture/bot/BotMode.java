package fun.kuzeyarcade.fracture.bot;

public enum BotMode {
    /** Fights the nearest player (classic PvP bot). */
    FIGHT,
    /** Follows a player and protects them. */
    FOLLOW,
    /** Holds a spot and attacks anything hostile nearby. */
    GUARD,
    /** Only goes after one target. */
    ATTACK,
    /** Stands completely still. */
    FREEZE,
    /** Peaceful: wanders, only fights back. */
    IDLE,
    /** Building a schematic. */
    BUILD
}
