package fun.kuzeyarcade.fracture.world;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotMode;
import net.minecraft.block.*;
import net.minecraft.block.entity.LecternBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTables;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

import static fun.kuzeyarcade.fracture.world.Draw.s;

/**
 * The fixed places of the Far Lands and the Underworld (our own builds, after the Unstable SMP lore).
 * Each one is built the first time a player comes near (or travels there), and remembered in Data.
 *
 * Underworld (middle = the Soul Keepers' lands):
 *   keep (0,0), Portal Hub (0,-70), Hall of Ten Statues (0,40..124) -> End portal -> the Wormhole -> the Forge
 *   and Halastair (0,200, deep down), Ritual Castle (-160,0), Respite + brewing tower + Deep Quarries (170,130),
 *   Graveyard (160,-150), OathBinder's Stronghold (-150,-190), and far west in the Astral: the Void Trials
 *   and the Citadel.
 * Far Lands: camp (0,0), Lakerek's Temple and the Forge portal (+X), the Far Lands Civilization (+Z),
 *   PlanetLord's Base (Wavy Lands), the City of Gods (Grass Hills), the Zam Empire Echo (Midnight Forest).
 */
final class Landmarks {
    private Landmarks() {}

    interface Builder { void build(ServerWorld w, Draw d, Random r, int x, int y, int z); }
    record Mark(String name, String label, RegistryKey<World> world, int x, int z, int radius, boolean flatten, Builder b) {}

    static final int HUB_Z = -70, HALL_Z = 40, FORGE_Z = 200, CASTLE_X = -160, RESPITE_X = 170, RESPITE_Z = 130,
            GRAVE_X = 160, GRAVE_Z = -150, OATH_X = -150, OATH_Z = -190, TRIALS_X = -1640, CITADEL_X = -2000, LAKEREK_X = 1300;
    static final int ASTRAL_Y = 84, FORGE_FLOOR = 10;

    static final List<Mark> ALL = new ArrayList<>();
    static {
        var U = Worlds.UNDERWORLD; var F = Worlds.FARLANDS;
        ALL.add(new Mark("keep", "The Soul Keepers' Keep", U, 0, 0, 14, false, Landmarks::keep));
        ALL.add(new Mark("portal_hub", "The Portal Hub", U, 0, HUB_Z, 26, false, Landmarks::portalHub));
        ALL.add(new Mark("hall", "The Hall of Ten Statues", U, 0, HALL_Z, 12, false, Landmarks::hall));
        ALL.add(new Mark("forge", "The Forge", U, 0, FORGE_Z, 14, false, Landmarks::forge));
        ALL.add(new Mark("ritual_castle", "The Ritual Castle", U, CASTLE_X, 0, 26, false, Landmarks::ritualCastle));
        ALL.add(new Mark("respite", "Respite", U, RESPITE_X, RESPITE_Z, 40, false, Landmarks::respite));
        ALL.add(new Mark("graveyard", "The Graveyard", U, GRAVE_X, GRAVE_Z, 24, false, Landmarks::graveyard));
        ALL.add(new Mark("oathbinder", "The OathBinder's Stronghold", U, OATH_X, OATH_Z, 22, false, Landmarks::oathbinder));
        ALL.add(new Mark("void_trials", "The Void Trials", U, TRIALS_X, 0, 30, false, Landmarks::voidTrials));
        ALL.add(new Mark("citadel", "The Citadel", U, CITADEL_X, 0, 26, false, Landmarks::citadel));
        ALL.add(new Mark("lakerek", "Lakerek's Temple", F, LAKEREK_X, 0, 22, true, Landmarks::lakerek));
        ALL.add(new Mark("civilization", "The Far Lands Civilization", F, 0, 300, 44, true, Landmarks::civilization));
        ALL.add(new Mark("planetlord", "PlanetLord's Base", F, 0, Zones.bandZ(Zones.Far.WAVY_LANDS), 22, true, Landmarks::planetlord));
        ALL.add(new Mark("city_of_gods", "The City of Gods", F, 0, Zones.bandZ(Zones.Far.GRASS_HILLS), 30, true, Landmarks::cityOfGods));
        ALL.add(new Mark("zam_echo", "The Zam Empire Echo", F, 0, Zones.bandZ(Zones.Far.MIDNIGHT_FOREST), 22, true, Landmarks::zamEcho));
    }

    static Mark mark(String name) { for (Mark m : ALL) if (m.name.equals(name)) return m; return null; }
    static int y(String name) { return Data.I.landmarks.getOrDefault(name, Integer.MIN_VALUE); }
    static boolean built(String name) { return Data.I.landmarks.containsKey(name); }

    /** Every second: build the places that a player is getting close to. */
    static void tick(MinecraftServer server) {
        for (Mark m : ALL) {
            if (built(m.name)) continue;
            ServerWorld w = server.getWorld(m.world);
            if (w == null) continue;
            for (ServerPlayerEntity p : w.getPlayers()) {
                double dx = p.getX() - m.x, dz = p.getZ() - m.z;
                if (dx * dx + dz * dz < 170 * 170) { ensure(server, m.name); break; }
            }
        }
    }

