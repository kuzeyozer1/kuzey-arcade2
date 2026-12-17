package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.FractureSMP;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * A list of blocks to build. Comes from a built-in design or from a structure-block .nbt file
 * dropped into config/fracture-smp/structures/.
 */
public class Schematic {
    public final String name;
    public final LinkedHashMap<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    public final List<BlockPos> lootChests = new ArrayList<>();

    public Schematic(String name) { this.name = name; }

    void put(int x, int y, int z, BlockState s) { blocks.put(new BlockPos(x, y, z), s); }

    public static final List<String> BUILT_IN = List.of("pearl_cannon_360", "orbital_outpost", "pvp_arena", "watchtower");

    public static Path folder() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("fracture-smp").resolve("structures");
        try { Files.createDirectories(p); } catch (Exception ignored) {}
        return p;
    }

    /** Built-in names plus every .nbt in the structures folder. */
    public static List<String> available() {
        List<String> out = new ArrayList<>(BUILT_IN);
        try (Stream<Path> s = Files.list(folder())) {
            s.filter(p -> p.toString().endsWith(".nbt")).forEach(p -> {
                String n = p.getFileName().toString();
                out.add(n.substring(0, n.length() - 4));
            });
        } catch (Exception ignored) {}
        return out;
    }

    public static Schematic load(String name) {
        return switch (name) {
            case "pearl_cannon_360" -> pearlCannon();
            case "orbital_outpost" -> outpost(Random.create(name.hashCode()));
            case "pvp_arena" -> arena();
            case "watchtower" -> watchtower();
            default -> fromNbt(name);
        };
    }

    static Schematic fromNbt(String name) {
        if (!name.matches("[A-Za-z0-9_\\-]+")) return null;
        Path f = folder().resolve(name + ".nbt");
        if (!Files.exists(f)) return null;
        try {
            NbtCompound root = NbtIo.readCompressed(f, NbtSizeTracker.ofUnlimitedBytes());
            NbtList palette = root.getListOrEmpty("palette");
            List<BlockState> states = new ArrayList<>();
            for (int i = 0; i < palette.size(); i++) states.add(NbtHelper.toBlockState(Registries.BLOCK, palette.getCompoundOrEmpty(i)));
            Schematic s = new Schematic(name);
            NbtList list = root.getListOrEmpty("blocks");
            List<Map.Entry<BlockPos, BlockState>> tmp = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                NbtCompound b = list.getCompoundOrEmpty(i);
                NbtList pos = b.getListOrEmpty("pos");
                int st = b.getInt("state", 0);
                if (st < 0 || st >= states.size()) continue;
                BlockState state = states.get(st);
                if (state.isAir() || state.isOf(Blocks.STRUCTURE_VOID)) continue;
                tmp.add(Map.entry(new BlockPos(pos.getInt(0, 0), pos.getInt(1, 0), pos.getInt(2, 0)), state));
            }
            // bottom up, like a real builder
            tmp.sort(Comparator.comparingInt((Map.Entry<BlockPos, BlockState> e) -> e.getKey().getY()).thenComparingInt(e -> e.getKey().getX()).thenComparingInt(e -> e.getKey().getZ()));
            for (var e : tmp) s.blocks.put(e.getKey(), e.getValue());
            return s;
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not read structure " + f, e);
            return null;
        }
    }

    // ------------------------------------------------------------------ built-in designs (originals)

    /** A round launch pad with a crying-obsidian core and a ring of "barrels" — the 360 Pearl Cannon showpiece. */
    static Schematic pearlCannon() {
        Schematic s = new Schematic("pearl_cannon_360");
        BlockState base = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
        BlockState trim = Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 6.3) s.put(x, 0, z, d > 5.4 ? trim : base);
        }
        for (int y = 1; y <= 4; y++) s.put(0, y, 0, y == 4 ? Blocks.CRYING_OBSIDIAN.getDefaultState() : Blocks.OBSIDIAN.getDefaultState());
        s.put(0, 5, 0, Blocks.LODESTONE.getDefaultState());
        s.put(0, 6, 0, Blocks.END_ROD.getDefaultState());
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int bx = (int) Math.round(Math.cos(a) * 4), bz = (int) Math.round(Math.sin(a) * 4);
            s.put(bx, 1, bz, Blocks.PURPUR_PILLAR.getDefaultState());
            s.put(bx, 2, bz, Blocks.DISPENSER.getDefaultState());
            s.put(bx, 3, bz, Blocks.END_ROD.getDefaultState());
            int mx = (int) Math.round(Math.cos(a) * 2), mz = (int) Math.round(Math.sin(a) * 2);
            s.put(mx, 1, mz, Blocks.AMETHYST_BLOCK.getDefaultState());
        }
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) s.put(x, 1, z, Blocks.PURPLE_STAINED_GLASS.getDefaultState());
        return s;
    }

    /** The Orbital Outpost: a broken uplink station with a loot chest. Also generated in the Far Lands. */
    public static Schematic outpost(Random r) {
        Schematic s = new Schematic("orbital_outpost");
        BlockState[] floor = {Blocks.DEEPSLATE_TILES.getDefaultState(), Blocks.CRACKED_DEEPSLATE_TILES.getDefaultState(), Blocks.POLISHED_DEEPSLATE.getDefaultState()};
        BlockState wall = Blocks.DEEPSLATE_BRICKS.getDefaultState();
        BlockState cracked = Blocks.CRACKED_DEEPSLATE_BRICKS.getDefaultState();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            s.put(x, -1, z, Blocks.COBBLED_DEEPSLATE.getDefaultState());
            s.put(x, 0, z, floor[r.nextInt(floor.length)]);
            boolean edge = Math.abs(x) == 6 || Math.abs(z) == 6;
            if (edge) {
                int h = 1 + r.nextInt(3); // ruined walls
                if (Math.abs(x) == 6 && Math.abs(z) == 6) h = 5;
                for (int y = 1; y <= h; y++) s.put(x, y, z, r.nextInt(4) == 0 ? cracked : wall);
                if (Math.abs(x) == 6 && Math.abs(z) == 6) s.put(x, 6, z, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, false));
            } else {
                for (int y = 1; y <= 7; y++) s.put(x, y, z, Blocks.AIR.getDefaultState());
            }
        }
        // the uplink: a dish on a pillar, with a beam of end rods
        for (int y = 1; y <= 4; y++) s.put(0, y, 0, Blocks.POLISHED_BLACKSTONE_WALL.getDefaultState());
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) + Math.abs(z) <= 3) s.put(x, 5, z, (x + z) % 2 == 0 ? Blocks.IRON_BLOCK.getDefaultState() : Blocks.LIGHT_GRAY_CONCRETE.getDefaultState());
        }
        for (int[] c : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) s.put(c[0], 6, c[1], Blocks.IRON_BARS.getDefaultState());
        s.put(0, 6, 0, Blocks.LIGHTNING_ROD.getDefaultState());
        s.put(0, 7, 0, Blocks.END_ROD.getDefaultState());
        // consoles
        s.put(-3, 1, -4, Blocks.LECTERN.getDefaultState());
        s.put(-2, 1, -4, Blocks.TARGET.getDefaultState());
        s.put(2, 1, -4, Blocks.REDSTONE_LAMP.getDefaultState());
        s.put(3, 1, -4, Blocks.CRYING_OBSIDIAN.getDefaultState());
        s.put(-4, 1, 3, Blocks.TNT.getDefaultState());
        s.put(-4, 1, 4, Blocks.TNT.getDefaultState());
        s.put(-4, 2, 4, Blocks.TNT.getDefaultState());
        // loot
        s.put(3, 1, 3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
        s.lootChests.add(new BlockPos(3, 1, 3));
        s.put(4, 1, 3, Blocks.BARREL.getDefaultState());
        return s;
    }

    static Schematic arena() {
        Schematic s = new Schematic("pvp_arena");
        int R = 15;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            boolean edge = Math.abs(x) == R || Math.abs(z) == R;
            boolean stripe = x == 0 || z == 0;
            s.put(x, 0, z, edge ? Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState() : stripe ? Blocks.CRIMSON_PLANKS.getDefaultState() : ((x + z) % 2 == 0 ? Blocks.SMOOTH_STONE.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState()));
            if (edge) {
                for (int y = 1; y <= 3; y++) s.put(x, y, z, y == 3 ? Blocks.SEA_LANTERN.getDefaultState() : Blocks.TINTED_GLASS.getDefaultState());
            } else for (int y = 1; y <= 6; y++) s.put(x, y, z, Blocks.AIR.getDefaultState());
        }
        s.put(0, 0, 0, Blocks.GOLD_BLOCK.getDefaultState());
        return s;
    }

    static Schematic watchtower() {
        Schematic s = new Schematic("watchtower");
        for (int y = 0; y <= 12; y++) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2;
                boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
                if (y == 0 || y == 12) s.put(x, y, z, Blocks.SPRUCE_PLANKS.getDefaultState());
                else if (corner) s.put(x, y, z, Blocks.STRIPPED_SPRUCE_LOG.getDefaultState());
                else if (edge && y % 4 == 0) s.put(x, y, z, Blocks.SPRUCE_PLANKS.getDefaultState());
            }
        }
        for (int y = 1; y <= 12; y++) {
            s.put(0, y, 1, Blocks.SPRUCE_PLANKS.getDefaultState());
            s.put(0, y, 0, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH));
        }
        s.put(0, 12, 0, Blocks.AIR.getDefaultState());
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            if (Math.abs(x) == 2 || Math.abs(z) == 2) s.put(x, 13, z, Blocks.SPRUCE_FENCE.getDefaultState());
        s.put(2, 14, 2, Blocks.LANTERN.getDefaultState());
        s.put(-2, 14, -2, Blocks.LANTERN.getDefaultState());
        return s;
    }
}
