package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.Codec;
import fun.kuzeyarcade.fracture.FractureSMP;
import net.minecraft.block.*;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.loot.LootTables;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import static fun.kuzeyarcade.fracture.world.Draw.s;

/**
 * Builds that appear by themselves while the Far Lands and the Underworld generate. Every one is made here
 * from plain blocks (our own designs, after the places in the Unstable SMP videos).
 * Each kind is its own feature: fracture-smp:<kind>, used by the biome files.
 */
public final class WorldBuilds extends Feature<DefaultFeatureConfig> {
    public enum Kind {
        // Underworld
        GREEN_CRYSTAL, RED_CRYSTAL, DEAD_TREE, ROADS, FLOWER_PATH, LABYRINTH, RUIN, VOLCANO, GIANT_PINE, SNOW,
        BLANK_TREE, HAND, SKULL, WITHER_ROSES, FIRE_RIVER, ASTRAL_SHARD,
        // Far Lands
        GLITCH_COPY, DECAY_RUIN, GRID_PORTAL, CANNON_ARRAY, REPEAT_DUNGEON, FLOATING_MINESHAFT, RED_TREE,
        RAINBOW_TREE, MIDNIGHT_TREE, RAVAGER_PILLAR, GRAVEL_OAK, LAKEREK_PATH;
        public String id() { return name().toLowerCase(); }
    }

    public static void registerAll() {
        for (Kind k : Kind.values())
            Registry.register(Registries.FEATURE, Identifier.of(FractureSMP.MOD_ID, k.id()), new WorldBuilds(k));
    }

    final Kind kind;
    WorldBuilds(Kind kind) { super(DefaultFeatureConfig.CODEC); this.kind = kind; }

    static final SimplexNoiseSampler N = new SimplexNoiseSampler(new CheckedRandom(31_415_926L));

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        StructureWorldAccess w = ctx.getWorld();
        Random r = ctx.getRandom();
        BlockPos o = ctx.getOrigin();
        int cx = (o.getX() & ~15) + 8, cz = (o.getZ() & ~15) + 8; // middle of the chunk: builds stay within 20 blocks of it
        Draw d = new Draw(w);
        try {
            return switch (kind) {
                case GREEN_CRYSTAL -> crystal(d, r, cx, cz, false);
                case RED_CRYSTAL -> crystal(d, r, cx, cz, true);
                case DEAD_TREE -> deadTree(d, r, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case ROADS -> roads(d, r, cx - 8, cz - 8);
                case FLOWER_PATH -> flowerPath(d, r, cx - 8, cz - 8);
                case LABYRINTH -> labyrinth(d, r, cx - 8, cz - 8);
                case RUIN -> ruin(d, r, cx, cz);
                case VOLCANO -> volcano(d, r, cx, cz);
                case GIANT_PINE -> giantPine(d, r, cx + r.nextInt(7) - 3, cz + r.nextInt(7) - 3);
                case SNOW -> snow(d, cx - 8, cz - 8);
                case BLANK_TREE -> blankTree(d, r, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case HAND -> hand(d, r, cx, cz);
                case SKULL -> skull(d, r, cx, cz);
                case WITHER_ROSES -> witherRoses(d, r, cx - 8, cz - 8);
                case FIRE_RIVER -> fireRiver(d, cx - 8, cz - 8);
                case ASTRAL_SHARD -> astralShard(d, r, cx, cz);
                case GLITCH_COPY -> glitchCopy(d, r, w, cx, cz);
                case DECAY_RUIN -> decayRuin(d, r, w, cx, cz);
                case GRID_PORTAL -> gridPortal(d, r, cx, cz);
                case CANNON_ARRAY -> cannonArray(d, w, cx - 8, cz - 8);
                case REPEAT_DUNGEON -> repeatDungeon(d, r, w, cx - 8, cz - 8);
                case FLOATING_MINESHAFT -> floatingMineshaft(d, r, w, cx, cz);
                case RED_TREE -> redTree(d, r, w, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case RAINBOW_TREE -> rainbowTree(d, r, w, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case MIDNIGHT_TREE -> midnightTree(d, r, w, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case RAVAGER_PILLAR -> ravagerPillar(d, r, w, cx, cz);
                case GRAVEL_OAK -> gravelOak(d, r, w, cx + r.nextInt(9) - 4, cz + r.nextInt(9) - 4);
                case LAKEREK_PATH -> lakerekPath(d, w, cx - 8, cz - 8);
            };
        } catch (RuntimeException e) {
            return false; // never break world generation because of a build
        }
    }

    static int top(StructureWorldAccess w, int x, int z) { return w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z); }
    static int uFloor(Draw d, int x, int z) { return d.floor(x, z, 236, 8); }
    static final int NO = Integer.MIN_VALUE;

    // =============================================================== Underworld

    /** Glowing crystal spires: green in the wastes, red in the fire region. */
    static boolean crystal(Draw d, Random r, int cx, int cz, boolean red) {
        int y = uFloor(d, cx, cz);
        if (y == NO) return false;
        BlockState shell = s(red ? Blocks.RED_STAINED_GLASS : Blocks.LIME_STAINED_GLASS);
        BlockState shell2 = s(red ? Blocks.ORANGE_STAINED_GLASS : Blocks.GREEN_STAINED_GLASS);
        BlockState core = s(red ? Blocks.SHROOMLIGHT : Blocks.VERDANT_FROGLIGHT);
        int n = 3 + r.nextInt(4);
        for (int i = 0; i < n; i++) {
            int bx = cx + r.nextInt(9) - 4, bz = cz + r.nextInt(9) - 4;
            int by = uFloor(d, bx, bz);
            if (by == NO || Math.abs(by - y) > 6) continue;
            double len = (i == 0 ? 12 : 5) + r.nextInt(i == 0 ? 10 : 8);
            double tx = (r.nextDouble() - 0.5) * 0.8, tz = (r.nextDouble() - 0.5) * 0.8;
            double rad = i == 0 ? 2.2 : 1.4;
            for (int k = 0; k < len; k++) {
                double t = k / len, rr = rad * (1 - t) + 0.4;
                int x = (int) Math.round(bx + tx * k), yy = by - 1 + k, z = (int) Math.round(bz + tz * k);
                int R = (int) Math.ceil(rr);
                for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
                    if (dx * dx + dz * dz > rr * rr) continue;
                    d.set(x + dx, yy, z + dz, (dx == 0 && dz == 0) ? core : ((dx + dz + k) % 3 == 0 ? shell2 : shell));
                }
            }
        }
        return true;
    }

    /** A dead grey tree on the dark ground. */
    static boolean deadTree(Draw d, Random r, int x, int z) {
        int y = uFloor(d, x, z);
        if (y == NO) return false;
        int h = 4 + r.nextInt(5);
        BlockState log = s(r.nextBoolean() ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.STRIPPED_SPRUCE_LOG);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, log);
        for (int b = 0; b < 3; b++) {
            Direction dir = Direction.Type.HORIZONTAL.random(r);
            int by = y + h - 1 - r.nextInt(3), len = 2 + r.nextInt(3);
            for (int i = 1; i <= len; i++)
                d.set(x + dir.getOffsetX() * i, by + i / 2, z + dir.getOffsetZ() * i, log.with(PillarBlock.AXIS, dir.getAxis()));
        }
        return true;
    }

    /** The Paths: old black roads in a grid, with lamp posts. */
    static boolean roads(Draw d, Random r, int x0, int z0) {
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int mx = Math.floorMod(x + (int) (6 * N.sample(z / 90.0, 1)), 112), mz = Math.floorMod(z + (int) (6 * N.sample(x / 90.0, 2)), 112);
            boolean road = mx <= 2 || mz <= 2;
            if (!road) continue;
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            any = true;
            d.set(x, y - 1, z, s((x * 7 + z * 13) % 5 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS));
            boolean edge = mx == 2 || mz == 2;
            if (edge && Math.floorMod(x + z, 16) == 0) lampPost(d, x, y, z);
        }
        return any;
    }

