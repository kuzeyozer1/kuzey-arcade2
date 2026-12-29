package fun.kuzeyarcade.fracturepaper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** All saved state, written to plugins/FractureSMP/data.json. */
public final class Store {
    public static Store I = new Store();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public Map<String, Profile> profiles = new HashMap<>();
    public Set<String> modes = new TreeSet<>();
    public Set<String> pluginsOff = new TreeSet<>();
    public Map<String, Claims.Claim> claims = new HashMap<>();
    public Map<String, Clans.Clan> clans = new TreeMap<>();
    public List<Auction.Listing> auctions = new ArrayList<>();
    public int auctionSeq;
    public Map<String, Legendary.Record> legendary = new HashMap<>();
    public String eggHolder = "";
    public Set<String> runners = new HashSet<>();
    public String spawn = "";
    /** Staff tools: mute end times (0 = until /unmute), vanished ops, and where staff mode started. */
    public Map<String, Long> mutes = new HashMap<>();
    public Set<String> vanished = new HashSet<>();
    public Map<String, StaffState> staffMode = new HashMap<>();
    public static final class StaffState {
        public String mode = "SURVIVAL", back = "";
        public StaffState() {}
        public StaffState(String mode, String back) { this.mode = mode; this.back = back; }
    }
    /** Kit rules (ops switch them in the Kits menu or with /kit everyone|replace on|off). */
    public boolean kitsForEveryone = true, kitsReplaceInventory = true;

    public Profile profile(Player p) {
        Profile pr = profile(p.getUniqueId());
        pr.name = p.getName();
        return pr;
    }

    public Profile profile(UUID id) {
        Profile pr = profiles.computeIfAbsent(id.toString(), k -> new Profile());
        if (pr.coins < 0) pr.coins = Cfg.startCoins;
        return pr;
    }

    public Profile profileByName(String name) {
        for (Profile p : profiles.values()) if (p.name.equalsIgnoreCase(name)) return p;
        return null;
    }

    public String uuidByName(String name) {
        for (var e : profiles.entrySet()) if (e.getValue().name.equalsIgnoreCase(name)) return e.getKey();
        return null;
    }

    public static String nameOf(String uuid) {
        Profile p = I.profiles.get(uuid);
        if (p != null && !p.name.isEmpty()) return p.name;
        try { OfflinePlayer op = Bukkit.getOfflinePlayer(UUID.fromString(uuid)); if (op.getName() != null) return op.getName(); } catch (Exception ignored) {}
        return "?";
    }

    static Path file() { return FracturePlugin.get().getDataFolder().toPath().resolve("data.json"); }

    public static void load() {
        try {
            if (Files.exists(file())) {
                Store s = GSON.fromJson(Files.readString(file()), Store.class);
                if (s != null) I = s;
            }
        } catch (Exception e) { FracturePlugin.get().getLogger().severe("Could not read data.json: " + e); }
        if (I.profiles == null) I.profiles = new HashMap<>();
    }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("data.json.tmp");
            Files.writeString(tmp, GSON.toJson(I));
            Files.move(tmp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { FracturePlugin.get().getLogger().severe("Could not save data.json: " + e); }
    }

    // ------------------------------------------------------------ helpers

    public static String loc(Location l) {
        return l.getWorld().getName() + "," + l.getX() + "," + l.getY() + "," + l.getZ() + "," + l.getYaw() + "," + l.getPitch();
    }

    public static Location loc(String s) {
        if (s == null || s.isEmpty()) return null;
        String[] a = s.split(",");
        World w = Bukkit.getWorld(a[0]);
        if (w == null) return null;
        return new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]), Float.parseFloat(a[4]), Float.parseFloat(a[5]));
    }

    public static String enc(ItemStack s) { return Base64.getEncoder().encodeToString(s.serializeAsBytes()); }
    public static ItemStack dec(String s) {
        try { return ItemStack.deserializeBytes(Base64.getDecoder().decode(s)); }
        catch (Exception e) { return new ItemStack(org.bukkit.Material.AIR); }
    }
}
