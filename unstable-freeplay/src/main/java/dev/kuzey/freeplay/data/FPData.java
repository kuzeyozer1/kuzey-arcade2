package dev.kuzey.freeplay.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.faction.Faction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Everything the mod remembers, saved as one JSON file in the world folder (unstable_freeplay.json).
 * Plain fields so it is easy to read and to fix by hand if something goes wrong.
 */
public class FPData {
	/** One player. */
	public static class PlayerRec {
		public String name = "";
		public Faction faction = Faction.FREE;
		public int points;          // faction points: ranks go up with these
		public int coins = 50;      // everyone starts with 50 coins
		public int wanted;          // 0..5 stars
		public long wantedDecayAt;  // world time (ms) when one star goes away
		public long jailUntil;      // ms; 0 = free
		public int bounty;          // coins for whoever knocks this player out (/bounty)
		public String jailReason = "";
		public int kills, deaths, arrests, bossKills, questsDone;
		public boolean guideGiven;
		public boolean factionChat;
		public long lastFactionChange;
		public String dailyDay = "";             // the day the daily quests are for
		public List<Quest> daily = new ArrayList<>();
		public int story;                        // story chapter (0..STORY_LENGTH)
		public Map<String, Integer> storyProgress = new HashMap<>();
		public Set<String> visited = new HashSet<>();
		public Map<String, Long> cooldowns = new HashMap<>();
		// ----- 1.1: daily reward, jobs, homes -----
		public String lastDaily = "";            // the day the daily reward was last claimed
		public int dailyStreak;                  // 1..7, then starts again
		public String job = "";                  // MINER, LUMBERJACK, FARMER, HUNTER or "" for none
		public long jobChangedAt;
		public Map<String, Integer> jobXp = new HashMap<>();
		public double jobPending;                // coins earned but not paid yet (paid in whole coins)
		public Map<String, Spot> homes = new LinkedHashMap<>();
	}

	/** A quest the player is doing. */
	public static class Quest {
		public String type;   // KILL, MINE, DELIVER, VISIT, BOSS, ARREST, WAR_KILL
		public String target; // what: a mob id, a block group, an item id, a spot name...
		public int need, have;
		public int coins, points;
		public boolean done, claimed;
		public String text;
	}

	/** A claimed chunk. */
	public static class Claim {
		public Faction faction;
		public String by;
		public long at;
	}

	/** A named place: either built by the mod, or set with /freeplay setspot in a downloaded map. */
	public static class Spot {
		public String dim = "minecraft:overworld";
		public int x, y, z;
		public int radius = 20;
		public boolean builtByMod;
	}

	/** A war between two factions. */
	public static class War {
		public Faction a, b;
		public long endsAt;
		public int scoreA, scoreB;
	}

	public Map<UUID, PlayerRec> players = new HashMap<>();
	public Map<String, Claim> claims = new HashMap<>();      // "dimension|chunkX|chunkZ"
	public Map<String, Spot> spots = new HashMap<>();        // town, law, mafia, cindercrest, arena, jail...
	public List<War> wars = new ArrayList<>();
	public Map<Faction, Integer> factionBank = new EnumMap<>(Faction.class);
	public boolean structuresBuilt;
	public boolean autoBuild = true;
	public boolean worldBossEvents = true;
	public boolean pvpCrimes = true;
	public boolean botHunters = true;
	public boolean events = true;          // supply drops and gold rush every 20-30 minutes
	public boolean installVexKits = true; // copy the built-in kits into vexbot_kits when VexBot is installed     // LAW bounty hunters (VexBot bots or kit mobs)
	public int version = 1;

	// ----- saving and loading -----
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private transient Path file;
	private transient boolean dirty;

	public static FPData load(MinecraftServer server) {
		Path f = server.getWorldPath(LevelResource.ROOT).resolve("unstable_freeplay.json");
		FPData d = null;
		if (Files.exists(f)) {
			try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
				d = GSON.fromJson(r, new TypeToken<FPData>() {}.getType());
			} catch (Exception e) {
				FreePlay.LOG.error("Could not read unstable_freeplay.json, keeping a backup and starting fresh", e);
				try { Files.copy(f, f.resolveSibling("unstable_freeplay.broken.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (IOException ignored) { }
			}
		}
		if (d == null) d = new FPData();
		d.fixNulls();
		d.file = f;
		return d;
	}

	/** Older saves (or a hand-edited file) may be missing things. */
	private void fixNulls() {
		if (players == null) players = new HashMap<>();
		if (claims == null) claims = new HashMap<>();
		if (spots == null) spots = new HashMap<>();
		if (wars == null) wars = new ArrayList<>();
		if (factionBank == null) factionBank = new EnumMap<>(Faction.class);
		for (PlayerRec p : players.values()) {
			if (p.faction == null) p.faction = Faction.FREE;
			if (p.daily == null) p.daily = new ArrayList<>();
			if (p.storyProgress == null) p.storyProgress = new HashMap<>();
			if (p.visited == null) p.visited = new HashSet<>();
			if (p.cooldowns == null) p.cooldowns = new HashMap<>();
			if (p.dailyDay == null) p.dailyDay = "";
			if (p.lastDaily == null) p.lastDaily = "";
			if (p.job == null) p.job = "";
			if (p.jobXp == null) p.jobXp = new HashMap<>();
			if (p.homes == null) p.homes = new LinkedHashMap<>();
		}
		claims.values().removeIf(c -> c == null || c.faction == null);
		wars.removeIf(w -> w == null || w.a == null || w.b == null);
	}

	public void markDirty() { dirty = true; }

	public void save(boolean force) {
		if (!dirty && !force) return;
		try {
			Path tmp = file.resolveSibling("unstable_freeplay.json.tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) { GSON.toJson(this, w); }
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			dirty = false;
		} catch (Exception e) {
			FreePlay.LOG.error("Could not save unstable_freeplay.json", e);
		}
	}

	// ----- players -----
	public PlayerRec player(UUID id) { markDirty(); return players.computeIfAbsent(id, k -> new PlayerRec()); }

	public List<Map.Entry<UUID, PlayerRec>> members(Faction f) {
		List<Map.Entry<UUID, PlayerRec>> out = new ArrayList<>();
		for (Map.Entry<UUID, PlayerRec> e : players.entrySet()) if (e.getValue().faction == f) out.add(e);
		return out;
	}

	public int bank(Faction f) { return factionBank.getOrDefault(f, 0); }

	public void addBank(Faction f, int n) { factionBank.merge(f, n, Integer::sum); markDirty(); }
}
