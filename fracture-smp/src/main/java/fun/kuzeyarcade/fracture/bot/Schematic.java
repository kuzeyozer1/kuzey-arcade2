package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.FractureSMP;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.StairsBlock;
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
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > 7.2) continue;
            s.put(x, -1, z, Blocks.COBBLED_DEEPSLATE.getDefaultState());
            s.put(x, 0, z, floor[r.nextInt(floor.length)]);
            for (int y = 1; y <= 7; y++) s.put(x, y, z, Blocks.AIR.getDefaultState());
            if (d > 6.2) { // a round, broken wall with buttresses
                double ang = Math.toDegrees(Math.atan2(z, x)) + 360;
                boolean pillar = ang % 45 < 9;
                int h = pillar ? 5 : 1 + r.nextInt(3);
                if (Math.abs(x) <= 1 && z < 0) h = 0; // the way in
                for (int y = 1; y <= h; y++) s.put(x, y, z, pillar && y == h ? Blocks.CHISELED_DEEPSLATE.getDefaultState() : r.nextInt(4) == 0 ? cracked : wall);
                if (pillar && h == 5 && r.nextInt(3) == 0) s.put(x, 6, z, Blocks.SOUL_LANTERN.getDefaultState());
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

    /** A round stone arena: a sand floor, a low wall, rows of seats, an outer wall with arches and four towers with red roofs. */
    static Schematic arena() {
        Schematic s = new Schematic("pvp_arena");
        BlockState bricks = Blocks.STONE_BRICKS.getDefaultState(), trim = Blocks.CHISELED_STONE_BRICKS.getDefaultState(), moss = Blocks.MOSSY_STONE_BRICKS.getDefaultState();
        for (int x = -19; x <= 19; x++) for (int z = -19; z <= 19; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > 19) continue;
            s.put(x, 0, z, d <= 11.5 ? ((x * x + z * z) % 7 == 0 ? Blocks.SMOOTH_SANDSTONE.getDefaultState() : Blocks.SAND.getDefaultState()) : bricks);
            boolean gate = Math.abs(x) <= 2 && Math.abs(z) >= 12;
            for (int y = 1; y <= 12; y++) s.put(x, y, z, Blocks.AIR.getDefaultState());
            if (d <= 11.5) continue;
            if (d <= 12.5) { if (!gate) for (int y = 1; y <= 3; y++) s.put(x, y, z, y == 3 ? trim : bricks); continue; }
            if (d <= 17.5) { // seats: each row one step higher, the tall side away from the middle
                if (gate) continue;
                int row = (int) (d - 12.5);
                for (int y = 1; y <= row; y++) s.put(x, y, z, bricks);
                Direction f = Math.abs(x) >= Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST) : (z > 0 ? Direction.SOUTH : Direction.NORTH);
                s.put(x, row + 1, z, Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, f));
                continue;
            }
            double ang = Math.toDegrees(Math.atan2(z, x)) + 360;
            boolean arch = ang % 15 < 6;
            for (int y = 1; y <= 11; y++) {
                if ((arch || gate) && y <= 4) continue;
                s.put(x, y, z, y == 6 || y == 11 ? trim : (x + z + y) % 5 == 0 ? moss : bricks);
            }
            if ((int) ang % 6 < 3) s.put(x, 12, z, bricks);
        }
        for (int a = 45; a < 360; a += 90) { // towers
            int tx = (int) Math.round(Math.cos(Math.toRadians(a)) * 18), tz = (int) Math.round(Math.sin(Math.toRadians(a)) * 18);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 3.2) continue;
                for (int y = 1; y <= 16; y++) s.put(tx + x, y, tz + z, y == 16 ? trim : d > 2.2 ? ((y % 5 == 3 && (x == 0 || z == 0)) ? Blocks.IRON_BARS.getDefaultState() : bricks) : Blocks.AIR.getDefaultState());
            }
            for (int k = 0; k < 9; k++) {
                double r = 3.8 * (1 - k / 9.0) + 0.3;
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.sqrt(x * x + z * z) <= r) s.put(tx + x, 17 + k, tz + z, Blocks.RED_NETHER_BRICKS.getDefaultState());
            }
            s.put(tx, 26, tz, Blocks.SPRUCE_FENCE.getDefaultState());
            s.put(tx, 27, tz, (a == 45 || a == 315 ? Blocks.RED_BANNER : Blocks.BLUE_BANNER).getDefaultState());
        }
        for (int a = 0; a < 360; a += 45) {
            int lx = (int) Math.round(Math.cos(Math.toRadians(a)) * 11), lz = (int) Math.round(Math.sin(Math.toRadians(a)) * 11);
            s.put(lx, 1, lz, Blocks.STONE_BRICK_WALL.getDefaultState()); s.put(lx, 2, lz, Blocks.LANTERN.getDefaultState());
        }
        s.put(0, 4, -12, Blocks.RED_BANNER.getDefaultState()); s.put(0, 4, 12, Blocks.BLUE_BANNER.getDefaultState());
        s.put(0, 0, 0, Blocks.GOLD_BLOCK.getDefaultState());
        return s;
    }

    /** A wooden watchtower: log corners, a lookout with a railing that sticks out, and a pointed roof. */
    static Schematic watchtower() {
        Schematic s = new Schematic("watchtower");
        BlockState log = Blocks.STRIPPED_SPRUCE_LOG.getDefaultState(), plank = Blocks.SPRUCE_PLANKS.getDefaultState();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) s.put(x, 0, z, Blocks.COBBLESTONE.getDefaultState());
        for (int y = 1; y <= 11; y++) {
            for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) s.put(c[0], y, c[1], log);
            if (y % 4 == 0) for (int k = -1; k <= 1; k++) { // cross beams
                s.put(k, y, -2, plank); s.put(k, y, 2, plank); s.put(-2, y, k, plank); s.put(2, y, k, plank);
            }
        }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int y = 1; y <= 3; y++) s.put(c[0], y, c[1], Blocks.SPRUCE_FENCE.getDefaultState()); // legs that spread out at the bottom
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) { // the lookout floor sticks out one block
            s.put(x, 12, z, plank);
            if (Math.abs(x) == 3 || Math.abs(z) == 3) s.put(x, 13, z, Blocks.SPRUCE_FENCE.getDefaultState());
        }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int y = 13; y <= 15; y++) s.put(c[0], y, c[1], log);
        for (int k = 0; k < 4; k++) { // pyramid roof
            int r = 4 - k;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.abs(x) != r && Math.abs(z) != r) continue;
                Direction f = Math.abs(x) == r ? (x > 0 ? Direction.WEST : Direction.EAST) : (z > 0 ? Direction.NORTH : Direction.SOUTH);
                s.put(x, 16 + k, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f));
            }
        }
        s.put(0, 20, 0, Blocks.DARK_OAK_PLANKS.getDefaultState());
        s.put(0, 21, 0, Blocks.LIGHTNING_ROD.getDefaultState());
        for (int y = 1; y <= 12; y++) {
            s.put(0, y, 1, plank);
            s.put(0, y, 0, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH));
        }
        s.put(0, 12, 0, Blocks.AIR.getDefaultState());
        s.put(0, 15, 0, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        return s;
    }
}