    static void lampPost(Draw d, int x, int y, int z) {
        d.set(x, y, z, Blocks.POLISHED_BLACKSTONE_WALL);
        d.set(x, y + 1, z, Blocks.POLISHED_BLACKSTONE_WALL);
        d.set(x, y + 2, z, Blocks.REDSTONE_BLOCK);
        d.set(x, y + 3, z, Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
        d.set(x, y + 4, z, Blocks.POLISHED_BLACKSTONE_SLAB);
    }

    /** Flower Path: a winding path through flowers, lit by lamps. */
    static boolean flowerPath(Draw d, Random r, int x0, int z0) {
        Block[] flowers = {Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY, Blocks.BLUE_ORCHID};
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            double p = Math.abs(N.sample(x / 60.0, z / 60.0));
            if (p < 0.035) {
                d.set(x, y - 1, z, s(p < 0.015 ? Blocks.DIRT_PATH : Blocks.ROOTED_DIRT));
                if (p > 0.03 && Math.floorMod(x * 31 + z * 17, 23) == 0) lampPost(d, x, y, z);
            } else if (r.nextInt(3) == 0 && d.get(x, y - 1, z).isOf(Blocks.GRASS_BLOCK)) {
                d.set(x, y, z, r.nextInt(4) == 0 ? s(Blocks.SHORT_GRASS) : s(flowers[r.nextInt(flowers.length)]));
            }
        }
        return true;
    }

    /**
     * A gatehouse at the start of the maze (12 x 12): four towers with battlements and lanterns, an arched way
     * through each side, and a courtyard with a lit well in the middle.
     */
    static void gate(Draw d, int x, int y, int z, int gx, int gz) {
        BlockState stone = s(Blocks.STONE_BRICKS), trim = s(Blocks.CHISELED_STONE_BRICKS), moss = s(Blocks.MOSSY_STONE_BRICKS);
        boolean bx = gx < 3 || gx > 8, bz = gz < 3 || gz > 8;
        if (bx && bz) { // a corner tower
            boolean core = (gx == 1 || gx == 10) && (gz == 1 || gz == 10);
            for (int i = 0; i < 15; i++) d.set(x, y + i, z, i % 5 == 4 ? trim : (x + i + z) % 4 == 0 ? moss : stone);
            if (core) { for (int i = 15; i < 18; i++) d.set(x, y + i, z, s(Blocks.STONE_BRICK_WALL)); d.set(x, y + 18, z, s(Blocks.LANTERN)); }
            else if (((gx + gz) & 1) == 0) d.set(x, y + 15, z, stone);
            return;
        }
        if (bx || bz) { // the walls between the towers, with a round arch through the middle
            int a = bx ? gz : gx;
            int open = (a == 3 || a == 8) ? 5 : (a == 4 || a == 7) ? 7 : 8;
            for (int i = 0; i < 12; i++) d.set(x, y + i, z, i < open ? Blocks.AIR.getDefaultState() : i == 11 ? trim : (x + z + i) % 5 == 0 ? moss : stone);
            if (open < 12) d.set(x, y + open, z, trim);
            if ((a & 1) == 0) d.set(x, y + 12, z, stone);
            return;
        }
        // the courtyard: a well with a lantern roof
        for (int i = 0; i < 12; i++) d.set(x, y + i, z, Blocks.AIR.getDefaultState());
        d.set(x, y - 1, z, s((gx + gz) % 2 == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_ANDESITE));
        boolean well = (gx == 5 || gx == 6) && (gz == 5 || gz == 6);
        boolean ring = gx >= 4 && gx <= 7 && gz >= 4 && gz <= 7 && !well;
        if (well) d.set(x, y - 1, z, s(Blocks.WATER));
        if (ring) d.set(x, y, z, s(Blocks.STONE_BRICK_WALL));
        if ((gx == 4 || gx == 7) && (gz == 4 || gz == 7)) { for (int i = 1; i <= 3; i++) d.set(x, y + i, z, s(Blocks.STONE_BRICK_WALL)); d.set(x, y + 4, z, s(Blocks.STONE_BRICK_SLAB)); }
        if (ring && !((gx == 4 || gx == 7) && (gz == 4 || gz == 7))) d.set(x, y + 4, z, s(Blocks.STONE_BRICK_SLAB));
        if (well) d.set(x, y + 4, z, s(Blocks.STONE_BRICK_SLAB));
        if (gx == 5 && gz == 5) d.set(x, y + 3, z, Blocks.LANTERN.getDefaultState().with(net.minecraft.block.LanternBlock.HANGING, true));
    }

