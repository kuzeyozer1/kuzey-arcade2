package fun.kuzeyarcade.fracture.bot;

import java.util.ArrayList;
import java.util.List;

/**
 * Playstyles a bot can fight with. AUTO means: use whatever the bot's kit gives it
 * (a Wemmbu kit has an elytra, rockets and a mace, so a Wemmbu bot flies and smashes).
 * Picking a style also hands the bot the items that style needs.
 */
public enum BotStyle {
    AUTO("auto", "Uses whatever its kit gives it"),
    ELYTRA_MACE("elytra_mace", "Rockets up on an elytra, dives and smashes you with a mace"),
    WIND_GLIDER("wind_glider", "Launches with a wind charge, then glides down for a mace smash (no rockets)"),
    WIND_BULLY("wind_bully", "Throws wind charges that knock you into the air"),
    SHIELD("shield", "Blocks your hits and arrows with a shield, then hits back"),
    SHIELD_BREAKER("shield_breaker", "Switches to an axe to break your shield"),
    COMBO("combo", "W-taps for big knockback and hits you again while you are in the air"),
    TRIDENT("trident", "Throws tridents from far away (and riptides in water or rain)"),
    POTIONS("potions", "Splashes healing and strength potions, and throws bad potions at you"),
    COBWEB("cobweb", "Traps you in cobwebs, then crits you (and cuts its way out of webs)"),
    WATER_CLUTCH("water_clutch", "Saves itself from big falls and fire with a water bucket"),
    PEARL_ESCAPE("pearl_escape", "Pearls away when it is low, heals, then comes back"),
    EVERYTHING("everything", "All the playstyles at once");

    public final String id, about;

    BotStyle(String id, String about) { this.id = id; this.about = about; }

    public static BotStyle parse(String s) {
        if (s == null) return null;
        for (BotStyle b : values()) if (b.id.equalsIgnoreCase(s) || b.name().equalsIgnoreCase(s)) return b;
        return null;
    }

    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (BotStyle b : values()) out.add(b.id);
        return out;
    }
}
