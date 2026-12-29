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

    // ---- Far Lands and Underworld ----
    /** If false, only operators can use /farlands and /underworld. */
    public boolean worldTravelForEveryone = true;
    /** Like in the videos: in the Underworld only the Soul Keepers (and ops) can break or place blocks. */
    public boolean underworldOnlySoulKeepersBuild = true;

    // ---- Bots ----
    public boolean botsEnabled = true;
    public boolean botsForEveryone = true;
    public int botLimitPerPlayer = 3;
    public int botLimitTotal = 60;
    /** /bot battle: the most bots on each side (battle bots don't count toward the limits above). */
    public int battleMaxPerSide = 40;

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

    // ---- Coins ----
    public boolean coinsEnabled = true;
    public int startingCoins = 100;
    public int coinsPerPlayerKill = 25;
    public int coinsPerBotKill = 8;
    public int coinsPerEventWin = 100;

    // ---- Kits ----
    public boolean kitsEnabled = true;
    /** Off = only operators can claim kits. */
    public boolean kitsForEveryone = true;
    /** Claiming a kit clears your inventory first, so you get exactly the kit. */
    public boolean kitsReplaceInventory = true;

    // ---- World Edit and staff tools (operators only) ----
    public boolean worldEditEnabled = true;
    /** The biggest edit allowed at once, so the server never freezes. */
    public int worldEditMaxBlocks = 200000;
    public boolean griefLogEnabled = true;
    /** How many block changes the grief log keeps in memory (all of them are also written to grief-log.txt). */
    public int griefLogMemory = 100000;

    // ---- Lag stopper ----
    /** Bots far from players sleep, bots re-plan paths less often, and everything slows down when the server is busy. */
    public boolean lagStopper = true;
    /** At most this many bots think at once (the ones nearest to players); the rest wait. */
    public int lagMaxAwakeBots = 30;

    // ---- SMP modes (any mix can be on) ----
    public java.util.Set<String> modes = new java.util.TreeSet<>();
    public int lifestealStartHearts = 10;
    public int lifestealMaxHearts = 20;
    /** Lose a heart when you die to anything, not only to players. */
    public boolean lifestealNaturalDeath = false;
    public int lastLifeLives = 3;
    public int randomItemSeconds = 60;
    public int bountyTargetMinutes = 15;
    public int glitchRerollMinutes = 30;
    public int maceWindChargeSeconds = 45;

    // ---- Server plugins (every plugin is on unless it is listed here) ----
    public java.util.Set<String> pluginsOff = new java.util.TreeSet<>();
    public int claimFreeChunks = 9;
    public int claimChunkPrice = 300;
    public int clanMaxMembers = 10;
    public int clanCreateCost = 250;
    public int auctionMaxListings = 6;
    public int auctionTaxPercent = 5;
    public int veinMinerMax = 64;
    public int timberMax = 160;

    // ---- Info tab ----
    public String serverName = "Fracture SMP";
    public java.util.List<String> rules = new java.util.ArrayList<>(java.util.List.of(
        "Be kind in chat. No slurs or bullying.",
        "No cheats, x-ray or hacked clients.",
        "Combat logging kills you. Finish your fights.",
        "Don't grief spawn. Orbitals can't hit it anyway.",
        "Have fun and make history!"));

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
