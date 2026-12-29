package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import net.minecraft.entity.Entity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Everything the mod remembers about a world. Saved as fracture-smp-data.json inside the world folder. */
public class Data {
    public static Data I = new Data();
    private static Path path;

    public static class Loc {
        public String dim = "minecraft:overworld";
        public double x, y, z;
        public float yaw, pitch;
        public Loc() {}
        public Loc(String dim, double x, double y, double z, float yaw, float pitch) {
            this.dim = dim; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }
        public static Loc of(Entity e) {
            return new Loc(e.getEntityWorld().getRegistryKey().getValue().toString(), e.getX(), e.getY(), e.getZ(), e.getYaw(), e.getPitch());
        }
        public ServerWorld world(MinecraftServer server) {
            Identifier id = Identifier.tryParse(dim);
            if (id == null) return server.getOverworld();
            ServerWorld w = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
            return w == null ? server.getOverworld() : w;
        }
        public String pretty() { return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z); }
    }

    public static class Stats {
        public String name = "";
        public int kills, deaths, botKills, strikes, eventsWon, botsSummoned;
    }

    public Map<String, Map<String, Loc>> homes = new HashMap<>();
    public Map<String, Loc> backs = new HashMap<>();
    public Map<String, Stats> stats = new HashMap<>();
    public Loc spawn = null;
    public Set<String> bannedItems = new TreeSet<>();
    public Map<String, Integer> enchantLimits = new TreeMap<>();
    /** Far Lands / Underworld landmarks already built: name -> ground y. */
    public Map<String, Integer> landmarks = new java.util.concurrent.ConcurrentHashMap<>();
    public List<Loc> outposts = Collections.synchronizedList(new ArrayList<>());
    public Map<String, Set<Integer>> discovered = new HashMap<>();
    public Map<String, OrbitalSettings> orbital = new HashMap<>();
    public Map<String, Long> lastStrike = new ConcurrentHashMap<>();

    public Map<String, fun.kuzeyarcade.fracture.smp.Profile> profiles = new HashMap<>();
    /** Staff tools: muted players (uuid -> until, 0 = forever), why, vanished staff and staff mode. */
    public Map<String, Long> mutes = new HashMap<>();
    public Map<String, String> muteReasons = new HashMap<>();
    public Set<String> vanished = new HashSet<>();
    public Map<String, fun.kuzeyarcade.fracture.tools.Staff.StaffState> staffMode = new HashMap<>();
    public Map<String, Long> bounties = new HashMap<>();
    public Set<String> runners = new TreeSet<>();

    // server plugins
    public Map<String, fun.kuzeyarcade.fracture.smp.Claims.Claim> claims = new HashMap<>();
    public Map<String, fun.kuzeyarcade.fracture.smp.Clans.Clan> clans = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    public List<fun.kuzeyarcade.fracture.smp.Auction.Listing> auctions = new ArrayList<>();
    public long auctionSeq = 0;
    public Map<String, fun.kuzeyarcade.fracture.smp.Legendary.Record> legendary = new HashMap<>();
    public String eggHolder = "";

    public fun.kuzeyarcade.fracture.smp.Profile profile(UUID id, String name) {
        var p = profiles.computeIfAbsent(id.toString(), k -> { var n = new fun.kuzeyarcade.fracture.smp.Profile(); n.coins = Config.I.startingCoins; return n; });
        if (name != null && !name.isEmpty()) p.name = name;
        return p;
    }

    public fun.kuzeyarcade.fracture.smp.Profile profile(net.minecraft.entity.player.PlayerEntity pl) { return profile(pl.getUuid(), pl.getName().getString()); }

    public Stats stats(UUID id, String name) {
        Stats s = stats.computeIfAbsent(id.toString(), k -> new Stats());
        if (name != null) s.name = name;
        return s;
    }

    public OrbitalSettings orbital(UUID id) {
        return orbital.computeIfAbsent(id.toString(), k -> new OrbitalSettings());
    }

    public Map<String, Loc> homes(UUID id) {
        return homes.computeIfAbsent(id.toString(), k -> new TreeMap<>());
    }

    public static void load(MinecraftServer server) {
        path = server.getSavePath(WorldSavePath.ROOT).resolve("fracture-smp-data.json");
        I = new Data();
        try {
            if (Files.exists(path)) {
                Data d = Config.gson().fromJson(Files.readString(path), Data.class);
                if (d != null) I = d;
                if (I.outposts == null) I.outposts = new ArrayList<>();
                I.outposts = Collections.synchronizedList(new ArrayList<>(I.outposts));
                if (I.lastStrike == null) I.lastStrike = new ConcurrentHashMap<>();
            }
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not read Fracture SMP world data", e);
        }
        if (I.bannedItems == null) I.bannedItems = new TreeSet<>();
        if (I.enchantLimits == null) I.enchantLimits = new TreeMap<>();
        if (I.claims == null) I.claims = new HashMap<>();
        if (I.clans == null) I.clans = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        else { var c = new TreeMap<String, fun.kuzeyarcade.fracture.smp.Clans.Clan>(String.CASE_INSENSITIVE_ORDER); c.putAll(I.clans); I.clans = c; }
        if (I.auctions == null) I.auctions = new ArrayList<>();
        if (I.legendary == null) I.legendary = new HashMap<>();
        if (I.eggHolder == null) I.eggHolder = "";
    }

    public static void save() {
        if (path == null) return;
        try {
            String json;
            synchronized (I.outposts) { json = Config.gson().toJson(I); }
            Files.writeString(path, json);
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not save Fracture SMP world data", e);
        }
    }
}
