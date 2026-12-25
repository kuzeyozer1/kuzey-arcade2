package fun.kuzeyarcade.fracture.world;

import com.google.gson.JsonElement;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import fun.kuzeyarcade.fracture.bot.Schematic;
import fun.kuzeyarcade.fracture.smp.Kits;
import fun.kuzeyarcade.fracture.smp.MenuService;
import fun.kuzeyarcade.fracture.smp.Teleports;
import fun.kuzeyarcade.fracture.smp.UnstableKits;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.NbtReadView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Unstable SMP builds: the server owner drops .litematic files into config/fracture-smp/structures/.
 * They are pasted (a bit every tick) into an empty "fracture:structures" world, one next to the other.
 * Players teleport there from the menu, and each build gets its people: the faction that lives there,
 * dressed in that faction's Unstable kit, plus their leader. The build files never ship with the mod.
 */
public final class UnstableBuilds {
    private UnstableBuilds() {}

    /** The old, separate structures world (2.2–2.3). Builds now go in the Overworld; this stays only so old worlds still load. */
    public static final RegistryKey<World> OLD_WORLD = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "structures"));
    /** Since 2.4 every build is in the normal Overworld at fixed coordinates, so you can walk or fly there too. */
    public static final RegistryKey<World> WORLD = World.OVERWORLD;
    static final int GRID_X = 10_000, GRID_Z = 10_000, CELL = 1_600, PER_ROW = 5;
    /** The fixed slot of every known build: slot n is at X = 10000 + (n % 5) * 1600, Z = 10000 + (n / 5) * 1600. */
    static final List<String> SLOTS = List.of("law_hq", "new_law_hq", "law_base", "prison", "lawendbase",
        "unstable_spawn", "fort_feather", "nullbase", "bat_base", "2v1000",
        "clownpierce", "antagg", "yungi", "mist", "pirate",
        "godofwar", "blackmarket", "merchant", "wheat", "city",
        "cogcredit");
    public static final String TAG = "fracture_resident";
    static final long TICK_BUDGET_NS = 20_000_000L; // at most 20 ms of every tick goes to pasting
    static final int MAX_SOLDIERS = 10;

    // ------------------------------------------------------------ who lives where

    enum Kind { ARMY, PRISON, VILLAGERS, TRADERS, BOSS, NONE }

    /** One person to spawn: a name, the kits they can wear (first one found is used), how strong they are. */
    record Person(String name, BotDifficulty diff, String skin, String... kits) {}

    /** Who lives in a build. */
    record Profile(String id, String display, String faction, String about, String[] fileWords, Kind kind, String team,
                   Person soldier, List<Person> leaders, Person prisoner) {
        boolean matches(String file) {
            for (String w : fileWords) if (file.contains(w)) return true;
            return false;
        }
    }

    static Person p(String name, BotDifficulty d, String skin, String... kits) { return new Person(name, d, skin, kits); }

    static final BotDifficulty N = BotDifficulty.NORMAL, H = BotDifficulty.HARD, I = BotDifficulty.INSANE;

    /** Order matters: the first match wins ("capital city prison" before "city"). */
    static final List<Profile> PROFILES = List.of(
        new Profile("new_law_hq", "New LAW HQ", "The LAW", "The LAW's newer headquarters.", new String[]{"new_law_hq", "newlawhq"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "lawsoliderHQ", "lawsoliderHQ_2", "lawsoliderHQ_3"),
            List.of(p("LettuceK", I, "auto", "LettuceK", "LettuceKt")), null),
        new Profile("lawendbase", "LAW End Base", "The LAW", "The LAW's base out in the End.", new String[]{"lawendbase", "law_end"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "lawsoliderHQ_4", "Law20"),
            List.of(p("MinuteTech", I, "auto", "minutetech", "MinuteTech_2")), null),
        new Profile("law_hq", "LAW HQ", "The LAW", "Headquarters of The LAW.", new String[]{"law_hq", "lawhq"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "lawsoliderHQ", "lawsoliderHQ_5", "lawsoliderHQ_6"),
            List.of(p("LettuceK", I, "auto", "LettuceK", "LettuceKt")), null),
        new Profile("law_base", "LAW Base", "The LAW", "A LAW base run by SargeLAW.", new String[]{"law_base", "lawbase"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "Law20", "Law20_2", "Law20_3"),
            List.of(p("SargeLAW", I, "auto", "SargeLAW", "sarge_law")), null),
        new Profile("cogcredit", "CogCredit", "The LAW", "A LAW city with its own money.", new String[]{"cogcredit"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "CMLawDiamond", "CMLawDiamond_2", "CMLawNeth"),
            List.of(p("LawCommander", I, "auto", "LawCommander", "CMLawNeth_2")), null),
        new Profile("prison", "Capital City Prison", "The LAW (prison)", "LAW guards keep the prisoners in. SargeLAW is the warden.",
            new String[]{"prison"}, Kind.PRISON, "blue", p("PrisonGuard", N, "fracture_knight", "PrisonBreakLawPrisonLawmen", "PrisonbreakLawHQLawmen"),
            List.of(p("SargeLAW", I, "auto", "PrisonbreakSargeLAW", "PrisonBreakSargeLAWPrison")), p("Prisoner", BotDifficulty.EASY, "auto", "prisoner")),
        new Profile("nullbase", "Null Base", "Null", "The Null army's home, led by Spoke.", new String[]{"nullbase", "null_base"},
            Kind.ARMY, "purple", p("NullSoldier", N, "fracture_void", "NullArmy", "NullSolider", "NullSolider_2"),
            List.of(p("Spoke", I, "auto", "NullSpoke", "NullSpokeArmy")), null),
        new Profile("bat_base", "Bat Base", "BAT spies", "The BAT spies' hideout, led by JumperWho.", new String[]{"bat_base", "batbase"},
            Kind.ARMY, "aqua", p("BATSpy", N, "fracture_neon", "nullarmy_2", "NullSolider"),
            List.of(p("JumperWho", I, "auto", "JumperWhoNULL", "PrisonbreakJumperWho", "JumperWho")), null),
        new Profile("unstable_spawn", "Unstable Spawn", "Cindercrest", "Cindercrest's spawn town. Their leader is Saparata.",
            new String[]{"unstable_spawn", "unstablespawn"}, Kind.ARMY, "orange", p("CinderSoldier", N, "fracture_crimson", "Cindercrest_Soldier", "Cindercrest_Soldier_2", "Cindercrest_Soldier_3"),
            List.of(p("Saparata", I, "auto", "Saparata_CinderCrest", "Saparata")), null),
        new Profile("fort_feather", "Fort Feather", "Cindercrest", "A Cindercrest fort, held by ShoeBilly.", new String[]{"fort_feather", "fortfeather"},
            Kind.ARMY, "orange", p("CinderSoldier", N, "fracture_crimson", "Cindercrest_Soldier", "Cindercrest_Soldier_2"),
            List.of(p("ShoeBilly", H, "auto", "ShoeBilly_CinderCrest", "shoebilly")), null),
        new Profile("2v1000", "2v1000", "FlameFrags & Wemmbu vs The LAW", "Two players against a whole LAW army.", new String[]{"2v1000"},
            Kind.ARMY, "blue", p("LAWSoldier", N, "fracture_knight", "Lawparrotarmy", "Lawparrotarmy_2", "Lawparrotarmy_3"),
            List.of(p("FlameFrags", I, "auto", "FlamePost2v1000"), p("Wemmbu", I, "auto", "WemmbuPost2v1000")), null),
        new Profile("clownpierce", "Clown Pierce", "Clown army", "ClownPierce's base and his clown soldiers.", new String[]{"clownpierce", "clown"},
            Kind.ARMY, "red", p("Clown", N, "fracture_neon", "clownsoldier", "Clown"),
            List.of(p("ClownPierce", I, "auto", "ClownPierce", "clownpeirce")), null),
        new Profile("antagg", "Antagg Castle", "Antagg's army", "Antagg's castle and his army.", new String[]{"antagg"},
            Kind.ARMY, "yellow", p("AntaggGuard", N, "fracture_knight"),
            List.of(p("Antagg", I, "auto", "antagggt")), null),
        new Profile("yungi", "Yungi Civilization", "Yungi's army", "Yungi's civilization and army.", new String[]{"yungi"},
            Kind.ARMY, "green", p("YungiWarrior", N, "auto"),
            List.of(p("Yungi", I, "auto")), null),
        new Profile("mist", "Mist Civilization", "Mist people", "The Mist people and Mistrul.", new String[]{"mist"},
            Kind.ARMY, "aqua", p("MistPerson", N, "auto", "People_Mist", "People_Mist_2", "People_Mist_3"),
            List.of(p("Mistrul", I, "auto", "mistrul", "Mistrult")), null),
        new Profile("pirate", "Pirate City", "Pirates", "A pirate town and its captain.", new String[]{"pirate"},
            Kind.ARMY, "red", p("Pirate", N, "auto", "PiratesBot", "PiratesBot_2"),
            List.of(p("PirateCaptain", H, "auto", "pirates1")), null),
        new Profile("godofwar", "God of War", "Boss arena", "A boss arena. TheGodOfWar fights anyone who comes in.", new String[]{"godofwar", "god_of_war"},
            Kind.BOSS, "red", null,
            List.of(p("TheGodOfWar", I, "fracture_crimson", "godofwar", "TheG0dOfWar", "theg0dofwar")), null),
        new Profile("blackmarket", "Black Market", "Traders", "A secret market full of traders.", new String[]{"blackmarket", "black_market"},
            Kind.TRADERS, "", null, List.of(), null),
        new Profile("merchant", "Merchant City", "Merchant guards", "A trading city kept safe by its Vanguard.", new String[]{"merchant"},
            Kind.ARMY, "yellow", p("Vanguard", N, "fracture_knight", "MerchantCityVanguard"), List.of(), null),
        new Profile("wheat", "Wheat Kingdom", "Villagers", "Farms and the villagers who work them.", new String[]{"wheat"},
            Kind.VILLAGERS, "", null, List.of(), null),
        new Profile("city", "Unstable SMP City", "Villagers", "The big city, full of villagers.", new String[]{"city"},
            Kind.VILLAGERS, "", null, List.of(), null)
    );

    static Profile profileFor(String file) {
        String f = file.toLowerCase(Locale.ROOT);
        for (Profile pr : PROFILES) if (pr.matches(f)) return pr;
        return null;
    }

    // ------------------------------------------------------------ saved state

    /** One build in the structures world. Saved to config/fracture-smp/unstable_builds.json. */
    public static class Build {
        public String id = "", name = "", file = "", faction = "", about = "";
        public int ox, oy, oz, sx, sy, sz;
        public int nextChunk = 0, chunks = 0;
        public boolean done = false;
        public Double tx, ty, tz; public float tyaw;
        public transient boolean missing;
    }

    public static class State {
        public List<Build> builds = new ArrayList<>();
        public int nextX = 0;
        public boolean autoBuild = true;
        public boolean overworld = false; // false = an old layout in the separate world: lay everything out again
        public int nextSlot = 0;          // the next free slot for builds that are not in SLOTS
    }

    static State S = new State();

    static Path stateFile() { return Schematic.folder().getParent().resolve("unstable_builds.json"); }

    static void save() {
        try { Files.writeString(stateFile(), Config.gson().toJson(S)); } catch (Exception e) { FractureSMP.LOG.error("Could not save unstable_builds.json", e); }
    }

    static Build byId(String id) {
        for (Build b : S.builds) if (b.id.equalsIgnoreCase(id)) return b;
        return null;
    }

    /** Server start: read the saved list, then look for new .litematic files and give each a spot. */
    public static void load(MinecraftServer server) {
        try {
            if (Files.exists(stateFile())) S = Config.gson().fromJson(Files.readString(stateFile()), State.class);
        } catch (Exception e) { FractureSMP.LOG.error("Could not read unstable_builds.json", e); }
        if (S == null) S = new State();
        if (S.builds == null) S.builds = new ArrayList<>();
        if (!S.overworld) { // 2.4: move every build to its fixed place in the Overworld (they are built again there)
            if (!S.builds.isEmpty()) FractureSMP.LOG.info("Moving {} Unstable builds to the Overworld", S.builds.size());
            S.builds.clear(); S.nextX = 0; S.nextSlot = SLOTS.size(); S.overworld = true;
        }
        if (S.nextSlot < SLOTS.size()) S.nextSlot = SLOTS.size();
        unpackBundled();
        scan();
        FractureSMP.LOG.info("Unstable builds: {} found, {} ready", S.builds.stream().filter(b -> !b.missing).count(),
            S.builds.stream().filter(b -> b.done && !b.missing).count());
    }

    /**
     * A private server jar can carry builds in /bundled_structures/ (listed in index.txt).
     * They are copied into the structures folder once, so nobody has to put them there by hand.
     * The public mod has no builds inside.
     */
    static void unpackBundled() {
        try (var idx = UnstableBuilds.class.getResourceAsStream("/bundled_structures/index.txt")) {
            if (idx == null) return;
            int n = 0;
            for (String name : new String(idx.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                name = name.trim();
                if (name.isEmpty() || name.contains("/") || name.contains("\\") || !name.endsWith(".litematic")) continue;
                Path to = Schematic.folder().resolve(name);
                if (Files.exists(to)) continue;
                try (var in = UnstableBuilds.class.getResourceAsStream("/bundled_structures/" + name)) {
                    if (in == null) continue;
                    Files.copy(in, to);
                    n++;
                }
            }
            if (n > 0) FractureSMP.LOG.info("Unpacked {} built-in Unstable builds into the structures folder", n);
        } catch (Exception e) { FractureSMP.LOG.error("Could not unpack the built-in builds", e); }
    }

    /** Finds .litematic files that are new and lays them out along the X axis. */
    static int scan() {
        Set<String> seen = new HashSet<>();
        for (Build b : S.builds) b.missing = true;
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(Schematic.folder())) {
            s.filter(f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".litematic")).sorted().forEach(files::add);
        } catch (Exception ignored) {}
        int added = 0;
        for (Path f : files) {
            String file = f.getFileName().toString();
            Build old = null;
            for (Build b : S.builds) if (b.file.equals(file)) old = b;
            if (old != null) { old.missing = false; seen.add(old.id); continue; }
            Profile pr = profileFor(file);
            String id = pr != null ? pr.id : UnstableKits.idOf(file.replaceAll("(?i)\\.litematic$", "").replaceAll("(?i)-?from-abfielder.*", "").replaceAll("^[0-9a-f]{8}-", ""));
            if (seen.contains(id) || byId(id) != null && !byId(id).missing) continue; // the same build twice (like Antagg_Castle_1)
            if (byId(id) != null) S.builds.remove(byId(id));
            int[] size = readSize(f);
            if (size == null) continue;
            Build b = new Build();
            b.id = id; b.file = file;
            b.name = pr != null ? pr.display : id.replace('_', ' ');
            b.faction = pr != null ? pr.faction : "";
            b.about = pr != null ? pr.about : "";
            b.sx = size[0]; b.sy = Math.min(size[1], 384); b.sz = size[2];
            int slot = SLOTS.indexOf(id);
            if (slot < 0) slot = S.nextSlot++;
            b.ox = GRID_X + (slot % PER_ROW) * CELL; b.oz = GRID_Z + (slot / PER_ROW) * CELL; // both on a chunk corner
            // tall builds were saved with their own ground from the bottom of the world; short ones stand on the surface
            b.oy = b.sy > 250 ? -64 : 62;
            b.chunks = ((b.sx + 15) / 16) * ((b.sz + 15) / 16);
            S.builds.add(b);
            seen.add(id);
            added++;
        }
        save();
        return added;
    }

    /** Just the enclosing size from the file's Metadata (the full file is read only when pasting). */
    static int[] readSize(Path f) {
        try {
            NbtCompound root = NbtIo.readCompressed(f, NbtSizeTracker.ofUnlimitedBytes());
            NbtCompound size = root.getCompoundOrEmpty("Metadata").getCompoundOrEmpty("EnclosingSize");
            int x = size.getInt("x", 0), y = size.getInt("y", 0), z = size.getInt("z", 0);
            return x > 0 && y > 0 && z > 0 ? new int[]{x, y, z} : null;
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not read " + f, e);
            return null;
        }
    }

    // ------------------------------------------------------------ pasting

    /** One region of a litematic, unpacked enough to read any block. */
    static final class Region {
        int mx, my, mz, sx, sy, sz, bits; long mask;
        BlockState[] palette; long[] data;
        Map<Long, NbtCompound> tiles = new HashMap<>();

        BlockState at(int x, int y, int z) {
            long i = ((long) y * sz + z) * sx + x;
            long bit = i * bits;
            int li = (int) (bit >>> 6), off = (int) (bit & 63);
            long v = data[li] >>> off;
            if (off + bits > 64) v |= data[li + 1] << (64 - off);
            int idx = (int) (v & mask);
            return idx < palette.length ? palette[idx] : Blocks.AIR.getDefaultState();
        }
    }

    static final class Job {
        final Build b; final List<Region> regions; final int chunksX;
        Job(Build b, List<Region> regions) { this.b = b; this.regions = regions; this.chunksX = (b.sx + 15) / 16; }
    }

    static CompletableFuture<Job> loading;
    static Job job;
    static final Set<String> QUEUE = new LinkedHashSet<>();

    /** Reads the whole file (on another thread, so the server doesn't freeze). */
    static Job read(Build b) throws Exception {
        NbtCompound root = NbtIo.readCompressed(Schematic.folder().resolve(b.file), NbtSizeTracker.ofUnlimitedBytes());
        NbtCompound regs = root.getCompoundOrEmpty("Regions");
        List<Region> out = new ArrayList<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        List<int[]> mins = new ArrayList<>();
        for (String name : regs.getKeys()) {
            NbtCompound r = regs.getCompoundOrEmpty(name);
            NbtCompound pos = r.getCompoundOrEmpty("Position"), size = r.getCompoundOrEmpty("Size");
            int px = pos.getInt("x", 0), py = pos.getInt("y", 0), pz = pos.getInt("z", 0);
            int sx = size.getInt("x", 0), sy = size.getInt("y", 0), sz = size.getInt("z", 0);
            int[] mn = {sx < 0 ? px + sx + 1 : px, sy < 0 ? py + sy + 1 : py, sz < 0 ? pz + sz + 1 : pz};
            Region g = new Region();
            g.sx = Math.abs(sx); g.sy = Math.abs(sy); g.sz = Math.abs(sz);
            NbtList pal = r.getListOrEmpty("BlockStatePalette");
            g.palette = new BlockState[pal.size()];
            for (int i = 0; i < pal.size(); i++) {
                BlockState st = NbtHelper.toBlockState(Registries.BLOCK, pal.getCompoundOrEmpty(i));
                g.palette[i] = st.isOf(Blocks.STRUCTURE_VOID) ? Blocks.AIR.getDefaultState() : st;
            }
            g.bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.size() - 1)));
            g.mask = (1L << g.bits) - 1;
            g.data = r.getLongArray("BlockStates").orElse(new long[0]);
            long need = ((long) g.sx * g.sy * g.sz * g.bits + 63) / 64;
            if (g.data.length < need || g.sx == 0) continue;
            NbtList tiles = r.getListOrEmpty("TileEntities");
            for (int i = 0; i < tiles.size(); i++) {
                NbtCompound t = tiles.getCompoundOrEmpty(i);
                g.tiles.put(BlockPos.asLong(t.getInt("x", 0), t.getInt("y", 0), t.getInt("z", 0)), t);
            }
            out.add(g); mins.add(mn);
            minX = Math.min(minX, mn[0]); minY = Math.min(minY, mn[1]); minZ = Math.min(minZ, mn[2]);
        }
        for (int i = 0; i < out.size(); i++) {
            out.get(i).mx = mins.get(i)[0] - minX; out.get(i).my = mins.get(i)[1] - minY; out.get(i).mz = mins.get(i)[2] - minZ;
        }
        return new Job(b, out);
    }

    public static void tick(MinecraftServer server) {
        srv = server;
        if (S.builds == null || S.builds.isEmpty()) return;
        ServerWorld w = server.getWorld(WORLD);
        if (w == null) return;
        if (server.getTicks() % 20 == 0) residentsTick(server, w);
        pasteTick(server, w);
    }

    static void pasteTick(MinecraftServer server, ServerWorld w) {
        if (job == null && loading == null) {
            Build next = null;
            for (String id : QUEUE) { Build b = byId(id); if (b != null && !b.missing) { next = b; break; } }
            if (next == null && S.autoBuild) for (Build b : S.builds) if (!b.done && !b.missing) { next = b; break; }
            if (next == null) return;
            QUEUE.remove(next.id);
            final Build nb = next;
            FractureSMP.LOG.info("Building {} ({}x{}x{})", nb.name, nb.sx, nb.sy, nb.sz);
            loading = CompletableFuture.supplyAsync(() -> {
                try { return read(nb); } catch (Throwable e) { FractureSMP.LOG.error("Could not read " + nb.file, e); return null; }
            });
            return;
        }
        if (job == null) {
            if (!loading.isDone()) return;
            job = loading.join();
            loading = null;
            if (job == null) return;
        }
        long budget = fun.kuzeyarcade.fracture.bot.LagStopper.pasteBudgetNs();
        if (budget <= 0) return; // server is very busy: wait
        long end = System.nanoTime() + budget;
        Build b = job.b;
        // Overworld chunks have to be made (generated) before we build in them. Ask for the next few ahead
        // so the game makes them in the background, and only build in chunks that are ready.
        if (!oldForcedCleared) { oldForcedCleared = true; clearOldForced(w); }
        for (int c = b.nextChunk; c < Math.min(b.chunks, b.nextChunk + AHEAD); c++) want(w, job, c);
        while (b.nextChunk < b.chunks && System.nanoTime() < end) {
            if (!ready(w, job, b.nextChunk)) break;
            pasteChunk(w, job, b.nextChunk);
            b.nextChunk++;
            if (b.nextChunk % 200 == 0) save();
        }
        if (b.nextChunk >= b.chunks) {
            b.done = true;
            if (b.tx == null) findSpawn(w, b);
            job = null;
            save();
            FractureSMP.LOG.info("Built {}", b.name);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
                if (Msg.isOp(p)) p.sendMessage(Msg.good("Structure ready: " + b.name + " (/structures tp " + b.id + ")"), false);
        }
    }

    static final int AHEAD = 6;
    static boolean oldForcedCleared;
    static int chunkX(Job job, int c) { return (job.b.ox + (c % job.chunksX) * 16) >> 4; }
    static int chunkZ(Job job, int c) { return (job.b.oz + (c / job.chunksX) * 16) >> 4; }
    /**
     * Asks the game to make (generate) this chunk in the BACKGROUND. The ticket runs out by itself after a while
     * (it is renewed every tick while we still need the chunk). Never use setChunkForced here: it makes the whole
     * game wait until the chunk is generated, which froze the game for many seconds.
     */
    static void want(ServerWorld w, Job job, int c) {
        int[] r = span(job, c);
        for (int x = r[0]; x <= r[1]; x++) for (int z = r[2]; z <= r[3]; z++)
            w.getChunkManager().addTicket(net.minecraft.server.world.ChunkTicketType.PORTAL, new net.minecraft.util.math.ChunkPos(x, z), 0); // 0 = loaded, but nothing moves or grows there
    }
    /** The build's 16x16 pieces don't line up with the game's chunks, so one piece (plus 1 block around it,
     *  which chests look at) can touch up to 4 chunks: all of them must be ready. */
    static int[] span(Job job, int c) {
        int x = job.b.ox + (c % job.chunksX) * 16, z = job.b.oz + (c / job.chunksX) * 16;
        return new int[]{(x - 1) >> 4, (x + 16) >> 4, (z - 1) >> 4, (z + 16) >> 4};
    }
    static boolean ready(ServerWorld w, Job job, int c) {
        int[] r = span(job, c);
        for (int x = r[0]; x <= r[1]; x++) for (int z = r[2]; z <= r[3]; z++) if (w.getChunkManager().getWorldChunk(x, z) == null) return false; // really made (isChunkLoaded only means "on its way")
        return true;
    }
    /** 2.4.0 forced chunks to stay loaded (and they are saved with the world): let them go again. */
    static void clearOldForced(ServerWorld w) {
        int n = 0;
        for (long k : new java.util.ArrayList<>(w.getForcedChunks())) {
            int x = net.minecraft.util.math.ChunkPos.getPackedX(k) << 4, z = net.minecraft.util.math.ChunkPos.getPackedZ(k) << 4;
            for (Build b : S.builds) if (x >= b.ox - 16 && x < b.ox + b.sx + 16 && z >= b.oz - 16 && z < b.oz + b.sz + 16) {
                w.setChunkForced(x >> 4, z >> 4, false); n++; break;
            }
        }
        if (n > 0) FractureSMP.LOG.info("Let go of {} chunks that 2.4.0 kept loaded", n);
    }
    static void unforceAll(ServerWorld w) { }

    static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS | Block.SKIP_BLOCK_ADDED_CALLBACK;

    static void pasteChunk(ServerWorld w, Job job, int c) {
        Build b = job.b;
        int cx = (c % job.chunksX) * 16, cz = (c / job.chunksX) * 16;
        BlockPos.Mutable m = new BlockPos.Mutable();
        int bottom = w.getBottomY(), top = w.getTopYInclusive();
        for (Region g : job.regions) {
            int x0 = Math.max(cx, g.mx), x1 = Math.min(cx + 16, g.mx + g.sx);
            int z0 = Math.max(cz, g.mz), z1 = Math.min(cz + 16, g.mz + g.sz);
            if (x0 >= x1 || z0 >= z1) continue;
            for (int y = 0; y < g.sy; y++) {
                int wy = b.oy + g.my + y;
                if (wy < bottom || wy > top) continue;
                for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) {
                    BlockState st = g.at(x - g.mx, y, z - g.mz);
                    m.set(b.ox + x, wy, b.oz + z);
                    if (st.isAir()) {
                        // clear the Overworld's own blocks inside the build, so the build looks like it was saved
                        if (!w.getBlockState(m).isAir()) w.setBlockState(m, Blocks.AIR.getDefaultState(), FLAGS);
                        continue;
                    }
                    w.setBlockState(m, st, FLAGS);
                    if (st.hasBlockEntity()) {
                        NbtCompound t = g.tiles.get(BlockPos.asLong(x - g.mx, y, z - g.mz));
                        if (t != null) {
                            BlockEntity be = w.getBlockEntity(m);
                            if (be != null) try {
                                NbtCompound copy = t.copy();
                                copy.putInt("x", m.getX()); copy.putInt("y", m.getY()); copy.putInt("z", m.getZ());
                                be.read(NbtReadView.create(ErrorReporter.EMPTY, w.getRegistryManager(), copy));
                                // not be.markDirty(): that also wakes comparators next door, which can make the game
                                // wait for the next (not yet made) chunk. Just mark this chunk to be saved.
                                w.getWorldChunk(m).markNeedsSaving();
                            } catch (Exception ignored) { }
                        }
                    }
                }
            }
            // short builds stand on the surface: fill any gap under their bottom layer down to the ground
            if (b.oy >= 0 && g.my == 0) for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) {
                BlockState st = g.at(x - g.mx, 0, z - g.mz);
                if (st.isAir() || !st.isSolidBlock(w, m.set(b.ox + x, b.oy, b.oz + z))) continue;
                for (int y = b.oy - 1, n = 0; y > bottom && n < 48; y--, n++) {
                    m.set(b.ox + x, y, b.oz + z);
                    BlockState here = w.getBlockState(m);
                    if (here.isSolidBlock(w, m)) break;
                    w.setBlockState(m, (n < 3 ? Blocks.DIRT : Blocks.STONE).getDefaultState(), FLAGS);
                }
            }
        }
    }

    /** The highest block you can stand on near the middle of the build. */
    static void findSpawn(ServerWorld w, Build b) {
        int cx = b.ox + b.sx / 2, cz = b.oz + b.sz / 2;
        for (int r = 0; r < 40; r += 4) {
            for (int[] d : new int[][]{{0, 0}, {r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
                BlockPos p = standable(w, cx + d[0], cz + d[1], b.oy + b.sy + 2, b.oy - 1);
                if (p != null) { b.tx = p.getX() + 0.5; b.ty = (double) p.getY(); b.tz = p.getZ() + 0.5; return; }
            }
        }
        b.tx = cx + 0.5; b.ty = (double) (b.oy + b.sy + 1); b.tz = cz + 0.5;
    }

    static BlockPos standable(ServerWorld w, int x, int z, int fromY, int toY) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = fromY; y > toY; y--) {
            m.set(x, y - 1, z);
            BlockState below = w.getBlockState(m);
            if (below.isAir() || !below.getFluidState().isEmpty() || !below.isSolidBlock(w, m)) continue;
            if (w.getBlockState(m.set(x, y, z)).isAir() && w.getBlockState(m.set(x, y + 1, z)).isAir()) return new BlockPos(x, y, z);
        }
        return null;
    }

    // ------------------------------------------------------------ residents

    /** Build id -> the people standing in it right now. */
    static final Map<String, List<Entity>> RESIDENTS = new HashMap<>();
    static final Map<String, Integer> EMPTY_FOR = new HashMap<>();
    static final Set<UUID> OURS = new HashSet<>();
    static final Set<String> RAID = new HashSet<>();

    /** Residents are never saved for later: if one comes back from disk after a restart, it goes. */
    public static void onLoad(Entity e) {
        if (e.getCommandTags().contains(TAG) && !OURS.contains(e.getUuid())) e.discard();
    }

    static Build buildAt(ServerPlayerEntity p) {
        if (p.getEntityWorld().getRegistryKey() != WORLD) return null;
        for (Build b : S.builds) {
            if (!b.done) continue;
            if (p.getX() >= b.ox - 24 && p.getX() <= b.ox + b.sx + 24 && p.getZ() >= b.oz - 24 && p.getZ() <= b.oz + b.sz + 24) return b;
        }
        return null;
    }

    static void residentsTick(MinecraftServer server, ServerWorld w) {
        Set<String> occupied = new HashSet<>();
        for (ServerPlayerEntity p : w.getPlayers()) {
            Build b = buildAt(p);
            if (b != null && !p.isSpectator()) occupied.add(b.id);
        }
        for (String id : occupied) {
            EMPTY_FOR.remove(id);
            if (!RESIDENTS.containsKey(id)) spawnResidents(w, byId(id));
        }
        for (String id : new ArrayList<>(RESIDENTS.keySet())) {
            if (occupied.contains(id)) continue;
            int t = EMPTY_FOR.merge(id, 1, Integer::sum);
            if (t >= 120) clearResidents(id); // nobody there for 2 minutes
        }
    }

    static void clearResidents(String id) {
        List<Entity> list = RESIDENTS.remove(id);
        EMPTY_FOR.remove(id);
        RAID.remove(id);
        if (list == null) return;
        for (Entity e : list) { OURS.remove(e.getUuid()); if (!e.isRemoved()) e.discard(); }
    }

    static void spawnResidents(ServerWorld w, Build b) {
        if (b == null) return;
        List<Entity> list = new ArrayList<>();
        RESIDENTS.put(b.id, list);
        Profile pr = PROFILES.stream().filter(x -> x.id.equals(b.id)).findFirst().orElse(null);
        if (pr == null || pr.kind == Kind.NONE) return;
        Random r = w.getRandom();
        int crowd = crowdFor(b);
        boolean raid = RAID.contains(b.id);
        switch (pr.kind) {
            case ARMY, PRISON -> {
                for (Person leader : pr.leaders) addBot(w, b, list, leader, pr.team, raid ? BotMode.FIGHT : BotMode.GUARD, r);
                if (pr.soldier != null) for (int i = 0; i < crowd; i++) addBot(w, b, list, pr.soldier, pr.team, raid ? BotMode.FIGHT : BotMode.GUARD, r);
                if (pr.prisoner != null) for (int i = 0; i < crowd; i++) addBot(w, b, list, pr.prisoner, "white", BotMode.IDLE, r);
            }
            case BOSS -> {
                for (Person leader : pr.leaders) addBot(w, b, list, leader, pr.team, BotMode.FIGHT, r);
                for (Entity e : list) if (e instanceof BotEntity boss) { // a real boss: 5x the health
                    boss.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MAX_HEALTH).setBaseValue(120);
                    boss.setHealth(120);
                }
            }
            case VILLAGERS -> { for (int i = 0; i < crowd + 4; i++) addMob(w, b, list, EntityType.VILLAGER, r); }
            case TRADERS -> {
                for (int i = 0; i < crowd; i++) addMob(w, b, list, EntityType.WANDERING_TRADER, r);
                for (int i = 0; i < 4; i++) addMob(w, b, list, EntityType.VILLAGER, r);
            }
            default -> { }
        }
    }

    static int crowdFor(Build b) { return (int) Math.min(MAX_SOLDIERS, 4 + (long) b.sx * b.sz / 40_000); }

    static BlockPos spot(ServerWorld w, Build b, Random r) {
        int cx = (int) Math.floor(b.tx != null ? b.tx : b.ox + b.sx / 2.0), cz = (int) Math.floor(b.tz != null ? b.tz : b.oz + b.sz / 2.0);
        int cy = b.ty != null ? (int) Math.floor(b.ty) : b.oy + b.sy;
        for (int tries = 0; tries < 30; tries++) {
            int x = cx + r.nextInt(61) - 30, z = cz + r.nextInt(61) - 30;
            if (x < b.ox || x >= b.ox + b.sx || z < b.oz || z >= b.oz + b.sz) continue;
            // every floor in this column, so people stand inside too, not just on the roof
            List<BlockPos> floors = new ArrayList<>();
            int from = Math.min(b.oy + b.sy + 1, cy + 40);
            while (from > b.oy && floors.size() < 8) {
                BlockPos p = standable(w, x, z, from, b.oy - 1);
                if (p == null) break;
                floors.add(p);
                from = p.getY() - 2;
            }
            if (!floors.isEmpty()) return floors.get(r.nextInt(floors.size()));
        }
        return new BlockPos(cx, cy, cz);
    }

    static void addBot(ServerWorld w, Build b, List<Entity> list, Person who, String team, BotMode mode, Random r) {
        BotEntity bot = ModEntities.BOT.create(w, SpawnReason.STRUCTURE);
        if (bot == null) return;
        BlockPos at = spot(w, b, r);
        bot.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360f, 0);
        String name = BotManager.get(who.name()) == null && who.diff() != BotDifficulty.NORMAL && who.diff() != BotDifficulty.EASY ? who.name() : BotManager.uniqueName(who.name());
        bot.setBotName(name);
        bot.applyDifficulty(who.diff(), true);
        bot.setSkin(who.skin());
        bot.setTeam(team);
        bot.mode = mode;
        bot.guardPos = at;
        dress(bot, who.kits());
        for (EquipmentSlot s : EquipmentSlot.values()) bot.setEquipmentDropChance(s, 0f);
        bot.addCommandTag(TAG);
        bot.addCommandTag(TAG + "_" + b.id);
        OURS.add(bot.getUuid());
        w.spawnEntity(bot);
        BotManager.onLoad(bot);
        list.add(bot);
    }

    static void addMob(ServerWorld w, Build b, List<Entity> list, EntityType<? extends MobEntity> type, Random r) {
        MobEntity mob = type.create(w, SpawnReason.STRUCTURE);
        if (mob == null) return;
        BlockPos at = spot(w, b, r);
        mob.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360f, 0);
        mob.setPersistent();
        if (mob instanceof WanderingTraderEntity t) t.setDespawnDelay(0);
        mob.addCommandTag(TAG);
        OURS.add(mob.getUuid());
        w.spawnEntity(mob);
        list.add(mob);
    }

    /** Puts a faction kit on a bot (the first kit in the list that exists). */
    static void dress(BotEntity bot, String[] kits) {
        for (String name : kits) {
            String id = UnstableKits.idOf(name);
            for (String tryId : new String[]{id, "u_" + id}) {
                if (Kits.get(tryId) != null && Kits.get(tryId).pack) { bot.kit = tryId; bot.equipGear(); return; }
            }
        }
    }

    /** Raid: everybody in the build starts hunting the players there. */
    static void startRaid(Build b) {
        RAID.add(b.id);
        List<Entity> list = RESIDENTS.get(b.id);
        if (list == null) return;
        for (Entity e : list) if (e instanceof BotEntity bot && bot.mode == BotMode.GUARD) bot.mode = BotMode.FIGHT;
    }

    // ------------------------------------------------------------ commands

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("structures")
            .executes(c -> { MenuService.send(c.getSource().getPlayerOrThrow(), "STRUCTURES", true); return 1; })
            .then(literal("list").executes(c -> {
                if (S.builds.isEmpty()) { Msg.bad(c.getSource(), "No builds yet. Put .litematic files in config/fracture-smp/structures/ and run /structures scan"); return 0; }
                for (Build b : S.builds) if (!b.missing)
                    c.getSource().sendFeedback(() -> Msg.info(b.id + " - " + b.name + " · " + coords(b) + " · " + status(b)), false);
                return 1;
            }))
            .then(literal("tp").then(argument("id", StringArgumentType.word()).suggests((c, sb) -> {
                for (Build b : S.builds) if (!b.missing) sb.suggest(b.id);
                return sb.buildFuture();
            }).executes(c -> tp(c.getSource(), StringArgumentType.getString(c, "id"), false))))
            .then(literal("raid").then(argument("id", StringArgumentType.word()).suggests((c, sb) -> {
                for (Build b : S.builds) if (!b.missing && profileKind(b) != Kind.VILLAGERS && profileKind(b) != Kind.TRADERS) sb.suggest(b.id);
                return sb.buildFuture();
            }).executes(c -> tp(c.getSource(), StringArgumentType.getString(c, "id"), true))))
            .then(literal("scan").requires(Msg::isOp).executes(c -> {
                int n = scan();
                Msg.good(c.getSource(), n + " new build(s) found. " + S.builds.stream().filter(b -> !b.missing).count() + " in total.");
                return 1;
            }))
            .then(literal("setspawn").requires(Msg::isOp).then(argument("id", StringArgumentType.word()).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                Build b = byId(StringArgumentType.getString(c, "id"));
                if (b == null) { Msg.bad(c.getSource(), "No build called that"); return 0; }
                b.tx = p.getX(); b.ty = p.getY(); b.tz = p.getZ(); b.tyaw = p.getYaw();
                save();
                Msg.good(c.getSource(), "Arrival point for " + b.name + " set here."); return 1;
            })))
            .then(literal("build").requires(Msg::isOp).then(argument("id", StringArgumentType.word()).executes(c -> {
                String id = StringArgumentType.getString(c, "id");
                List<Build> which = new ArrayList<>();
                if (id.equals("all")) { for (Build b : S.builds) if (!b.missing) which.add(b); }
                else if (byId(id) != null) which.add(byId(id));
                if (which.isEmpty()) { Msg.bad(c.getSource(), "No build called that"); return 0; }
                for (Build b : which) {
                    if (job != null && job.b == b) continue;
                    b.done = false; b.nextChunk = 0;
                    QUEUE.add(b.id);
                }
                save();
                Msg.good(c.getSource(), "Building " + which.size() + " structure(s). Big ones take a few minutes.");
                return 1;
            })))
            .then(literal("auto").requires(Msg::isOp).then(argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                S.autoBuild = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on");
                save();
                Msg.good(c.getSource(), "Auto building is " + (S.autoBuild ? "on" : "off")); return 1;
            }))));
    }

    static Kind profileKind(Build b) {
        for (Profile pr : PROFILES) if (pr.id.equals(b.id)) return pr.kind;
        return Kind.NONE;
    }

    /** For story mode: where a ready build's arrival point is (x, y, z, yaw), or null if it is not built. */
    public static double[] arrival(String id) {
        Build b = byId(id);
        if (b == null || b.missing || !b.done || b.tx == null) return null;
        return new double[]{b.tx, b.ty, b.tz, b.tyaw};
    }

    /** For story mode: a block you can stand on in this column, between fromY and toY. */
    public static BlockPos standOn(ServerWorld w, int x, int z, int fromY, int toY) { return standable(w, x, z, fromY, toY); }

    /** Where you arrive, in the Overworld. */
    static String coords(Build b) {
        if (b.tx != null) return "X " + (int) Math.floor(b.tx) + "  Y " + (int) Math.floor(b.ty) + "  Z " + (int) Math.floor(b.tz);
        return "X " + (b.ox + b.sx / 2) + "  Z " + (b.oz + b.sz / 2);
    }

    static String status(Build b) {
        if (b.done) return "ready";
        int pct = b.chunks == 0 ? 0 : b.nextChunk * 100 / b.chunks;
        boolean now = job != null && job.b == b || loading != null;
        return (now ? "building " : "waiting ") + pct + "%";
    }

    static int tp(ServerCommandSource src, String id, boolean raid) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity p = src.getPlayerOrThrow();
        Build b = byId(id);
        if (b == null || b.missing) { Msg.bad(src, "No build called " + id); return 0; }
        if (!b.done) { Msg.bad(src, b.name + " is still being built (" + status(b) + "). Try again soon!"); return 0; }
        Data.Loc to = new Data.Loc(WORLD.getValue().toString(), b.tx, b.ty, b.tz, b.tyaw, 0);
        String err = Teleports.go(p, to, b.name);
        if (err != null) { Msg.bad(src, err); return 0; }
        if (raid) { startRaid(b); Msg.good(src, "RAID! " + b.faction + " will fight you in " + b.name + "."); }
        else Msg.good(src, "Welcome to " + b.name + (b.faction.isEmpty() ? "" : " (" + b.faction + ")") + " at " + coords(b) + ". They only fight if you hit them. Use Raid to fight them all.");
        return 1;
    }

    // ------------------------------------------------------------ menu

    public static Map<String, Object> menu(ServerPlayerEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Build b : S.builds) {
            if (b.missing) continue;
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", b.id); e.put("name", b.name); e.put("faction", b.faction); e.put("about", b.about);
            e.put("size", b.sx + "×" + b.sy + "×" + b.sz);
            e.put("coords", coords(b));
            e.put("done", b.done); e.put("status", status(b));
            Kind k = profileKind(b);
            e.put("raid", k == Kind.ARMY || k == Kind.PRISON || k == Kind.BOSS);
            List<String> people = new ArrayList<>();
            for (Profile pr : PROFILES) if (pr.id.equals(b.id)) {
                for (Person l : pr.leaders) people.add(l.name());
                if (pr.soldier != null) people.add(crowdFor(b) + "× " + pr.soldier.name());
                if (pr.prisoner != null) people.add("prisoners");
                if (pr.kind == Kind.VILLAGERS) people.add("villagers");
                if (pr.kind == Kind.TRADERS) people.add("traders");
            }
            e.put("people", String.join(", ", people));
            e.put("here", RESIDENTS.containsKey(b.id));
            list.add(e);
        }
        m.put("list", list);
        m.put("op", Msg.isOp(p));
        m.put("auto", S.autoBuild);
        m.put("folder", "config/fracture-smp/structures/");
        return m;
    }

    /** Stop: forget the people, keep the blocks. */
    static MinecraftServer srv;
    public static void stop() {
        for (String id : new ArrayList<>(RESIDENTS.keySet())) clearResidents(id);
        save();
        job = null; loading = null;
        unforceAll(srv == null ? null : srv.getWorld(WORLD));
    }
}
