package fun.kuzeyarcade.fracture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Server settings, saved as config/fracture-smp.json. Admins can change most of them in game. */
public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config I = new Config();

    // ---- Orbitals ----
    public boolean orbitalsEnabled = true;
    /** If false, only operators can fire orbitals. */
    public boolean orbitalsForEveryone = true;
    public int orbitalCooldownSeconds = 60;
    /** Hard cap on TNT per strike so the server never lags out. */
    public int maxTntPerStrike = 160;
    public int orbitalRange = 320;
    public boolean orbitalBlockDamage = true;
    /** No strikes within this many blocks of world spawn (0 = off). */
    public int spawnProtectionRadius = 48;
    /** Wardens from the Mob Cannon need operator. */
    public boolean wardenNeedsOp = true;

    // ---- Bots ----
    public boolean botsEnabled = true;
    public boolean botsForEveryone = true;
    public int botLimitPerPlayer = 3;
    public int botLimitTotal = 60;

    // ---- Server rules ----
    public boolean combatLogEnabled = true;
    public int combatTagSeconds = 15;
    public boolean deathChestEnabled = true;
    public boolean homesEnabled = true;
    public int maxHomes = 5;
    public boolean tpaEnabled = true;
    public int teleportDelaySeconds = 3;

    // ---- World ----
    public boolean outpostsEnabled = true;
    /** The "Far Lands" zone: outposts only appear this far from 0,0. */
    public int outpostMinDistance = 1500;
    /** 1 in N chunks (far enough out) tries to spawn an outpost. */
    public int outpostRarity = 160;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("fracture-smp.json"); }

    public static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                Config c = GSON.fromJson(Files.readString(f), Config.class);
                if (c != null) I = c;
            }
            save();
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not read fracture-smp.json, using defaults", e);
        }
    }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(I)); }
        catch (Exception e) { FractureSMP.LOG.error("Could not save fracture-smp.json", e); }
    }

    public static Gson gson() { return GSON; }
}