    /** Builds a place now if it isn't built yet, and gives its ground y. */
    static int ensure(MinecraftServer server, String name) {
        Mark m = mark(name);
        if (m == null) return Integer.MIN_VALUE;
        if (built(name)) return y(name);
        ServerWorld w = server.getWorld(m.world);
        if (w == null) return Integer.MIN_VALUE;
        int R = m.radius + 2;
        for (int cx = (m.x - R) >> 4; cx <= (m.x + R) >> 4; cx++) for (int cz = (m.z - R) >> 4; cz <= (m.z + R) >> 4; cz++) w.getChunk(cx, cz);
        Draw d = new Draw(w);
        int y;
        if (m.world == Worlds.FARLANDS) {
            y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, m.x, m.z);
            if (!w.getFluidState(new BlockPos(m.x, y - 1, m.z)).isEmpty()) y = 64;
            y = Math.max(64, Math.min(110, y));
        } else if (name.equals("void_trials") || name.equals("citadel")) {
            y = ASTRAL_Y;
        } else {
            y = d.floor(m.x, m.z, 236, 8);
            if (y == Integer.MIN_VALUE) y = 61;
        }
        Data.I.landmarks.put(name, y); // first, so a build never runs twice
        if (m.flatten) flatten(d, m.x - m.radius, m.z - m.radius, m.x + m.radius, m.z + m.radius, y, 40);
        m.b.build(w, d, w.getRandom(), m.x, y, m.z);
        if (name.equals("hall")) ensure(server, "forge"); // the Hall leads to the Wormhole and the Forge
        return y;
    }

    /** Make the ground flat: fill under, clear above (in the Far Lands this carves the build into the walls). */
    static void flatten(Draw d, int x1, int z1, int x2, int z2, int y, int clear) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            d.foundation(x, y - 4, z, s(Blocks.STONE), 60);
            for (int k = 2; k <= 3; k++) d.set(x, y - k, z, s(Blocks.DIRT));
            d.set(x, y - 1, z, s(Blocks.GRASS_BLOCK));
            for (int h = 0; h < clear; h++) d.set(x, y + h, z, s(Blocks.AIR));
        }
        // seal water and lava in the cut walls around, so nothing pours into the build
        for (int x = x1 - 2; x <= x2 + 2; x++) for (int z = z1 - 2; z <= z2 + 2; z++) {
            if (x >= x1 && x <= x2 && z >= z1 && z <= z2) continue;
            for (int h = -3; h < clear + 4; h++) if (!d.get(x, y + h, z).getFluidState().isEmpty()) d.set(x, y + h, z, s(Blocks.STONE));
        }
    }

    // ================================================================== Underworld

    /** The Soul Keepers' keep: dark walls, soul lanterns, lit lamps and prison cells. */
    static void keep(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 11, H = 8;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            boolean wall = Math.abs(dx) == R || Math.abs(dz) == R;
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 10);
            for (int dy = 0; dy <= H + 1; dy++) {
                BlockState st;
                if (dy == 0) st = s((dx + dz) % 4 == 0 ? Blocks.SOUL_SOIL : Blocks.POLISHED_BLACKSTONE_BRICKS);
                else if (dy == H + 1) st = s(Blocks.POLISHED_BLACKSTONE);
                else if (wall) st = s(dy % 4 == 2 && (dx + dz) % 3 == 0 ? Blocks.IRON_BARS : Blocks.BLACKSTONE);
                else st = s(Blocks.AIR);
                d.set(X + dx, fy + dy, Z + dz, st);
            }
        }
        for (int dy = 1; dy <= 3; dy++) for (int dx = -1; dx <= 1; dx++) { d.set(X + dx, fy + dy, Z - R, s(Blocks.AIR)); d.set(X + dx, fy + dy, Z + R, s(Blocks.AIR)); }
        for (int[] c : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            d.roofLamp(X + c[0], fy + H + 1, Z + c[1]);
            d.set(X + c[0], fy + 1, Z + c[1], s(Blocks.SOUL_LANTERN));
        }
        // prison cells along the east wall
        for (int c = -2; c <= 2; c++) {
            int cz = Z + c * 4;
            for (int dy = 1; dy <= 3; dy++) {
                d.set(X + R - 3, fy + dy, cz - 2, s(Blocks.BLACKSTONE));
                for (int dz = -1; dz <= 1; dz++) d.set(X + R - 3, fy + dy, cz + dz, s(Blocks.IRON_BARS));
            }
        }
    }

    /** The 20-Portal Hub: Soul Keepers guard twenty portals to the important places. */
    static void portalHub(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        int x1 = X - 12, x2 = X + 12, z1 = Z - 26, z2 = Z + 22;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) d.foundation(x, fy - 1, z, s(Blocks.BLACKSTONE), 10);
        d.room(x1, fy, z1, x2, fy + 10, z2, s(Blocks.POLISHED_BLACKSTONE_BRICKS), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE_TILES));
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++) if ((x + z) % 2 == 0) d.set(x, fy, z, s(Blocks.CRYING_OBSIDIAN));
        for (int x = X - 1; x <= X + 1; x++) for (int h = 1; h <= 4; h++) d.set(x, fy + h, z2, s(Blocks.AIR)); // door towards the keep
        for (int z = z1 + 3; z < z2; z += 6) { d.roofLamp(X - 4, fy + 9, z); d.roofLamp(X + 4, fy + 9, z); }
        for (int i = 0; i < Worlds.HUB.length; i++) {
            int[] g = hubGate(i, X, fy + 1, Z);
            boolean west = i % 2 == 0;
            // frame 4 wide x 5 tall against the side wall, the portal inside faces the middle of the hall
            for (int pass = 0; pass < 2; pass++) for (int a = -1; a <= 2; a++) for (int b = -1; b <= 3; b++) {
                boolean edge = a == -1 || a == 2 || b == -1 || b == 3;
                if (pass == 0 && edge) d.set(g[0], g[1] + b, g[2] + a, s(Blocks.OBSIDIAN));
                if (pass == 1 && !edge) d.raw(g[0], g[1] + b, g[2] + a, Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, Direction.Axis.Z));
            }
            d.set(g[0] + (west ? 1 : -1), g[1] + 4, g[2] + 1, Blocks.SOUL_LANTERN.getDefaultState());
            sign(w, d, g[0] + (west ? 1 : -1), g[1] + 3, g[2], west ? Direction.EAST : Direction.WEST, Worlds.HUB[i].label());
        }
    }

    /** A dark oak sign on a wall, with the text split over its lines. */
    static void sign(ServerWorld w, Draw d, int x, int y, int z, Direction facing, String text) {
        d.set(x, y, z, Blocks.DARK_OAK_WALL_SIGN.getDefaultState().with(WallSignBlock.FACING, facing));
        if (!(w.getBlockEntity(new BlockPos(x, y, z)) instanceof SignBlockEntity sb)) return;
        String[] words = text.split(" ");
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            if (cur.length() + word.length() + 1 > 14 && cur.length() > 0) { lines.add(cur.toString()); cur.setLength(0); }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        SignText t = new SignText();
        int start = lines.size() >= 3 ? 0 : 1;
        for (int i = 0; i < lines.size() && start + i < 4; i++) t = t.withMessage(start + i, Text.literal(lines.get(i)));
        t = t.withColor(net.minecraft.util.DyeColor.LIGHT_BLUE).withGlowing(true);
        sb.setText(t, true);
        sb.markDirty();
    }

    /** Where hub portal i stands: x, y (bottom of the opening), z (first of its two blocks). */
    static int[] hubGate(int i, int X, int y, int Z) {
        boolean west = i % 2 == 0;
        return new int[]{west ? X - 11 : X + 11, y, Z - 24 + (i / 2) * 4 + 1};
    }

    /** The Hall of Ten Statues: walking past them, the colour of the air changes. At the end, the End portal. */
    static void hall(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, z1 = Z, z2 = Z + 86;
        for (int x = X - 8; x <= X + 8; x++) for (int z = z1; z <= z2; z++) d.foundation(x, fy - 1, z, s(Blocks.DEEPSLATE_BRICKS), 10);
        d.room(X - 8, fy, z1, X + 8, fy + 14, z2, s(Blocks.DEEPSLATE_BRICKS), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE_TILES));
        for (int z = z1 + 1; z < z2; z++) d.set(X, fy, z, s(Blocks.CRIMSON_PLANKS)); // a red carpet of planks down the middle
        for (int x = X - 1; x <= X + 1; x++) for (int h = 1; h <= 5; h++) d.set(x, fy + h, z1, s(Blocks.AIR));
        for (int x = X - 2; x <= X + 2; x += 4) for (int h = 1; h <= 6; h++) d.set(x, fy + h, z1, s(Blocks.CHISELED_DEEPSLATE));
        // ten statues, five on each side; the one with the cape and sword might be Commander Underscore
        for (int i = 0; i < 10; i++) {
            boolean west = i % 2 == 0;
            int sx = west ? X - 5 : X + 5, sz = z1 + 8 + (i / 2) * 14;
            statue(d, sx, fy + 1, sz, west ? Direction.EAST : Direction.WEST, i == 5);
            if (i == 5) sign(w, d, sx - 2, fy + 1, sz, Direction.WEST, "Commander Underscore?");
            d.roofLamp(sx, fy + 13, sz);
        }
        // the End portal room at the end
        int pz = z2 - 6;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean edge = Math.abs(a) == 2 || Math.abs(b) == 2;
            boolean corner = Math.abs(a) == 2 && Math.abs(b) == 2;
            if (corner) continue;
            if (edge) {
                Direction face = a == -2 ? Direction.EAST : a == 2 ? Direction.WEST : b == -2 ? Direction.SOUTH : Direction.NORTH;
                d.set(X + a, fy, pz + b, Blocks.END_PORTAL_FRAME.getDefaultState().with(EndPortalFrameBlock.FACING, face).with(EndPortalFrameBlock.EYE, true));
            } else d.raw(X + a, fy, pz + b, s(Blocks.END_PORTAL));
        }
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.abs(a) == 3 || Math.abs(b) == 3) d.set(X + a, fy - 1, pz + b, s(Blocks.OBSIDIAN));
    }

    static void statue(Draw d, int x, int y, int z, Direction facing, boolean commander) {
        BlockState stone = s(Blocks.POLISHED_ANDESITE), dark = s(Blocks.POLISHED_DEEPSLATE);
        int fx = facing.getOffsetX();
        d.box(x - 1, y, z - 1, x + 1, y, z + 1, Blocks.CHISELED_STONE_BRICKS); // pedestal
        // legs, body, arms, head (about 2.5 times a player)
        d.box(x, y + 1, z - 1, x, y + 3, z - 1, stone); d.box(x, y + 1, z + 1, x, y + 3, z + 1, stone);
        d.box(x, y + 4, z - 1, x, y + 6, z + 1, stone);
        d.box(x, y + 4, z - 2, x, y + 6, z - 2, dark); d.box(x, y + 4, z + 2, x, y + 6, z + 2, dark);
        d.box(x, y + 7, z - 1, x, y + 8, z + 1, stone);
        d.set(x + fx, y + 8, z - 1, s(Blocks.SOUL_LANTERN)); // glowing eyes
        d.set(x + fx, y + 8, z + 1, s(Blocks.SOUL_LANTERN));
        if (commander) {
            d.box(x - fx, y + 3, z - 1, x - fx, y + 7, z + 1, Blocks.RED_WOOL); // cape
            for (int i = 0; i < 4; i++) d.set(x + fx, y + 5 + i, z + 2, s(i == 0 ? Blocks.DARK_OAK_FENCE : Blocks.IRON_BARS)); // sword
        }
    }

    /** The Wormhole and the Forge: a pit through broken layers of Overworld, Nether and End, then Halastair's hall. */
    static void forge(ServerWorld w, Draw d, Random r, int X, int surfaceY, int Z) {
        int bottom = FORGE_FLOOR;
        // Halastair's domed hall
        int R = 12;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) for (int dy = 0; dy <= 15; dy++) {
            double dd = Math.sqrt(dx * dx + dz * dz + (dy - 3) * (dy - 3) * (dy > 3 ? 0.9 : 0));
            int x = X + dx, yy = bottom + dy, z = Z + dz;
            if (dy == 0 && dd <= R + 1) d.set(x, yy, z, s((dx * dx + dz * dz) % 7 == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS));
            else if (dd < R) d.set(x, yy, z, s(Blocks.AIR));
            else if (dd < R + 1.5) d.set(x, yy, z, s(Blocks.BLACKSTONE));
        }
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            int lx = X + (int) Math.round(Math.cos(a) * 9), lz = Z + (int) Math.round(Math.sin(a) * 9);
            d.set(lx, bottom - 1, lz, s(Blocks.REDSTONE_BLOCK));
            d.set(lx, bottom, lz, Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
        }
        // the pool you land in at the bottom of the Wormhole
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (dx * dx + dz * dz <= 16) {
            d.set(X + dx, bottom - 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE));
            d.set(X + dx, bottom, Z + dz, s(Blocks.WATER)); // one deep: stops the fall, and you can't drown
        }
        // the Wormhole: an open shaft up to the Hall's End portal level, with broken layers of the three worlds
        int top = surfaceY - 4;
        for (int yy = bottom + 15; yy <= top; yy++) for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            double dd = Math.sqrt(dx * dx + dz * dz);
            if (dd < 5.5) d.set(X + dx, yy, Z + dz, s(Blocks.AIR));
            else if (dd < 6.6) d.set(X + dx, yy, Z + dz, s(Blocks.CRYING_OBSIDIAN));
        }
        int span = top - bottom - 15;
        layer(d, r, X, Z, bottom + 15 + span * 3 / 4, new Block[]{Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.STONE, Blocks.OAK_LEAVES, Blocks.COBBLESTONE});
        layer(d, r, X, Z, bottom + 15 + span / 2, new Block[]{Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE, Blocks.SOUL_SAND, Blocks.MAGMA_BLOCK, Blocks.NETHER_BRICKS});
        layer(d, r, X, Z, bottom + 15 + span / 4, new Block[]{Blocks.END_STONE, Blocks.PURPUR_BLOCK, Blocks.END_STONE_BRICKS, Blocks.OBSIDIAN, Blocks.PURPUR_PILLAR});
        // the sealed Forge Core: nobody has seen inside
        int cz = Z + R - 1;
        d.box(X - 3, bottom + 1, cz - 1, X + 3, bottom + 7, cz + 2, Blocks.GILDED_BLACKSTONE);
        d.box(X - 2, bottom + 1, cz - 1, X + 2, bottom + 5, cz - 1, Blocks.CRYING_OBSIDIAN);
        d.box(X - 1, bottom + 1, cz - 1, X + 1, bottom + 4, cz - 1, Blocks.IRON_BARS);
        d.set(X, bottom + 6, cz - 1, s(Blocks.RESPAWN_ANCHOR));
        // anvil, fires and tables of the forge
        d.set(X - 3, bottom + 1, Z + 6, s(Blocks.ANVIL)); d.set(X + 3, bottom + 1, Z + 6, s(Blocks.SMITHING_TABLE));
        d.set(X - 5, bottom + 1, Z + 4, s(Blocks.BLAST_FURNACE)); d.set(X + 5, bottom + 1, Z + 4, s(Blocks.SOUL_CAMPFIRE));
        // the way back up: a ladder shaft to the Paths
        int lx = X + R - 2;
        for (int yy = bottom + 1; yy < surfaceY + 6; yy++) {
            d.set(lx, yy, Z, s(Blocks.AIR)); d.set(lx - 1, yy, Z, s(Blocks.AIR));
            d.set(lx + 1, yy, Z, s(Blocks.BLACKSTONE));
            d.set(lx, yy, Z, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
            if (yy >= surfaceY && d.air(lx, yy + 1, Z) && d.air(lx, yy + 2, Z)) break;
        }
    }

    static void layer(Draw d, Random r, int X, int Z, int y, Block[] blocks) {
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double dd = Math.sqrt(dx * dx + dz * dz);
            if (dd > 5.5 || dd < 1.6 || r.nextInt(5) < 2) continue; // broken: holes everywhere, open in the middle
            d.set(X + dx, y, Z + dz, s(blocks[r.nextInt(blocks.length)]));
            if (r.nextInt(4) == 0) d.set(X + dx, y - 1, Z + dz, s(blocks[r.nextInt(blocks.length)]));
        }
    }

    /** The Ritual Castle: the Soul Keepers' blackstone headquarters. */
    static void ritualCastle(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 22, H = 14;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 12);
            d.set(X + dx, fy, Z + dz, s((dx + dz) % 5 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS));
            for (int h = 1; h <= H + 10; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            boolean wall = Math.abs(dx) == R || Math.abs(dz) == R;
            if (wall) {
                for (int h = 1; h <= H; h++) d.set(X + dx, fy + h, Z + dz, s(h % 5 == 0 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS));
                if ((dx + dz) % 2 == 0) d.set(X + dx, fy + H + 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
            }
        }
        // gate facing the keep (east)
        for (int dz = -2; dz <= 2; dz++) for (int h = 1; h <= 6; h++) d.set(X + R, fy + h, Z + dz, s(Blocks.AIR));
        for (int dz = -2; dz <= 2; dz++) d.set(X + R, fy + 7, Z + dz, s(Blocks.IRON_BARS));
        // four towers
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) {
            for (int h = 0; h <= H + 8; h++) d.disc(X + c[0], fy + h, Z + c[1], 4, s(h == H + 8 ? Blocks.POLISHED_BLACKSTONE : Blocks.BLACKSTONE));
            d.disc(X + c[0], fy + H + 9, Z + c[1], 2, s(Blocks.SOUL_FIRE.getDefaultState().isAir() ? Blocks.SOUL_SOIL : Blocks.SOUL_SOIL));
            d.set(X + c[0], fy + H + 10, Z + c[1], s(Blocks.SOUL_FIRE));
        }
        // the great hall with its roof
        int hr = 11, hh = 16;
        for (int dx = -hr; dx <= hr; dx++) for (int dz = -hr; dz <= hr; dz++) {
            boolean wall = Math.abs(dx) == hr || Math.abs(dz) == hr;
            for (int h = 1; h <= hh; h++) if (wall) d.set(X + dx, fy + h, Z + dz, s(h % 4 == 3 && (dx + dz) % 3 == 0 ? Blocks.IRON_BARS : Blocks.BLACKSTONE));
            d.set(X + dx, fy + hh + 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE));
        }
        for (int dz = -1; dz <= 1; dz++) for (int h = 1; h <= 4; h++) d.set(X + hr, fy + h, Z + dz, s(Blocks.AIR));
        for (int[] c : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}, {0, -8}, {0, 8}}) d.roofLamp(X + c[0], fy + hh, Z + c[1]);
        // the gold block in the middle (it makes the world stutter when you stand next to it)
        d.box(X - 1, fy + 1, Z - 1, X + 1, fy + 1, Z + 1, Blocks.GILDED_BLACKSTONE);
        d.set(X, fy + 2, Z, s(Blocks.GOLD_BLOCK));
        d.ring(X, fy + 1, Z, 4, s(Blocks.SOUL_SOIL));
        for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; d.set(X + (int) Math.round(Math.cos(a) * 3.6), fy + 2, Z + (int) Math.round(Math.sin(a) * 3.6), s(Blocks.SOUL_FIRE)); }
        // six trapped Withers under the roof, each in a cage hanging there (statues: they never wake up)
        for (int i = 0; i < 6; i++) {
            int wx = X - 7 + (i % 3) * 7, wz = Z + (i < 3 ? -6 : 6), wy = fy + hh - 5;
            d.box(wx - 2, wy - 1, wz - 2, wx + 2, wy + 3, wz + 2, Blocks.IRON_BARS);
            d.box(wx - 1, wy, wz - 1, wx + 1, wy + 2, wz + 1, Blocks.AIR);
            d.box(wx - 2, wy - 1, wz - 2, wx + 2, wy - 1, wz + 2, Blocks.POLISHED_BLACKSTONE);
            d.set(wx, wy, wz, s(Blocks.SOUL_SAND)); d.set(wx, wy + 1, wz, s(Blocks.SOUL_SAND));
            d.set(wx - 1, wy + 1, wz, s(Blocks.SOUL_SAND)); d.set(wx + 1, wy + 1, wz, s(Blocks.SOUL_SAND));
            for (int k = -1; k <= 1; k++) d.set(wx + k, wy + 2, wz, s(Blocks.WITHER_SKELETON_SKULL));
            d.set(wx, wy + 4, wz, Worlds.chain());
        }
        // hanging sacrifice cages in the courtyard
        for (int[] c : new int[][]{{-16, -16}, {16, -16}, {-16, 16}, {16, 16}, {-16, 0}, {0, -16}, {0, 16}}) {
            int cx = X + c[0], cz = Z + c[1], cy = fy + 6;
            d.box(cx - 1, cy, cz - 1, cx + 1, cy + 3, cz + 1, Blocks.IRON_BARS);
            d.box(cx, cy + 1, cz, cx, cy + 2, cz, Blocks.AIR);
            d.box(cx - 1, cy, cz - 1, cx + 1, cy, cz + 1, Blocks.POLISHED_BLACKSTONE_SLAB);
            for (int h = cy + 4; h <= fy + H + 1; h++) d.set(cx, h, cz, Worlds.chain());
            d.box(cx - 1, fy + H + 2, cz - 1, cx + 1, fy + H + 2, cz + 1, Blocks.POLISHED_BLACKSTONE);
        }
    }

    /** Respite: a Soul Keeper outpost by a lava lake, with a brewing tower and the old Deep Quarries. */
    static void respite(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        // plaza with a soul campfire
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 8);
            d.set(X + dx, fy, Z + dz, s((dx * dx + dz * dz) < 10 ? Blocks.POLISHED_BLACKSTONE : Blocks.DEEPSLATE_TILES));
            for (int h = 1; h < 8; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
        }
        d.set(X, fy + 1, Z, s(Blocks.SOUL_CAMPFIRE));
        for (int[] c : new int[][]{{-4, 0}, {4, 0}, {0, -4}, {0, 4}}) lamp(d, X + c[0], fy + 1, Z + c[1]);
        // four houses around it
        for (int[] c : new int[][]{{-15, -10}, {15, -10}, {-15, 10}, {15, 10}}) house(d, r, X + c[0], fy, Z + c[1]);
        // the brewing tower
        int tx = X, tz = Z - 18;
        for (int h = 0; h <= 22; h++) {
            d.disc(tx, fy + h, tz, 4, s(h % 6 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR));
            d.ring(tx, fy + h, tz, 4.5, s(h % 4 == 2 ? Blocks.TINTED_GLASS : Blocks.DEEPSLATE_BRICKS));
        }
        for (int h = 0; h < 22; h += 6) {
            d.set(tx - 2, fy + h + 1, tz, s(Blocks.BREWING_STAND)); d.set(tx + 2, fy + h + 1, tz, s(Blocks.CAULDRON));
            d.set(tx, fy + h + 1, tz + 2, s(Blocks.SOUL_LANTERN));
            for (int k = 1; k <= 6; k++) d.set(tx, fy + h + k, tz - 3, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH));
        }
        for (int h = 1; h <= 3; h++) d.set(tx, fy + h, tz + 4, s(Blocks.AIR));
        d.disc(tx, fy + 23, tz, 5, s(Blocks.DEEPSLATE_TILES));
        // the lava lake next to it
        int lx = X + 26, lz = Z + 6;
        for (int dx = -12; dx <= 12; dx++) for (int dz = -9; dz <= 9; dz++) {
            double e = (dx * dx) / 144.0 + (dz * dz) / 81.0;
            if (e > 1) continue;
            int depth = (int) (5 * (1 - e)) + 1;
            for (int k = 0; k < depth; k++) d.set(lx + dx, fy - k, lz + dz, s(Blocks.LAVA));
            if (e > 0.82) d.set(lx + dx, fy, lz + dz, s(Blocks.BASALT));
        }
        // the Deep Quarries: stepped pits cut into the deepslate
        int qx = X - 28, qz = Z + 4;
        for (int step = 0; step < 6; step++) {
            int hw = 10 - step;
            for (int dx = -hw; dx <= hw; dx++) for (int dz = -hw; dz <= hw; dz++) {
                d.set(qx + dx, fy - step, qz + dz, s(Blocks.AIR));
                d.set(qx + dx, fy - step - 1, qz + dz, s(r.nextInt(18) == 0 ? Blocks.DEEPSLATE_GOLD_ORE : r.nextInt(25) == 0 ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DEEPSLATE));
            }
        }
        d.set(qx, fy - 5, qz, s(Blocks.CHEST));
        if (w.getBlockEntity(new BlockPos(qx, fy - 5, qz)) instanceof net.minecraft.block.entity.ChestBlockEntity ch) ch.setLootTable(LootTables.ABANDONED_MINESHAFT_CHEST, r.nextLong());
        for (int i = 0; i < 4; i++) d.set(qx - 9 + i * 6, fy + 1, qz - 11, s(Blocks.SCAFFOLDING));
    }

    static void lamp(Draw d, int x, int y, int z) { WorldBuilds.lampPost(d, x, y, z); }

    static void house(Draw d, Random r, int x, int fy, int z) {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -3; dz <= 3; dz++) d.foundation(x + dx, fy - 1, z + dz, s(Blocks.BLACKSTONE), 8);
        d.room(x - 4, fy, z - 3, x + 4, fy + 5, z + 3, s(Blocks.DEEPSLATE_TILES), s(Blocks.DARK_OAK_PLANKS), s(Blocks.DEEPSLATE_TILE_SLAB));
        for (int[] c : new int[][]{{-4, -3}, {4, -3}, {-4, 3}, {4, 3}}) for (int h = 1; h <= 4; h++) d.set(x + c[0], fy + h, z + c[1], s(Blocks.DARK_OAK_LOG));
        int door = z < 0 ? 3 : -3;
        d.set(x, fy + 1, z + door, s(Blocks.AIR)); d.set(x, fy + 2, z + door, s(Blocks.AIR));
        d.set(x - 2, fy + 2, z + door, s(Blocks.IRON_BARS)); d.set(x + 2, fy + 2, z + door, s(Blocks.IRON_BARS));
        d.set(x - 3, fy + 1, z, s(Blocks.RED_BED)); d.set(x + 3, fy + 1, z, s(Blocks.BARREL));
        d.set(x, fy + 4, z, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }

    /** The Graveyard: monuments to banned players, half-destroyed bridges over a chasm. */
    static void graveyard(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        for (int dx = -20; dx <= 20; dx++) for (int dz = -20; dz <= 20; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.SOUL_SOIL), 8);
            d.set(X + dx, fy, Z + dz, s(r.nextInt(4) == 0 ? Blocks.COARSE_DIRT : Blocks.SOUL_SOIL));
            for (int h = 1; h < 10; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            if ((Math.abs(dx) == 20 || Math.abs(dz) == 20) && r.nextInt(5) != 0) { d.set(X + dx, fy + 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE_BRICK_WALL)); }
        }
        // the chasm through the middle
        for (int dx = -20; dx <= 20; dx++) for (int dz = -3; dz <= 3; dz++) for (int k = 0; k < 40; k++) d.set(X + dx, fy - k, Z + dz, s(Blocks.AIR));
        // half-destroyed bridges over it
        for (int bx : new int[]{X - 10, X + 8}) for (int dz = -4; dz <= 4; dz++) {
            if (bx > X && dz > 0) break; // this one broke in the middle
            for (int a = -1; a <= 1; a++) if (r.nextInt(6) != 0) d.set(bx + a, fy, Z + dz, s(Blocks.DARK_OAK_PLANKS));
            if (Math.abs(dz) == 4) for (int h = 1; h <= 2; h++) { d.set(bx - 2, fy + h, Z + dz, s(Blocks.DARK_OAK_FENCE)); d.set(bx + 2, fy + h, Z + dz, s(Blocks.DARK_OAK_FENCE)); }
        }
        // rows of gravestones and tall monuments
        for (int dx = -17; dx <= 17; dx += 4) for (int dz : new int[]{-16, -12, -8, 8, 12, 16}) {
            if (r.nextInt(6) == 0) continue;
            int gx = X + dx, gz = Z + dz;
            if (r.nextInt(7) == 0) { // a monument
                for (int h = 1; h <= 6; h++) d.set(gx, fy + h, gz, s(h == 6 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE));
                d.set(gx, fy + 7, gz, s(Blocks.SOUL_LANTERN));
            } else {
                d.set(gx, fy + 1, gz, s(r.nextBoolean() ? Blocks.COBBLED_DEEPSLATE_WALL : Blocks.STONE_BRICK_WALL));
                d.set(gx, fy + 2, gz, s(Blocks.STONE_BUTTON.getDefaultState().isAir() ? Blocks.AIR : Blocks.POLISHED_ANDESITE_SLAB));
                d.set(gx + 1, fy, gz, s(Blocks.PODZOL));
            }
        }
    }

    /** The OathBinder's Stronghold: a life-sized chessboard where some squares are traps over lava. */
    static void oathbinder(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, S = 3, half = 4 * S;
        for (int dx = -half - 3; dx < half + 3; dx++) for (int dz = -half - 3; dz < half + 3; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 10);
            for (int h = 1; h < 14; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            boolean board = dx >= -half && dx < half && dz >= -half && dz < half;
            if (!board) {
                d.set(X + dx, fy, Z + dz, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
                if (dx == -half - 3 || dz == -half - 3 || dx == half + 2 || dz == half + 2)
                    for (int h = 1; h <= 8; h++) d.set(X + dx, fy + h, Z + dz, s(h == 8 && (dx + dz) % 2 == 0 ? Blocks.AIR : Blocks.POLISHED_BLACKSTONE_BRICKS));
                continue;
            }
            int sx = Math.floorDiv(dx + half, S), sz = Math.floorDiv(dz + half, S);
            boolean white = (sx + sz) % 2 == 0;
            d.set(X + dx, fy, Z + dz, s(white ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE));
        }
        // trap squares: carpet over a pit of lava
        for (int t = 0; t < 7; t++) {
            int sx = 1 + r.nextInt(6), sz = 2 + r.nextInt(4);
            boolean white = (sx + sz) % 2 == 0;
            for (int a = 0; a < S; a++) for (int b = 0; b < S; b++) {
                int x = X - half + sx * S + a, z = Z - half + sz * S + b;
                d.set(x, fy - 3, z, s(Blocks.LAVA)); d.set(x, fy - 2, z, s(Blocks.AIR)); d.set(x, fy - 1, z, s(Blocks.AIR));
                d.set(x, fy, z, s(white ? Blocks.WHITE_CARPET : Blocks.BLACK_CARPET));
            }
        }
        // giant pieces on the back rows (quartz against blackstone)
        for (int sx = 0; sx < 8; sx++) for (int row : new int[]{0, 1, 6, 7}) {
            int x = X - half + sx * S + 1, z = Z - half + row * S + 1;
            BlockState mat = s(row < 2 ? Blocks.QUARTZ_BLOCK : Blocks.POLISHED_BLACKSTONE);
            boolean pawn = row == 1 || row == 6;
            int h = pawn ? 3 : (sx == 3 || sx == 4) ? 6 : 4;
            for (int k = 1; k <= h; k++) d.set(x, fy + k, z, mat);
            d.set(x, fy + h + 1, z, pawn ? mat : s(row < 2 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.CHISELED_POLISHED_BLACKSTONE));
        }
        // the OathBinder's throne behind the board
        int tz = Z + half + 1;
        d.box(X - 1, fy + 1, tz, X + 1, fy + 1, tz, Blocks.CRYING_OBSIDIAN);
        d.set(X, fy + 2, tz, Blocks.POLISHED_BLACKSTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
        d.lamp(X - 2, fy + 2, tz); d.lamp(X + 2, fy + 2, tz);
        for (int dx = -1; dx <= 1; dx++) for (int h = 1; h <= 4; h++) d.set(X + dx, fy + h, Z - half - 3, s(Blocks.AIR)); // entrance
    }

    /** The Void Trials: escape-room castles over the void, joined by glass bridges, leading to the Citadel. */
    static void voidTrials(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        // the bridge from the edge of the solid land out into the Astral
        int edgeX = Zones.ASTRAL_EDGE + 80;
        int ey = d.floor(edgeX, Z, 236, 8);
        if (ey == Integer.MIN_VALUE) ey = y;
        glassBridge(d, edgeX, ey - 1, X + 14, y - 1, Z);
        // three trials, each a small castle on its own island
        for (int i = 0; i < 3; i++) {
            int cx = X - i * 110;
            island(d, r, cx, y - 1, Z, 13);
            trialCastle(d, r, cx, y, Z, i);
            if (i < 2) glassBridge(d, cx - 10, y - 1, cx - 100, y - 1, Z);
        }
        glassBridge(d, X - 230, y - 1, CITADEL_X + 24, y - 1, Z);
    }

    static void island(Draw d, Random r, int cx, int y, int cz, int R) {
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double dd = Math.sqrt(dx * dx + dz * dz);
            if (dd > R) continue;
            int depth = (int) ((R - dd) * 0.8) + 1;
            for (int k = 0; k < depth; k++) d.set(cx + dx, y - k, cz + dz, s(k == 0 ? Blocks.END_STONE_BRICKS : r.nextBoolean() ? Blocks.END_STONE : Blocks.OBSIDIAN));
        }
    }

    static void glassBridge(Draw d, int x1, int y1, int x2, int y2, int z) {
        int n = Math.abs(x2 - x1);
        for (int i = 0; i <= n; i++) {
            int x = x1 + Integer.signum(x2 - x1) * i;
            int y = y1 + (int) Math.round((y2 - y1) * (i / (double) Math.max(1, n)));
            for (int a = -1; a <= 1; a++) d.set(x, y, z + a, s(Blocks.LIGHT_BLUE_STAINED_GLASS));
            d.set(x, y + 1, z - 2, s(Blocks.GLASS_PANE)); d.set(x, y + 1, z + 2, s(Blocks.GLASS_PANE));
            for (int h = 1; h <= 3; h++) for (int a = -1; a <= 1; a++) if (!d.get(x, y + h, z + a).isOf(Blocks.LIGHT_BLUE_STAINED_GLASS)) d.set(x, y + h, z + a, s(Blocks.AIR));
            if (i % 12 == 0) { d.set(x, y + 1, z - 2, s(Blocks.END_ROD)); }
        }
    }

    /** Trial 1: jump across floating blocks. Trial 2: swim up the water column. Trial 3: find the hidden lever. */
    static void trialCastle(Draw d, Random r, int cx, int y, int cz, int which) {
        int fy = y - 1, R = 8, H = 12;
        d.room(cx - R, fy, cz - R, cx + R, fy + H, cz + R, s(Blocks.PURPUR_BLOCK), s(Blocks.END_STONE_BRICKS), s(Blocks.PURPUR_BLOCK));
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) for (int h = 0; h <= H + 3; h++) d.set(cx + c[0], fy + h, cz + c[1], s(Blocks.PURPUR_PILLAR));
        // way in (east) and way out (west, up high for trials 1 and 2)
        for (int dz = -1; dz <= 1; dz++) for (int h = 1; h <= 3; h++) d.set(cx + R, fy + h, cz + dz, s(Blocks.AIR));
        d.roofLamp(cx, fy + H - 1, cz);
        switch (which) {
            case 0 -> { // the floor is gone: jump across floating blocks over the void
                for (int x = cx - R + 1; x < cx + R; x++) for (int z = cz - R + 1; z < cz + R; z++) for (int k = 0; k < 40; k++) d.set(x, fy - k, z, s(Blocks.AIR));
                for (int i = 0; i < 6; i++) d.set(cx + 5 - i * 2, fy + (i % 2), cz + (i % 3) - 1, s(Blocks.AMETHYST_BLOCK));
                d.set(cx + 7, fy, cz, s(Blocks.END_STONE_BRICKS));
                for (int dz = -1; dz <= 1; dz++) { d.set(cx - R + 1, fy, cz + dz, s(Blocks.END_STONE_BRICKS)); for (int h = 1; h <= 3; h++) d.set(cx - R, fy + h, cz + dz, s(Blocks.AIR)); }
            }
            case 1 -> { // a water column (water in the Underworld: the rules are broken here) up to the exit high in the wall
                d.box(cx - 2, fy + 1, cz - 1, cx - 2, fy + H - 2, cz + 1, Blocks.GLASS);
                for (int h = 1; h <= H - 3; h++) d.set(cx - 3, fy + h, cz, s(Blocks.WATER));
                d.set(cx - 3, fy, cz, s(Blocks.SOUL_SAND)); // bubbles push you up
                for (int h = H - 4; h <= H - 2; h++) d.set(cx - R, fy + h, cz, s(Blocks.AIR));
                d.set(cx - R - 1, fy + H - 5, cz, s(Blocks.END_STONE_BRICKS));
                for (int h = fy + H - 5; h > fy; h--) d.set(cx - R - 1, h, cz, h == fy + 1 ? s(Blocks.END_STONE_BRICKS) : Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
            }
            default -> { // an iron door; the lever that opens it is hidden behind a painting-like wall of glass
                d.set(cx - R, fy + 1, cz, Blocks.IRON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.EAST));
                d.set(cx - R, fy + 2, cz, Blocks.IRON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.EAST).with(DoorBlock.HALF, net.minecraft.block.enums.DoubleBlockHalf.UPPER));
                d.set(cx - R + 1, fy + 1, cz + 1, Blocks.STONE_PRESSURE_PLATE.getDefaultState());
                for (int k = 0; k < 4; k++) d.set(cx - 2 + k, fy + 1, cz - 4, s(Blocks.PURPUR_STAIRS));
                d.set(cx + 4, fy + 2, cz + R - 1, Blocks.LEVER.getDefaultState().with(LeverBlock.FACING, Direction.NORTH));
                d.set(cx - R + 1, fy + 3, cz, s(Blocks.SEA_LANTERN));
            }
        }
    }

    /** The Citadel: the great library of the Scholars, at the far western edge of the Astral. */
    static void citadel(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 18, H = 20;
        island(d, r, X, fy, Z, R + 6);
        d.room(X - R, fy, Z - R, X + R, fy + H, Z + R, s(Blocks.QUARTZ_BRICKS), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.QUARTZ_BLOCK));
        for (int dz = -2; dz <= 2; dz++) for (int h = 1; h <= 6; h++) d.set(X + R, fy + h, Z + dz, s(Blocks.AIR));
        // a dome and four towers
        for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) for (int dy = 0; dy <= 10; dy++) {
            double dd = Math.sqrt(dx * dx + dz * dz + dy * dy);
            if (dd < 10.5 && dd > 9.4) d.set(X + dx, fy + H + dy, Z + dz, s(Blocks.LIGHT_BLUE_STAINED_GLASS));
        }
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) for (int h = 0; h <= H + 10; h++) d.disc(X + c[0], fy + h, Z + c[1], 3, s(h > H + 7 ? Blocks.PURPUR_BLOCK : Blocks.QUARTZ_PILLAR));
        // shelves full of records, on two floors
        for (int floor = 0; floor < 2; floor++) {
            int by = fy + 1 + floor * 9;
            if (floor == 1) for (int dx = -R + 1; dx < R; dx++) for (int dz = -R + 1; dz < R; dz++) if (Math.abs(dx) > 6 || Math.abs(dz) > 6) d.set(X + dx, by - 1, Z + dz, s(Blocks.DARK_OAK_PLANKS));
            for (int row = -R + 3; row <= R - 3; row += 4) for (int k = -R + 2; k <= R - 2; k++) {
                if (Math.abs(k) < 4 || Math.abs(row) < 4) continue;
                for (int h = 0; h < 4; h++) d.set(X + k, by + h, Z + row, s(Blocks.BOOKSHELF));
            }
            for (int i = 0; i < 6; i++) d.roofLamp(X - 12 + i * 5, by + 7, Z);
        }
        for (int h = 1; h < 10; h++) d.set(X - R + 1, fy + h, Z, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.EAST));
        // lecterns with the records of history
        String[][] books = Worlds.records();
        for (int i = 0; i < books.length; i++) {
            int lx = X - 3 + (i % 4) * 2, lz = Z - 2 + (i / 4) * 4;
            d.set(lx, fy + 1, lz, Blocks.LECTERN.getDefaultState().with(LecternBlock.FACING, Direction.EAST).with(LecternBlock.HAS_BOOK, true));
            if (w.getBlockEntity(new BlockPos(lx, fy + 1, lz)) instanceof LecternBlockEntity le) le.setBook(book(books[i]));
        }
        d.set(X, fy + 1, Z + 6, s(Blocks.ENCHANTING_TABLE));
    }

    static ItemStack book(String[] b) {
        ItemStack it = new ItemStack(Items.WRITTEN_BOOK);
        List<RawFilteredPair<Text>> pages = new ArrayList<>();
        for (int i = 1; i < b.length; i++) pages.add(RawFilteredPair.of(Text.literal(b[i])));
        it.set(DataComponentTypes.WRITTEN_BOOK_CONTENT, new WrittenBookContentComponent(RawFilteredPair.of(b[0]), "The Scholars", 0, pages, true));
        return it;
    }

    // ================================================================== Far Lands

    /** Lakerek's Temple: a stepped temple with a grand staircase and the guarded portal to the Forge. */
    static void lakerek(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        for (int t = 0; t < 4; t++) {
            int R = 18 - t * 4;
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
                for (int h = 0; h < 4; h++) d.set(X + dx, fy + t * 4 + h, Z + dz, s((Math.abs(dx) == R || Math.abs(dz) == R) && h == 3 ? Blocks.CHISELED_STONE_BRICKS : (dx + dz + h) % 5 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS));
        }
        // the grand staircase up the west side (towards the camp)
        for (int i = 0; i <= 16; i++) for (int dz = -3; dz <= 3; dz++) {
            d.set(X - 22 + i, fy + i, Z + dz, Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST));
            d.foundation(X - 22 + i, fy + i - 1, Z + dz, s(Blocks.STONE_BRICKS), 20);
            if (Math.abs(dz) == 3 && i % 4 == 0) d.set(X - 22 + i, fy + i + 1, Z + dz, s(Blocks.LANTERN));
        }
        // the shrine on top with the Forge portal
        int ty = fy + 16;
        d.box(X - 3, ty, Z - 3, X + 3, ty, Z + 3, Blocks.POLISHED_DEEPSLATE);
        for (int pass = 0; pass < 2; pass++) for (int a = -2; a <= 1; a++) for (int b = 0; b <= 5; b++) {
            boolean edge = a == -2 || a == 1 || b == 0 || b == 5;
            if (pass == 0 && edge) d.set(X, ty + b, Z + a, s(b == 0 || r.nextInt(3) > 0 ? Blocks.OBSIDIAN : Blocks.CRYING_OBSIDIAN));
            if (pass == 1 && !edge) d.raw(X, ty + b, Z + a, Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, Direction.Axis.Z));
        }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int h = 1; h <= 5; h++) d.set(X + c[0], ty + h, Z + c[1], s(h == 5 ? Blocks.LANTERN : Blocks.STONE_BRICK_WALL));
    }

    /** The Far Lands Civilization: a medieval city carved into the walls, with three districts. */
    static void civilization(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 42;
        // city wall
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            if (Math.abs(dx) != R && Math.abs(dz) != R) continue;
            for (int h = 0; h <= 7; h++) d.set(X + dx, fy + h, Z + dz, s(h == 7 && (dx + dz) % 2 == 0 ? Blocks.AIR : Blocks.STONE_BRICKS));
        }
        for (int dx = -2; dx <= 2; dx++) for (int h = 1; h <= 5; h++) d.set(X + dx, fy + h, Z - R, s(Blocks.AIR)); // gate to the camp
        // streets
        for (int dx = -R + 1; dx < R; dx++) for (int dz = -2; dz <= 2; dz++) { d.set(X + dx, fy, Z + dz, s(Blocks.COBBLESTONE)); d.set(X + dz, fy, Z + dx, s(Blocks.COBBLESTONE)); }
        // Warriors district (north-west): barracks, training dummies, an arena
        for (int i = 0; i < 2; i++) house(d, r, X - 28, fy, Z - 28 + i * 12);
        for (int i = 0; i < 4; i++) { int tx = X - 12 - i * 4, tz = Z - 12; d.set(tx, fy + 1, tz, s(Blocks.OAK_FENCE)); d.set(tx, fy + 2, tz, s(Blocks.HAY_BLOCK)); d.set(tx, fy + 3, tz, s(Blocks.CARVED_PUMPKIN)); }
        d.ring(X - 20, fy, Z - 30, 7, s(Blocks.SAND));
        // Farmers district (north-east): fields with water and crops
        for (int dx = 6; dx <= 36; dx++) for (int dz = -36; dz <= -6; dz++) {
            boolean water = dx % 9 == 0;
            d.set(X + dx, fy, Z + dz, water ? s(Blocks.WATER) : Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7));
            if (!water) d.set(X + dx, fy + 1, Z + dz, (dz % 3 == 0 ? Blocks.CARROTS : dz % 3 == 1 ? Blocks.WHEAT : Blocks.POTATOES).getDefaultState());
        }
        house(d, r, X + 20, fy, Z - 2 - 6);
        // Builders district (south): half-built towers with scaffolding and a crane
        for (int i = 0; i < 3; i++) {
            int bx = X - 24 + i * 22, bz = Z + 22;
            int h = 8 + r.nextInt(10);
            for (int k = 0; k < h; k++) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++)
                if ((Math.abs(a) == 3 || Math.abs(b) == 3) && (k < h - 3 || r.nextBoolean())) d.set(bx + a, fy + 1 + k, bz + b, s(k % 4 == 3 ? Blocks.SPRUCE_PLANKS : Blocks.STONE_BRICKS));
            for (int k = 0; k < h + 2; k++) d.set(bx + 4, fy + 1 + k, bz, s(Blocks.SCAFFOLDING));
        }
        for (int k = 0; k < 20; k++) d.set(X + 30, fy + 1 + k, Z + 30, s(Blocks.SPRUCE_FENCE));
        for (int k = 0; k < 10; k++) d.set(X + 30 - k, fy + 20, Z + 30, s(Blocks.SPRUCE_PLANKS));
        for (int k = 0; k < 6; k++) d.set(X + 22, fy + 19 - k, Z + 30, Worlds.chain());
        // the scars of the TNT bombings
        for (int i = 0; i < 4; i++) d.ball(X - 30 + r.nextInt(60), fy, Z - 30 + r.nextInt(60), 3 + r.nextInt(3), s(Blocks.AIR));
        // the keep in the middle
        d.room(X - 6, fy, Z - 6, X + 6, fy + 10, Z + 6, s(Blocks.STONE_BRICKS), s(Blocks.POLISHED_ANDESITE), s(Blocks.DARK_OAK_PLANKS));
        for (int h = 1; h <= 3; h++) d.set(X, fy + h, Z - 6, s(Blocks.AIR));
        d.set(X, fy + 1, Z + 4, s(Blocks.LECTERN));
    }

    /** PlanetLord's Base: a rescue station in the Wavy Lands with enchanting, tree farms and crop farms. */
    static void planetlord(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        d.room(X - 8, fy, Z - 6, X + 8, fy + 7, Z + 6, s(Blocks.SPRUCE_PLANKS), s(Blocks.POLISHED_ANDESITE), s(Blocks.SPRUCE_SLAB));
        for (int h = 1; h <= 3; h++) d.set(X, fy + h, Z - 6, s(Blocks.AIR));
        // maxed enchanting setup: table + 15 bookshelves + anvil
        d.set(X - 4, fy + 1, Z, s(Blocks.ENCHANTING_TABLE));
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            if (Math.abs(a) != 2 && Math.abs(b) != 2) continue;
            if (a == 0 && b == -2) continue;
            d.set(X - 4 + a, fy + 1, Z + b, s(Blocks.BOOKSHELF)); d.set(X - 4 + a, fy + 2, Z + b, s(Blocks.BOOKSHELF));
        }
        d.set(X + 4, fy + 1, Z + 3, s(Blocks.ANVIL)); d.set(X + 5, fy + 1, Z + 3, s(Blocks.CRAFTING_TABLE));
        d.set(X + 6, fy + 1, Z + 3, s(Blocks.CHEST)); d.set(X + 4, fy + 1, Z - 3, s(Blocks.WHITE_BED));
        d.set(X, fy + 6, Z, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // tree farm (rows of spruce and birch trees)
        for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) {
            int tx = X - 12 + i * 6, tz = Z + 12 + j * 6;
            d.set(tx, fy, tz, s(Blocks.DIRT));
            tree(d, tx, fy + 1, tz, j == 0);
        }
        // crop farm
        for (int dx = 10; dx <= 20; dx++) for (int dz = -6; dz <= 6; dz++) {
            boolean water = dz == 0;
            d.set(X + dx, fy, Z + dz, water ? s(Blocks.WATER) : Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7));
            if (!water) d.set(X + dx, fy + 1, Z + dz, Blocks.WHEAT.getDefaultState().with(CropBlock.AGE, 7));
        }
        // a beacon so trapped players can find it
        d.box(X - 1, fy + 8, Z - 1, X + 1, fy + 8, Z + 1, Blocks.IRON_BLOCK);
        d.set(X, fy + 9, Z, s(Blocks.BEACON));
    }

    static void tree(Draw d, int x, int y, int z, boolean spruce) {
        BlockState log = s(spruce ? Blocks.SPRUCE_LOG : Blocks.BIRCH_LOG);
        BlockState lv = (spruce ? Blocks.SPRUCE_LEAVES : Blocks.BIRCH_LEAVES).getDefaultState().with(LeavesBlock.PERSISTENT, true);
        for (int i = 0; i < 6; i++) d.set(x, y + i, z, log);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 7; dy++)
            if (Math.abs(dx) + Math.abs(dz) <= (spruce ? 7 - dy : 3) && d.air(x + dx, y + dy, z + dz)) d.set(x + dx, y + dy, z + dz, lv);
    }

    /** The City of Gods: Serpentbound's golden, Olympus-style city (broken in places since NULL came). */
    static void cityOfGods(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 28;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) d.set(X + dx, fy, Z + dz, s((dx + dz) % 6 == 0 ? Blocks.GOLD_BLOCK : Blocks.SMOOTH_QUARTZ));
        // the great temple: columns, a golden roof, the throne
        int tr = 12;
        for (int dx = -tr; dx <= tr; dx += 3) for (int dz : new int[]{-tr, tr}) column(d, X + dx, fy + 1, Z + dz, 12);
        for (int dz = -tr + 3; dz < tr; dz += 3) for (int dx : new int[]{-tr, tr}) column(d, X + dx, fy + 1, Z + dz, 12);
        for (int dx = -tr - 1; dx <= tr + 1; dx++) for (int dz = -tr - 1; dz <= tr + 1; dz++) {
            d.set(X + dx, fy + 13, Z + dz, s(Blocks.SMOOTH_QUARTZ));
            int roofH = Math.max(0, 4 - Math.abs(dx) / 3);
            for (int h = 1; h <= roofH; h++) d.set(X + dx, fy + 13 + h, Z + dz, s(Blocks.GOLD_BLOCK));
        }
        d.box(X - 2, fy + 1, Z + 8, X + 2, fy + 1, Z + 10, Blocks.GOLD_BLOCK);
        d.set(X, fy + 2, Z + 9, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
        d.set(X - 1, fy + 2, Z + 9, s(Blocks.GOLD_BLOCK)); d.set(X + 1, fy + 2, Z + 9, s(Blocks.GOLD_BLOCK));
        for (int k = 0; k < 3; k++) d.set(X, fy + 3 + k, Z + 10, s(Blocks.GOLD_BLOCK));
        // smaller golden houses of the First Generation around the temple
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int hx = X + (int) (Math.cos(a) * 22), hz = Z + (int) (Math.sin(a) * 22);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int h = 1; h <= 4; h++)
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2 || h == 4) d.set(hx + dx, fy + h, hz + dz, s(h == 4 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_BRICKS));
        }
        // NULL's scars: black holes torn into the city
        for (int i = 0; i < 5; i++) {
            int bx = X - 24 + r.nextInt(48), bz = Z - 24 + r.nextInt(48);
            d.ball(bx, fy + 2, bz, 3 + r.nextInt(3), s(Blocks.AIR));
            d.disc(bx, fy - 1, bz, 3, s(Blocks.BLACK_CONCRETE));
        }
        // a pool where an echo of the past still plays out: an Elder Guardian (built once)
        int px = X - 20, pz = Z;
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int k = 0; k < 5; k++) d.set(px + dx, fy - k, pz + dz, s(Math.abs(dx) == 4 || Math.abs(dz) == 4 || k == 4 ? Blocks.PRISMARINE_BRICKS : Blocks.WATER));
        var eg = EntityType.ELDER_GUARDIAN.create(w, SpawnReason.STRUCTURE);
        if (eg != null) { eg.refreshPositionAndAngles(px + 0.5, fy - 2, pz + 0.5, 0, 0); eg.setPersistent(); eg.setCustomName(Text.literal("Echo of the Elder Guardian")); w.spawnEntity(eg); }
    }

    static void column(Draw d, int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) d.set(x, y + k, z, s(k == 0 || k == h - 1 ? Blocks.CHISELED_QUARTZ_BLOCK : k % 4 == 2 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_PILLAR));
    }

    /** The Zam Empire Echo: a ghostly copy of the old Zam Empire, made of pale glass and cobwebs. */
    static void zamEcho(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 18;
        BlockState ghost = s(Blocks.WHITE_STAINED_GLASS), ghost2 = s(Blocks.LIGHT_GRAY_STAINED_GLASS);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            boolean wall = Math.abs(dx) == R || Math.abs(dz) == R;
            if (wall) for (int h = 0; h <= 9; h++) if (r.nextInt(6) != 0) d.set(X + dx, fy + h, Z + dz, (h + dx + dz) % 3 == 0 ? ghost2 : ghost);
            if (!wall && r.nextInt(30) == 0) d.set(X + dx, fy + 1, Z + dz, s(Blocks.COBWEB));
        }
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) for (int h = 0; h <= 16; h++) d.disc(X + c[0], fy + h, Z + c[1], 3, h % 5 == 4 ? ghost2 : ghost);
        // the throne hall, all pale
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) for (int h = 0; h <= 12; h++)
            if ((Math.abs(dx) == 7 || Math.abs(dz) == 7 || h == 12) && r.nextInt(5) != 0) d.set(X + dx, fy + h, Z + dz, ghost);
        for (int h = 1; h <= 4; h++) for (int dx = -1; dx <= 1; dx++) { d.set(X + dx, fy + h, Z - 7, s(Blocks.AIR)); d.set(X + dx, fy + h, Z - R, s(Blocks.AIR)); }
        d.set(X, fy + 1, Z + 5, s(Blocks.QUARTZ_STAIRS));
        d.set(X, fy + 11, Z, s(Blocks.SEA_LANTERN));
    }
}
