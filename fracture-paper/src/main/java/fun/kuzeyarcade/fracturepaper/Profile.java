package fun.kuzeyarcade.fracturepaper;

import java.util.*;

/** Everything saved about one player. */
public class Profile {
    public String name = "";
    public long coins = -1;
    public int hearts = -1, lives = -1;
    public boolean eliminated;
    // powers
    public String gem = "", glitch = "", element = "", powerSource = "";
    public int gemEnergy = 3;
    public long glitchRolled;
    public Map<String, Long> cooldowns = new HashMap<>();
    public boolean fKey = true;
    // social
    public Set<String> trusts = new HashSet<>();
    public String title = "";
    // economy
    public Map<String, Long> kitUsed = new HashMap<>();
    public long lastDaily;
    public int dailyStreak;
    public long questDay;
    public List<Quest> quests = new ArrayList<>();
    public Set<String> achievements = new HashSet<>();
    public long bounty;
    public String bountyTarget = "";
    public int streak, kills, deaths, mobKills;
    public long blocksMined, walked;
    // plugins
    public int extraClaims;
    public Map<String, Integer> crateKeys = new HashMap<>();
    public long lastFreeKey;
    public boolean gotJournal;
    public Map<String, String> homes = new LinkedHashMap<>();
    /** Items waiting for this player (expired auction listings), as base64. */
    public List<String> mail = new ArrayList<>();
    public long mailCoins;

    public static class Quest {
        public String id; public int goal, progress; public long reward; public boolean done;
        public Quest() {}
        public Quest(String id, int goal, long reward) { this.id = id; this.goal = goal; this.reward = reward; }
    }

    public int keys(String crate) { return crateKeys.getOrDefault(crate, 0); }
}
