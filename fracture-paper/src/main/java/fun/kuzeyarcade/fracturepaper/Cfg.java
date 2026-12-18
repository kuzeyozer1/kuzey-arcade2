package fun.kuzeyarcade.fracturepaper;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/** Numbers from config.yml. */
public final class Cfg {
    private Cfg() {}
    public static String serverName = "Fracture SMP";
    public static long startCoins = 100, coinsPerKill = 25, coinsPerMob = 1;
    public static int startHearts = 10, maxHearts = 20, lastLifeLives = 3;
    public static boolean naturalDeathCosts = false;
    public static int randomItemSeconds = 60, bountyTargetMinutes = 15, glitchRerollMinutes = 30, maceWindSeconds = 45, orbitalCoreMinutes = 10;
    public static int claimFreeChunks = 9, claimChunkPrice = 300, clanMax = 10, clanCost = 250;
    public static int auctionMax = 6, auctionTax = 5, veinMax = 64, timberMax = 160;
    public static int maxHomes = 3, spawnProtect = 1;
    public static List<String> rules = List.of();

    public static void load(FileConfiguration c) {
        serverName = c.getString("server-name", serverName);
        startCoins = c.getLong("coins.start", 100);
        coinsPerKill = c.getLong("coins.player-kill", 25);
        coinsPerMob = c.getLong("coins.hostile-mob", 1);
        startHearts = c.getInt("lifesteal.start-hearts", 10);
        maxHearts = c.getInt("lifesteal.max-hearts", 20);
        naturalDeathCosts = c.getBoolean("lifesteal.natural-death-costs-heart", false);
        lastLifeLives = c.getInt("last-life.lives", 3);
        randomItemSeconds = c.getInt("modes.random-item-seconds", 60);
        bountyTargetMinutes = c.getInt("modes.bounty-target-minutes", 15);
        glitchRerollMinutes = c.getInt("modes.glitch-reroll-minutes", 30);
        maceWindSeconds = c.getInt("modes.mace-wind-charge-seconds", 45);
        orbitalCoreMinutes = c.getInt("modes.orbital-core-minutes", 10);
        claimFreeChunks = c.getInt("claims.free-chunks", 9);
        claimChunkPrice = c.getInt("claims.chunk-price", 300);
        spawnProtect = c.getInt("claims.spawn-protect-chunks", 1);
        clanMax = c.getInt("clans.max-members", 10);
        clanCost = c.getInt("clans.create-cost", 250);
        auctionMax = c.getInt("auction.max-listings", 6);
        auctionTax = c.getInt("auction.tax-percent", 5);
        veinMax = c.getInt("vein-miner.max-blocks", 64);
        timberMax = c.getInt("timber.max-logs", 160);
        maxHomes = c.getInt("homes.max", 3);
        rules = c.getStringList("rules");
    }
}
