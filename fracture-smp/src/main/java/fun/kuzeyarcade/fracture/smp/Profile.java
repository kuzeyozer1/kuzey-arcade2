package fun.kuzeyarcade.fracture.smp;

import java.util.*;

/** Everything the mod remembers about one player (saved in the world's fracture-smp-data.json). */
public class Profile {
    public String name = "";
    public long coins = 0;
    public long coinsEarned = 0;

    // kits: kit id -> time it was last claimed (ms)
    public Map<String, Long> kitUsed = new HashMap<>();

    // daily reward + quests
    public int dailyStreak = 0;
    public long lastDaily = 0;
    public String questDay = "";
    public List<Quest> quests = new ArrayList<>();
    public int questsDone = 0;

    // achievements + cosmetics
    public Set<String> achievements = new TreeSet<>();
    public Set<String> owned = new TreeSet<>();
    public String trail = "", killEffect = "", title = "", chatColor = "";
    public Map<String, Boolean> settings = new HashMap<>();

    // modes
    public int hearts = -1;          // lifesteal (-1 = not set yet)
    public int lives = -1;           // last life
    public boolean eliminated = false;
    public String gem = "";
    public int gemEnergy = 3;
    public String glitch = "";
    public long glitchRolled = 0;
    public String element = "";
    public String powerSource = "";  // which power R/V use when several power modes are on
    public Map<String, Long> cooldowns = new HashMap<>();
    public Set<String> trusts = new TreeSet<>();
    public String bountyTarget = "";
    public int streak = 0;
    public int bestStreak = 0;

    // server plugins
    public int extraClaims = 0;
    public Map<String, Integer> crateKeys = new HashMap<>();
    public long lastFreeKey = 0;
    public int crateSeq = 0;
    public String lastCrate = "";
    public int lastCrateIndex = 0;
    public boolean gotJournal = false;

    // progress counters for quests and achievements
    public long blocksMined = 0, mobKills = 0;
    public double walked = 0;

    public static class Quest {
        public String id = "";
        public int progress = 0, goal = 1;
        public long reward = 0;
        public boolean claimed = false;
        public Quest() {}
        public Quest(String id, int goal, long reward) { this.id = id; this.goal = goal; this.reward = reward; }
    }

    public boolean setting(String key) {
        Boolean b = settings.get(key);
        if (b != null) return b;
        return !key.equals("privateProfile"); // everything on by default, except a private profile
    }
}