    /** The Labyrinth: tall stone and mossy cobblestone walls, some covered in sculk, with gates. */
    static boolean labyrinth(Draw d, Random r, int x0, int z0) {
        final int C = 6; // one maze cell = 6 blocks (2 wall + 4 corridor)
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            int lx = Math.floorMod(x, C), lz = Math.floorMod(z, C);
            int ix = Math.floorDiv(x, C), iz = Math.floorDiv(z, C);
            boolean carveWest = (Zones.hash(ix, iz, 0x1AB1L) & 1) == 0; // binary-tree maze: every cell opens west or north
            boolean wall = (lx < 2 && lz < 2) || (lx < 2 && !carveWest) || (lz < 2 && carveWest);
            // a big gate (the start of the maze) every 96 blocks
            boolean gate = Math.floorMod(x, 96) < 12 && Math.floorMod(z, 96) < 12;
            boolean sculk = N.sample(x / 22.0, z / 22.0) > 0.45;
            d.set(x, y - 1, z, s(sculk ? Blocks.SCULK : (x + z) % 3 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS));
            if (gate) { gate(d, x, y, z, Math.floorMod(x, 96), Math.floorMod(z, 96)); continue; }
            if (!wall) continue;
            for (int i = 0; i < 9; i++) {
                BlockState b;
                if (sculk && N.sample(x / 5.0, (y + i) / 5.0, z / 5.0) > 0.0) b = s(Blocks.SCULK);
                else b = switch (Math.floorMod(x * 3 + z * 5 + i * 7, 6)) {
                    case 0, 1 -> s(Blocks.MOSSY_COBBLESTONE);
                    case 2 -> s(Blocks.COBBLESTONE);
                    case 3 -> s(Blocks.CRACKED_STONE_BRICKS);
                    default -> s(Blocks.STONE_BRICKS);
                };
                d.set(x, y + i, z, b);
            }
            if (sculk && r.nextInt(40) == 0) d.set(x, y + 9, z, s(Blocks.SCULK_SENSOR));
        }
        return true;
    }

    /** Broken blackstone ruins with a loot chest. */
    /** A ruined Soul Keeper chapel: broken walls with pointed windows, a round end, a fallen tower and old columns. */
    static boolean ruin(Draw d, Random r, int cx, int cz) {
        int y = uFloor(d, cx, cz);
        if (y == NO) return false;
        int hx = 4 + r.nextInt(2), hz = 6 + r.nextInt(3);
        java.util.function.Supplier<BlockState> brick = () -> s(r.nextInt(5) == 0 ? Blocks.GILDED_BLACKSTONE : r.nextInt(3) == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS);
        // the floor, the long walls and the round end (apse) at +Z
        for (int x = -hx - 1; x <= hx + 1; x++) for (int z = -hz; z <= hz + hx; z++) {
            boolean inNave = Math.abs(x) <= hx && z <= hz, inApse = z > hz && x * x + (z - hz) * (z - hz) <= hx * hx;
            if (!inNave && !inApse) continue;
            d.foundation(cx + x, y - 1, cz + z, s(Blocks.BLACKSTONE), 6);
            d.set(cx + x, y - 1, cz + z, s(r.nextInt(4) == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS));
            boolean wallNave = inNave && (Math.abs(x) == hx || z == -hz);
            boolean wallApse = inApse && x * x + (z - hz) * (z - hz) > (hx - 1) * (hx - 1);
            if (!wallNave && !wallApse) continue;
            int h = Math.max(1, (int) (6 + 4 * N.sample((cx + x) / 5.0, (cz + z) / 5.0)) - r.nextInt(2));
            for (int i = 0; i < h; i++) {
                boolean door = z == -hz && Math.abs(x) <= 1 && i < 4;
                boolean window = Math.abs(x) == hx && Math.floorMod(z, 3) == 0 && z > -hz + 1 && z < hz && i >= 2 && i <= 4;
                if (door || window) continue;
                d.set(cx + x, y + i, cz + z, brick.get());
            }
            // pointed tops over the windows
            if (Math.abs(x) == hx && Math.floorMod(z, 3) == 0 && z > -hz + 1 && z < hz && h > 5) {
                d.set(cx + x, y + 5, cz + z, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
                d.set(cx + x, y + 4, cz + z - 1, net.minecraft.block.Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH).with(StairsBlock.HALF, net.minecraft.block.enums.BlockHalf.TOP));
                d.set(cx + x, y + 4, cz + z + 1, net.minecraft.block.Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH).with(StairsBlock.HALF, net.minecraft.block.enums.BlockHalf.TOP));
            }
        }
        // a pointed arch over the door
        for (int a = -1; a <= 1; a++) d.set(cx + a, y + 4, cz - hz, a == 0 ? s(Blocks.CHISELED_POLISHED_BLACKSTONE)
                : net.minecraft.block.Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, a < 0 ? Direction.WEST : Direction.EAST).with(StairsBlock.HALF, net.minecraft.block.enums.BlockHalf.TOP));
        // the broken round tower on the front corner
        int tx = cx - hx, tz = cz - hz, th = 8 + r.nextInt(7);
        for (int i = 0; i < th; i++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            double dd = Math.sqrt(a * a + b * b);
            if (dd > 2.4 || dd < 1.3) continue;
            if (i > th - 4 && r.nextInt(3) == 0) continue; // the broken top
            if (i % 5 == 3 && (a == 0 || b == 0)) continue; // slits
            d.set(tx + a, y + i, tz + b, brick.get());
        }
        // rows of old columns, some fallen
        for (int z = -hz + 3; z < hz; z += 4) for (int sx : new int[]{-hx + 2, hx - 2}) {
            int h = 1 + r.nextInt(5);
            d.set(cx + sx, y, cz + z, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
            for (int i = 1; i < h; i++) d.set(cx + sx, y + i, cz + z, s(Blocks.POLISHED_BLACKSTONE));
            if (h <= 2 && r.nextBoolean()) for (int k = 1; k <= 3; k++) d.set(cx + sx + (sx < 0 ? k : -k), y, cz + z, s(Blocks.POLISHED_BASALT).with(PillarBlock.AXIS, Direction.Axis.X));
        }
        // the altar in the round end
        d.set(cx, y, cz + hz + 1, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
        d.set(cx, y + 1, cz + hz + 1, s(Blocks.SOUL_LANTERN));
        chest(d, r, cx + 1, y, cz + hz, LootTables.BASTION_OTHER_CHEST);
        return true;
    }

    static void chest(Draw d, Random r, int x, int y, int z, net.minecraft.registry.RegistryKey<net.minecraft.loot.LootTable> loot) {
        d.set(x, y, z, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.Type.HORIZONTAL.random(r)));
        if (d.w.getBlockEntity(d.m.set(x, y, z)) instanceof ChestBlockEntity c) c.setLootTable(loot, r.nextLong());
    }

    /** Volcanic islands rising out of the lava lakes. */
    static boolean volcano(Draw d, Random r, int cx, int cz) {
        int base = 18, h = 18 + r.nextInt(16);
        double R = 9 + r.nextInt(6);
        for (int dx = -(int) R; dx <= R; dx++) for (int dz = -(int) R; dz <= R; dz++) {
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > R) continue;
            int top = base + (int) (h * Math.pow(1 - dist / R, 1.3) + 2 * N.sample((cx + dx) / 4.0, (cz + dz) / 4.0));
            for (int y = base; y <= top; y++) d.set(cx + dx, y, cz + dz, s(y == top ? (r.nextInt(4) == 0 ? Blocks.MAGMA_BLOCK : Blocks.BASALT) : r.nextInt(3) == 0 ? Blocks.BLACKSTONE : Blocks.BASALT));
            if (dist < 2.3) { int t = base + h - 1; d.set(cx + dx, t, cz + dz, s(Blocks.LAVA)); d.set(cx + dx, t + 1, cz + dz, s(Blocks.AIR)); }
        }
        return true;
    }

    /** Colossal snowy pines (2x2 trunks), for the Snow Forest. */
    static boolean giantPine(Draw d, Random r, int x, int z) {
        int y = uFloor(d, x, z);
        if (y == NO) return false;
        int roof = d.roof(x, y, z, 120);
        int h = Math.min(roof == NO ? 40 : roof - y - 3, 24 + r.nextInt(18));
        if (h < 12) return false;
        BlockState log = s(Blocks.SPRUCE_LOG), leaves = Blocks.SPRUCE_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        for (int i = 0; i < h; i++) for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) d.set(x + a, y + i, z + b, log);
        for (int i = 6; i <= h + 1; i++) {
            double rad = (h + 2 - i) * 0.28 * (i % 3 == 0 ? 0.6 : 1.0) + 0.8;
            int R = (int) Math.ceil(rad);
            for (int dx = -R; dx <= R + 1; dx++) for (int dz = -R; dz <= R + 1; dz++) {
                double ex = dx - 0.5, ez = dz - 0.5;
                if (ex * ex + ez * ez > rad * rad) continue;
                if (d.air(x + dx, y + i, z + dz)) {
                    d.set(x + dx, y + i, z + dz, leaves);
                    if (d.air(x + dx, y + i + 1, z + dz) && r.nextInt(2) == 0) d.set(x + dx, y + i + 1, z + dz, s(Blocks.SNOW));
                }
            }
        }
        return true;
    }

    /** Snow on everything in the Snow Forest. */
    static boolean snow(Draw d, int x0, int z0) {
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            BlockState below = d.get(x, y - 1, z);
            if (below.isOf(Blocks.GRASS_BLOCK)) d.set(x, y - 1, z, below.with(SnowyBlock.SNOWY, true));
            if (below.isSideSolidFullSquare(d.w, d.m.set(x, y - 1, z), Direction.UP))
                d.set(x, y, z, Blocks.SNOW.getDefaultState().with(SnowBlock.LAYERS, 1 + (int) (2 + 2 * N.sample(x / 7.0, z / 7.0))));
        }
        return true;
    }

    /** Blank Forest: white trees with no colour at all. */
    static boolean blankTree(Draw d, Random r, int x, int z) {
        int y = uFloor(d, x, z);
        if (y == NO) return false;
        int h = 5 + r.nextInt(5);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, s(Blocks.BIRCH_WOOD));
        d.ball(x, y + h, z, 2.6 + r.nextDouble(), s(r.nextBoolean() ? Blocks.WHITE_WOOL : Blocks.WHITE_CONCRETE));
        d.set(x, y + h - 1, z, s(Blocks.BIRCH_WOOD));
        return true;
    }

    /** The Hand Forest: thin black hands reaching out of the floor and down from the roof. */
    static boolean hand(Draw d, Random r, int cx, int cz) {
        int y = uFloor(d, cx, cz);
        if (y == NO) return false;
        int roof = d.roof(cx, y, cz, 140);
        boolean down = roof != NO && r.nextBoolean();
        int len = 12 + r.nextInt(14);
        if (roof != NO) len = Math.min(len, roof - y - 8);
        if (len < 8) return false;
        int dir = down ? -1 : 1, start = down ? roof - 1 : y;
        BlockState arm = s(Blocks.BLACK_CONCRETE), skin = s(Blocks.BLACK_WOOL);
        double lean = (r.nextDouble() - 0.5) * 0.25;
        for (int i = 0; i < len; i++) {
            int ax = cx + (int) Math.round(lean * i);
            d.set(ax, start + dir * i, cz, arm); d.set(ax + 1, start + dir * i, cz, arm);
        }
        int px = cx + (int) Math.round(lean * len), py = start + dir * len;
        // palm (4 wide, 1 thick, 4 tall), four long thin fingers and a thumb
        for (int a = -1; a <= 2; a++) for (int b = 0; b < 4; b++) d.set(px + a, py + dir * b, cz, skin);
        for (int f = 0; f < 4; f++) {
            int fl = 4 + (f == 1 || f == 2 ? 2 : 0) + r.nextInt(2);
            for (int b = 0; b < fl; b++) d.set(px - 1 + f, py + dir * (4 + b), cz + (b > fl - 3 ? 1 : 0), skin);
        }
        for (int b = 0; b < 3; b++) d.set(px - 2 - b / 2, py + dir * (1 + b), cz, skin);
        return true;
    }

    /** The Skull Wastes: giant half-buried skulls with glowing eyes. */
    static boolean skull(Draw d, Random r, int cx, int cz) {
        int y = uFloor(d, cx, cz);
        if (y == NO) return false;
        double R = 6 + r.nextInt(4);
        int cy = y + (int) (R * 0.25);
        Direction face = Direction.Type.HORIZONTAL.random(r);
        int fx = face.getOffsetX(), fz = face.getOffsetZ();
        for (int dx = -(int) R; dx <= R; dx++) for (int dy = -(int) R; dy <= R; dy++) for (int dz = -(int) R; dz <= R; dz++) {
            double sx = dx, sy = dy * 1.1, sz = dz;
            if (sx * sx + sy * sy + sz * sz > R * R) continue;
            int yy = cy + dy;
            if (yy < y - 3) continue;
            d.set(cx + dx, yy, cz + dz, s(r.nextInt(9) == 0 ? Blocks.CALCITE : Blocks.BONE_BLOCK));
        }
        // eye holes with glowing eyes, a nose hole and teeth on the front side
        int ex = (int) (R * 0.95);
        for (int side = -1; side <= 1; side += 2) {
            int sx = cx + fx * ex + (fz != 0 ? side * 3 : 0), sz = cz + fz * ex + (fx != 0 ? side * 3 : 0);
            for (int a = -1; a <= 1; a++) for (int b = 0; b <= 1; b++) {
                int px = sx + (fz != 0 ? a : 0), pz = sz + (fx != 0 ? a : 0);
                d.set(px, cy + 1 + b, pz, s(Blocks.AIR));
                d.set(px - fx, cy + 1 + b, pz - fz, s(Blocks.SHROOMLIGHT));
            }
        }
        d.set(cx + fx * ex, cy - 1, cz + fz * ex, s(Blocks.AIR));
        for (int t = -3; t <= 3; t++) {
            int tx = cx + fx * (ex - 1) + (fz != 0 ? t : 0), tz = cz + fz * (ex - 1) + (fx != 0 ? t : 0);
            d.set(tx, cy - 3, tz, s(t % 2 == 0 ? Blocks.QUARTZ_PILLAR : Blocks.AIR));
        }
        return true;
    }

    /** The bogged Wither Rose Forest: wither roses, soul fire and dead trees. */
    static boolean witherRoses(Draw d, Random r, int x0, int z0) {
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            BlockState below = d.get(x, y - 1, z);
            int k = r.nextInt(10);
            if (k < 3 && (below.isOf(Blocks.SOUL_SOIL) || below.isOf(Blocks.MUD) || below.isOf(Blocks.SOUL_SAND))) {
                if (!below.isOf(Blocks.SOUL_SOIL)) d.set(x, y - 1, z, s(Blocks.SOUL_SOIL));
                d.set(x, y, z, s(Blocks.WITHER_ROSE));
            } else if (k == 3 && below.isOf(Blocks.SOUL_SOIL)) d.set(x, y, z, s(Blocks.SOUL_FIRE));
        }
        if (r.nextInt(3) == 0) deadTree(d, r, x0 + 8, z0 + 8);
        return true;
    }

    /** Fire Wastelands: rivers of lava running across the burnt ground. */
    static boolean fireRiver(Draw d, int x0, int z0) {
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            double p = Math.abs(N.sample(x / 70.0, z / 70.0 + 50));
            if (p > 0.05) continue;
            int y = uFloor(d, x, z);
            if (y == NO) continue;
            if (p < 0.03) { d.set(x, y - 1, z, s(Blocks.LAVA)); d.set(x, y - 2, z, s(Blocks.MAGMA_BLOCK)); }
            else d.set(x, y - 1, z, s(Blocks.MAGMA_BLOCK));
        }
        return true;
    }

    /** The Astral: little floating shards of crying obsidian and amethyst. */
    static boolean astralShard(Draw d, Random r, int cx, int cz) {
        int y = 60 + r.nextInt(100);
        if (!d.air(cx, y, cz)) return false;
        double R = 1.5 + r.nextDouble() * 2;
        d.ball(cx, y, cz, R, s(r.nextBoolean() ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
        d.ball(cx, y + 1, cz, R * 0.6, s(Blocks.AMETHYST_BLOCK));
        d.set(cx, y + (int) R + 1, cz, s(Blocks.END_ROD));
        return true;
    }

    // =============================================================== Far Lands

    /** Glitched copies of normal structures: cut in two, the halves shifted, some blocks wrong. */
    static boolean glitchCopy(Draw d, Random r, StructureWorldAccess w, int cx, int cz) {
        int y = top(w, cx, cz);
        if (y < 62 || y > 240 || !w.getFluidState(d.m.set(cx, y - 1, cz)).isEmpty()) return false;
        int type = r.nextInt(3);
        int shift = 2 + r.nextInt(5), side = r.nextInt(3) - 1;
        Block[] wrong = {Blocks.MAGENTA_WOOL, Blocks.CYAN_WOOL, Blocks.LIME_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.BEDROCK};
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) for (int dy = 0; dy <= 9; dy++) {
            BlockState b = copyBlock(type, dx, dy, dz);
            if (b == null) continue;
            if (!b.isAir() && r.nextInt(14) == 0) b = s(wrong[r.nextInt(wrong.length)]);
            boolean far = dx > 0; // the east half is moved up and sideways: a "copy" that glitched
            int px = cx + dx, py = y + dy + (far ? shift : 0), pz = cz + dz + (far ? side * 2 : 0);
            if (!b.isAir() || dy > 0) d.set(px, py, pz, b);
        }
        return true;
    }

    /** 0 = a little house, 1 = a well, 2 = a watchtower. Returns null for "nothing here". */
    static BlockState copyBlock(int type, int x, int y, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        switch (type) {
            case 0 -> {
                if (ax > 4 || az > 3) return null;
                if (y == 0) return s(Blocks.COBBLESTONE);
                if (y <= 3 && (ax == 4 || az == 3)) {
                    if (ax == 4 && az == 3) return s(Blocks.OAK_LOG);
                    if (y == 2 && (x == 0 || z == 0)) return s(Blocks.GLASS_PANE);
                    if (z == -3 && x == 0 && y <= 2) return s(Blocks.AIR);
                    return s(Blocks.OAK_PLANKS);
                }
                if (y >= 4 && y <= 6 && az <= 3 - (y - 4)) return s(Blocks.SPRUCE_PLANKS);
                if (y <= 6) return s(Blocks.AIR);
                return null;
            }
            case 1 -> {
                if (ax > 2 || az > 2) return null;
                if (y == 0) return s(ax <= 1 && az <= 1 ? Blocks.WATER : Blocks.SANDSTONE);
                if (y == 1 && (ax == 2 || az == 2)) return s(Blocks.SANDSTONE_SLAB);
                if (y >= 1 && y <= 3 && ax == 1 && az == 1) return s(Blocks.OAK_FENCE);
                if (y == 4 && ax <= 1 && az <= 1) return s(Blocks.SANDSTONE_SLAB);
                return y <= 4 ? s(Blocks.AIR) : null;
            }
            default -> {
                if (ax > 2 || az > 2) return null;
                boolean edge = ax == 2 || az == 2;
                if (y <= 7 && edge) return s(ax == 2 && az == 2 ? Blocks.STRIPPED_DARK_OAK_LOG : (y % 3 == 0 ? Blocks.DARK_OAK_PLANKS : Blocks.AIR));
                if (y == 7) return s(Blocks.DARK_OAK_PLANKS);
                if (y == 8 && edge) return s(Blocks.DARK_OAK_FENCE);
                if (!edge && y < 7 && x == 0 && z == 1) return Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH);
                return y <= 8 ? s(Blocks.AIR) : null;
            }
        }
    }

    /** Decay: crumbling mossy stone walls. */
    static boolean decayRuin(Draw d, Random r, StructureWorldAccess w, int cx, int cz) {
        int y = top(w, cx, cz);
        if (y < 40 || y > 240) return false;
        for (int i = 0; i < 4; i++) {
            int len = 4 + r.nextInt(6), h = 2 + r.nextInt(5);
            boolean ns = r.nextBoolean();
            int sx = cx + r.nextInt(9) - 4, sz = cz + r.nextInt(9) - 4;
            for (int k = 0; k < len; k++) for (int j = 0; j < h - (k % 3 == 0 ? 1 : 0); j++) {
                int x = sx + (ns ? 0 : k), z = sz + (ns ? k : 0);
                int yy = top(w, x, z);
                if (r.nextInt(5) == 0) continue;
                d.set(x, yy + j, z, s(switch (r.nextInt(4)) { case 0 -> Blocks.MOSSY_COBBLESTONE; case 1 -> Blocks.GRAVEL; case 2 -> Blocks.CRACKED_STONE_BRICKS; default -> Blocks.COBBLESTONE; }));
            }
        }
        return true;
    }

    /** Grid portals: Nether-portal-like frames sitting on the giant grid beams. */
    static boolean gridPortal(Draw d, Random r, int cx, int cz) {
        // the grid beams are on multiples of 32 (see FarlandsDensity.grid); find a beam top under this chunk
        int x = Math.floorDiv(cx, 32) * 32 + 1, z = cz;
        int y = -1;
        for (int yy = 250; yy > 40; yy--) if (d.solid(x, yy, z) && d.air(x, yy + 1, z)) { y = yy + 1; break; }
        if (y < 0) return false;
        BlockState frame = s(Blocks.OBSIDIAN), glow = s(Blocks.PURPLE_STAINED_GLASS);
        for (int a = -2; a <= 2; a++) for (int b = 0; b <= 5; b++) {
            boolean edge = Math.abs(a) == 2 || b == 0 || b == 5;
            d.set(x + 1, y + b, z + a, edge ? (r.nextInt(4) == 0 ? s(Blocks.CRYING_OBSIDIAN) : frame) : glow);
        }
        return true;
    }

    /** The Orbital Strike Cannon Array: one cannon on every repeating tile, forever. */
    static boolean cannonArray(Draw d, StructureWorldAccess w, int x0, int z0) {
        int T = FarlandsDensity.REPEAT;
        boolean any = false;
        for (int ax = Math.floorDiv(x0, T) * T + 20; ax < x0 + 16; ax += T)
            for (int az = Math.floorDiv(z0, T) * T + 20; az < z0 + 16; az += T) {
                if (ax < x0 || az < z0) continue;
                int y = top(w, ax, az);
                if (y < 40 || y > 240) continue;
                cannon(d, ax, y, az);
                any = true;
            }
        return any;
    }

    static void cannon(Draw d, int x, int y, int z) {
        // base, the TNT magazine, the barrel pointing at the sky and redstone around it (no live TNT)
        d.box(x - 3, y - 1, z - 3, x + 3, y - 1, z + 3, Blocks.POLISHED_DEEPSLATE);
        d.box(x - 2, y, z - 2, x + 2, y + 1, z + 2, Blocks.SMOOTH_STONE);
        d.box(x - 1, y + 2, z - 1, x + 1, y + 2, z + 1, Blocks.TNT);
        d.box(x - 1, y + 3, z - 1, x + 1, y + 9, z + 1, Blocks.OBSIDIAN);
        d.box(x, y + 3, z, x, y + 9, z, Blocks.AIR);
        d.set(x, y + 2, z, Blocks.TARGET);
        for (int i = -2; i <= 2; i++) {
            d.set(x + i, y + 2, z - 2, Blocks.DISPENSER.getDefaultState().with(DispenserBlock.FACING, Direction.UP));
            d.set(x + i, y + 2, z + 2, Blocks.OBSERVER.getDefaultState().with(ObserverBlock.FACING, Direction.UP));
        }
        for (int i = -3; i <= 3; i++) { d.set(x + i, y, z - 3, Blocks.REDSTONE_WIRE); d.set(x - 3, y, z + i, Blocks.REDSTONE_WIRE); }
        d.set(x + 3, y, z + 3, Blocks.LEVER);
        d.set(x, y + 10, z, Blocks.LIGHTNING_ROD);
    }

    /** The Repeating Far Lands copy dungeons too: a spawner room under every tile. */
    static boolean repeatDungeon(Draw d, Random r, StructureWorldAccess w, int x0, int z0) {
        int T = FarlandsDensity.REPEAT;
        boolean any = false;
        for (int ax = Math.floorDiv(x0, T) * T + 6; ax < x0 + 16; ax += T)
            for (int az = Math.floorDiv(z0, T) * T + 36; az < z0 + 16; az += T) {
                if (ax < x0 || az < z0) continue;
                int y = 36;
                d.room(ax - 3, y - 1, az - 3, ax + 3, y + 4, az + 3, s(Blocks.MOSSY_COBBLESTONE), s(Blocks.COBBLESTONE), s(Blocks.MOSSY_COBBLESTONE));
                d.set(ax, y, az, Blocks.SPAWNER);
                if (w.getBlockEntity(d.m.set(ax, y, az)) instanceof MobSpawnerBlockEntity sp)
                    sp.setEntityType(new EntityType<?>[]{EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER}[Math.floorMod(ax / T + az / T, 3)], r);
                chest(d, r, ax + 2, y, az, LootTables.SIMPLE_DUNGEON_CHEST);
                chest(d, r, ax - 2, y, az, LootTables.SIMPLE_DUNGEON_CHEST);
                any = true;
            }
        return any;
    }

    /** Red Plains: a mineshaft floating in the sky, with lost Farland Zombies. */
    static boolean floatingMineshaft(Draw d, Random r, StructureWorldAccess w, int cx, int cz) {
        int y = 150 + r.nextInt(30);
        boolean ns = r.nextBoolean();
        for (int k = -14; k <= 14; k++) {
            int x = cx + (ns ? 0 : k), z = cz + (ns ? k : 0);
            for (int a = -1; a <= 1; a++) {
                int px = x + (ns ? a : 0), pz = z + (ns ? 0 : a);
                if (r.nextInt(9) != 0) d.set(px, y - 1, pz, Blocks.OAK_PLANKS);
                for (int h = 0; h < 3; h++) d.set(px, y + h, pz, r.nextInt(25) == 0 ? s(Blocks.COBWEB) : s(Blocks.AIR));
            }
            if (Math.floorMod(k, 4) == 0) {
                for (int h = 0; h < 3; h++) for (int a = -1; a <= 1; a += 2)
                    d.set(x + (ns ? a : 0), y + h, z + (ns ? 0 : a), Blocks.OAK_FENCE);
                for (int a = -1; a <= 1; a++) d.set(x + (ns ? a : 0), y + 2, z + (ns ? 0 : a), Blocks.OAK_PLANKS);
            } else if (r.nextInt(6) != 0) {
                d.set(x, y, z, Blocks.RAIL.getDefaultState().with(RailBlock.SHAPE, ns ? net.minecraft.block.enums.RailShape.NORTH_SOUTH : net.minecraft.block.enums.RailShape.EAST_WEST));
            }
        }
        chest(d, r, cx + (ns ? 1 : 3), y, cz + (ns ? 3 : 1), LootTables.ABANDONED_MINESHAFT_CHEST);
        for (int i = 0; i < 2 + r.nextInt(2); i++) {
            ZombieEntity zom = EntityType.ZOMBIE.create(w.toServerWorld(), SpawnReason.STRUCTURE);
            if (zom == null) continue;
            int k = r.nextInt(20) - 10;
            zom.refreshPositionAndAngles(cx + (ns ? 0 : k) + 0.5, y, cz + (ns ? k : 0) + 0.5, r.nextFloat() * 360, 0);
            zom.setCustomName(Text.literal("Farland Zombie"));
            zom.setPersistent();
            w.spawnEntity(zom);
        }
        return true;
    }

    /** Red Plains trees: strange Nether trees growing on the surface. */
    static boolean redTree(Draw d, Random r, StructureWorldAccess w, int x, int z) {
        int y = top(w, x, z);
        if (y < 62 || y > 200) return false;
        boolean warped = r.nextInt(4) == 0;
        int h = 5 + r.nextInt(6);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, warped ? Blocks.WARPED_STEM : Blocks.CRIMSON_STEM);
        BlockState cap = s(warped ? Blocks.WARPED_WART_BLOCK : Blocks.NETHER_WART_BLOCK);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -1; dy <= 1; dy++) {
            if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) * 2 > 4) continue;
            if (d.air(x + dx, y + h + dy, z + dz)) d.set(x + dx, y + h + dy, z + dz, r.nextInt(12) == 0 ? s(Blocks.SHROOMLIGHT) : cap);
        }
        // the "wrong" part: a second, upside-down cap on the side
        if (r.nextBoolean()) for (int i = 1; i <= 3; i++) d.set(x + i, y + h - 3, z, s(warped ? Blocks.WARPED_STEM : Blocks.CRIMSON_STEM).with(PillarBlock.AXIS, Direction.Axis.X));
        return true;
    }

    /** Rainbow Forest: trees with rainbow-striped leaves. */
    static boolean rainbowTree(Draw d, Random r, StructureWorldAccess w, int x, int z) {
        int y = top(w, x, z);
        if (y < 62 || y > 200) return false;
        Block[] rb = {Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.BLUE_WOOL, Blocks.PURPLE_WOOL};
        int h = 6 + r.nextInt(4);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, Blocks.BIRCH_LOG);
        for (int i = 0; i < 7; i++) {
            int yy = y + h - 4 + i;
            double rad = 3.2 - Math.abs(i - 3) * 0.6;
            int R = (int) Math.ceil(rad);
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
                if (dx * dx + dz * dz <= rad * rad && d.air(x + dx, yy, z + dz)) d.set(x + dx, yy, z + dz, rb[i]);
        }
        return true;
    }

    /** Midnight Forest: black trees with deep blue leaves that glow a little. */
    static boolean midnightTree(Draw d, Random r, StructureWorldAccess w, int x, int z) {
        int y = top(w, x, z);
        if (y < 62 || y > 200) return false;
        int h = 7 + r.nextInt(6);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, Blocks.DARK_OAK_LOG);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -2; dy <= 1; dy++) {
            if (dx * dx + dz * dz + dy * dy * 2 > 11) continue;
            if (d.air(x + dx, y + h + dy, z + dz)) d.set(x + dx, y + h + dy, z + dz, s(r.nextInt(16) == 0 ? Blocks.SEA_LANTERN : r.nextBoolean() ? Blocks.BLUE_WOOL : Blocks.BLACK_WOOL));
        }
        return true;
    }

    /** Ravager Desert: tall cracked pillars of sandstone, with a stone ravager head on top. */
    static boolean ravagerPillar(Draw d, Random r, StructureWorldAccess w, int cx, int cz) {
        int y = top(w, cx, cz);
        if (y < 60 || y > 200) return false;
        int h = 8 + r.nextInt(14);
        for (int i = 0; i < h; i++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++)
            if (Math.abs(a) + Math.abs(b) < 2 || r.nextInt(3) > 0) d.set(cx + a, y + i, cz + b, s(i % 4 == 0 ? Blocks.CHISELED_SANDSTONE : r.nextInt(5) == 0 ? Blocks.SMOOTH_SANDSTONE : Blocks.CUT_SANDSTONE));
        // a stone ravager head: wide skull, long snout with a mossy nose, red eyes, a jaw and big curved horns
        int t = y + h;
        d.box(cx - 2, t - 1, cz - 2, cx + 2, t - 1, cz + 2, Blocks.CHISELED_SANDSTONE);
        d.box(cx - 2, t, cz - 2, cx + 2, t + 3, cz + 1, Blocks.STONE_BRICKS);
        d.box(cx - 1, t + 1, cz + 2, cx + 1, t + 3, cz + 4, Blocks.STONE_BRICKS);
        d.box(cx - 1, t + 1, cz + 5, cx + 1, t + 2, cz + 5, Blocks.MOSSY_STONE_BRICKS);
        for (int a = -1; a <= 1; a++) d.set(cx + a, t + 3, cz + 5, net.minecraft.block.Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
        for (int a = -1; a <= 1; a++) d.set(cx + a, t, cz + 3 + (a == 0 ? 1 : 0), net.minecraft.block.Blocks.STONE_BRICK_SLAB.getDefaultState().with(net.minecraft.block.SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
        d.set(cx - 1, t, cz + 5, s(Blocks.BONE_BLOCK)); d.set(cx + 1, t, cz + 5, s(Blocks.BONE_BLOCK)); // tusks
        d.set(cx - 2, t + 2, cz + 2, s(Blocks.REDSTONE_BLOCK)); d.set(cx + 2, t + 2, cz + 2, s(Blocks.REDSTONE_BLOCK));
        d.set(cx - 2, t + 3, cz + 2, net.minecraft.block.Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST).with(StairsBlock.HALF, net.minecraft.block.enums.BlockHalf.TOP));
        d.set(cx + 2, t + 3, cz + 2, net.minecraft.block.Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.WEST).with(StairsBlock.HALF, net.minecraft.block.enums.BlockHalf.TOP));
        for (int sgn : new int[]{-1, 1}) { // horns: out to the side, then up and forward
            d.set(cx + 3 * sgn, t + 3, cz - 1, s(Blocks.BONE_BLOCK).with(PillarBlock.AXIS, Direction.Axis.X));
            d.set(cx + 4 * sgn, t + 3, cz - 1, s(Blocks.BONE_BLOCK).with(PillarBlock.AXIS, Direction.Axis.X));
            d.set(cx + 4 * sgn, t + 4, cz - 1, s(Blocks.BONE_BLOCK));
            d.set(cx + 4 * sgn, t + 5, cz, s(Blocks.BONE_BLOCK));
            d.set(cx + 4 * sgn, t + 6, cz + 1, s(Blocks.BONE_BLOCK));
        }
        return true;
    }

    /** Gravel Lands: oak trees growing out of gravel. */
    static boolean gravelOak(Draw d, Random r, StructureWorldAccess w, int x, int z) {
        int y = top(w, x, z);
        if (y < 62 || y > 220) return false;
        int h = 4 + r.nextInt(3);
        d.set(x, y - 1, z, Blocks.DIRT);
        for (int i = 0; i < h; i++) d.set(x, y + i, z, Blocks.OAK_LOG);
        BlockState lv = Blocks.OAK_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 1; dy++)
            if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) < 4 && d.air(x + dx, y + h + dy, z + dz)) d.set(x + dx, y + h + dy, z + dz, lv);
        return true;
    }

    /** The long, broken pathway from the camp (0,0) to Lakerek's Temple (+X), through the Far Lands walls. */
    static boolean lakerekPath(Draw d, StructureWorldAccess w, int x0, int z0) {
        if (x0 + 16 < 12 || x0 > Worlds.RIFT_X - 18) return false;
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            int pz = (int) Math.round(10 * Math.sin(x / 47.0) + 5 * N.sample(x / 80.0, 9)); // the path wobbles
            for (int z = pz - 1; z <= pz + 1; z++) {
                if (z < z0 || z >= z0 + 16) continue;
                int y = top(w, x, z);
                if (y > 130) { // a wall in the way: dig a tunnel through it at the ground level near the path's last height
                    y = 72;
                    for (int h = 0; h < 4; h++) d.set(x, y + h, z, Blocks.AIR);
                    if (Math.floorMod(x, 12) == 0 && z == pz) d.set(x, y + 3, z, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
                }
                d.set(x, y - 1, z, s(Math.floorMod(x * 3 + z, 7) == 0 ? Blocks.MOSSY_STONE_BRICKS : Math.floorMod(x + z * 5, 5) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS));
                d.foundation(x, y - 2, z, s(Blocks.COBBLESTONE), 40);
                any = true;
            }
        }
        return any;
    }
}
