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

    /** The Soul Keepers' keep: a dark castle with round corner towers, battlements, arched gates and a tall middle tower. */
    static void keep(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 11, H = 9;
        BlockState wall = s(Blocks.POLISHED_BLACKSTONE_BRICKS), trim = s(Blocks.CHISELED_POLISHED_BLACKSTONE), roof = s(Blocks.DEEPSLATE_TILES);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            boolean edge = Math.abs(dx) == R || Math.abs(dz) == R;
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 10);
            d.set(X + dx, fy, Z + dz, s((dx + dz) % 4 == 0 ? Blocks.SOUL_SOIL : Blocks.POLISHED_BLACKSTONE_BRICKS));
            for (int h = 1; h <= 30; h++) d.set(X + dx, fy + h, Z + dz, Arch.AIR);
            if (edge) for (int h = 1; h <= H; h++)
                d.set(X + dx, fy + h, Z + dz, h == H ? trim : (h % 4 == 2 && (dx + dz) % 3 == 0) ? s(Blocks.IRON_BARS) : h <= 2 ? s(Blocks.BLACKSTONE) : wall);
            else if (Math.abs(dx) == R - 1 || Math.abs(dz) == R - 1) d.set(X + dx, fy + H, Z + dz, Arch.slab(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, true)); // walk on the wall
        }
        Arch.crenels(d, X - R, Z - R, X + R, Z + R, fy + H + 1, wall);
        for (int k = -R + 4; k <= R - 4; k += 4) {
            if (Math.abs(k) <= 2) continue;
            Arch.buttress(d, X + k, fy, Z - R, Direction.NORTH, H - 2, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X + k, fy, Z + R, Direction.SOUTH, H - 2, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X - R, fy, Z + k, Direction.WEST, H - 2, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X + R, fy, Z + k, Direction.EAST, H - 2, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
        }
        Arch.archway(d, X, fy + 1, Z - R, 1, 5, Direction.EAST, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.SOUTH);
        Arch.archway(d, X, fy + 1, Z + R, 1, 5, Direction.EAST, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.NORTH);
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}})
            Arch.tower(d, X + c[0], fy, Z + c[1], 3, H + 6, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        // the tall middle tower
        int t = 4, th = 20;
        for (int dx = -t; dx <= t; dx++) for (int dz = -t; dz <= t; dz++) {
            boolean edge = Math.abs(dx) == t || Math.abs(dz) == t;
            for (int h = 1; h <= th; h++) {
                if (!edge) { if (h == 10) d.set(X + dx, fy + h, Z + dz, s(Blocks.DARK_OAK_PLANKS)); continue; }
                boolean corner = Math.abs(dx) == t && Math.abs(dz) == t;
                boolean win = !corner && Math.abs(dx + dz) % 4 == 0 && h % 6 >= 3 && h % 6 <= 4 && h > 6;
                d.set(X + dx, fy + h, Z + dz, corner ? trim : win ? s(Blocks.IRON_BARS) : h % 10 == 0 ? trim : wall);
            }
        }
        d.set(X, fy + 10, Z, Arch.AIR);
        for (int h = 1; h <= 10; h++) d.set(X, fy + h, Z + t - 1, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH));
        Arch.archway(d, X, fy + 1, Z - t, 1, 4, Direction.EAST, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.SOUTH);
        Arch.crenels(d, X - t, Z - t, X + t, Z + t, fy + th + 1, wall);
        Arch.pyramid(d, X - t + 2, Z - t + 2, X + t - 2, Z + t - 2, fy + th + 1, Blocks.DEEPSLATE_TILE_STAIRS, roof);
        for (int[] c : new int[][]{{-t, -t}, {t, -t}, {-t, t}, {t, t}}) { // little turrets on the corners
            for (int h = th + 1; h <= th + 3; h++) d.set(X + c[0], fy + h, Z + c[1], trim);
            Arch.cone(d, X + c[0], fy + th + 4, Z + c[1], 1.6, 4, roof);
        }
        d.roofLamp(X, fy + 9, Z);
        // soul lantern posts in the courtyard
        for (int[] c : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            for (int h = 1; h <= 3; h++) d.set(X + c[0], fy + h, Z + c[1], s(Blocks.POLISHED_BLACKSTONE_WALL));
            d.set(X + c[0], fy + 4, Z + c[1], s(Blocks.SOUL_LANTERN));
        }
        // prison cells along the east wall
        for (int c = -2; c <= 2; c++) {
            int cz = Z + c * 4;
            if (Math.abs(cz - Z) < 2) continue;
            for (int dy = 1; dy <= 3; dy++) {
                d.set(X + R - 3, fy + dy, cz - 2, s(Blocks.BLACKSTONE));
                for (int dz = -1; dz <= 1; dz++) d.set(X + R - 3, fy + dy, cz + dz, s(Blocks.IRON_BARS));
            }
            for (int dx = R - 3; dx < R; dx++) for (int dz = -2; dz <= 2; dz++) d.set(X + dx, fy + 4, cz + dz, s(Blocks.POLISHED_BLACKSTONE_SLAB));
        }
    }

    /** The 20-Portal Hub: a dark cathedral where Soul Keepers guard twenty portals to the important places. */
    static void portalHub(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, H = 12;
        int x1 = X - 12, x2 = X + 12, z1 = Z - 26, z2 = Z + 22;
        BlockState wall = s(Blocks.POLISHED_BLACKSTONE_BRICKS), trim = s(Blocks.CHISELED_POLISHED_BLACKSTONE), roof = s(Blocks.DEEPSLATE_TILES);
        for (int x = x1 - 3; x <= x2 + 3; x++) for (int z = z1 - 3; z <= z2 + 3; z++) {
            d.foundation(x, fy - 1, z, s(Blocks.BLACKSTONE), 10);
            for (int h = 1; h <= H + 18; h++) d.set(x, fy + h, z, Arch.AIR);
        }
        d.room(x1, fy, z1, x2, fy + H, z2, wall, s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE_TILES));
        for (int x = x1 + 1; x < x2; x++) for (int z = z1 + 1; z < z2; z++) if ((x + z) % 2 == 0) d.set(x, fy, z, s(Blocks.CRYING_OBSIDIAN));
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) if (x == x1 || x == x2 || z == z1 || z == z2) { d.set(x, fy + H, z, trim); d.set(x, fy + 1, z, s(Blocks.BLACKSTONE)); }
        Arch.gable(d, x1, z1, x2, z2, fy + H + 1, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, wall, false);
        // buttresses between the portals, tall purple windows above them
        for (int k = 0; k <= 11; k++) {
            int z = Z - 24 + 4 * k;
            if (z <= z1 || z >= z2) continue;
            Arch.buttress(d, x1, fy, z, Direction.WEST, H - 1, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, x2, fy, z, Direction.EAST, H - 1, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            for (int h = 8; h <= 10; h++) { d.set(x1, fy + h, z + 2, s(Blocks.PURPLE_STAINED_GLASS)); d.set(x2, fy + h, z + 2, s(Blocks.PURPLE_STAINED_GLASS)); }
        }
        // the big arched door (towards the keep) and the round windows
        Arch.archway(d, X, fy + 1, z2, 2, 7, Direction.EAST, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.NORTH);
        Arch.rose(d, X, fy + 8, z1, 3, true, s(Blocks.PURPLE_STAINED_GLASS), trim);
        Arch.rose(d, X, fy + H + 5, z2, 3, true, s(Blocks.MAGENTA_STAINED_GLASS), trim);
        // two bell towers on the front and two smaller ones at the back
        Arch.tower(d, x1, fy, z2, 3, H + 10, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        Arch.tower(d, x2, fy, z2, 3, H + 10, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        Arch.tower(d, x1, fy, z1, 2, H + 4, wall, trim, roof, null);
        Arch.tower(d, x2, fy, z1, 2, H + 4, wall, trim, roof, null);
        // a spire on the middle of the roof
        int ry = fy + H + 1 + 13;
        for (int h = 0; h <= 3; h++) d.box(X - 1, ry + h, Z - 2, X + 1, ry + h, Z, h == 3 ? trim : wall);
        Arch.cone(d, X, ry + 4, Z - 1, 2.4, 9, roof);
        d.set(X, ry + 13, Z - 1, s(Blocks.SOUL_LANTERN));
        Arch.vault(d, x1, z1, x2, z2, fy + H, 4, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, trim);
        for (int z = z1 + 4; z < z2 - 2; z += 8) Arch.chandelier(d, X, fy + H + 11, z, 7, s(Blocks.SOUL_LANTERN));
        // the portals with their signs
        for (int i = 0; i < Worlds.HUB.length; i++) {
            int[] g = hubGate(i, X, fy + 1, Z);
            boolean west = i % 2 == 0;
            for (int pass = 0; pass < 2; pass++) for (int a = -1; a <= 2; a++) for (int b = -1; b <= 3; b++) {
                boolean edge = a == -1 || a == 2 || b == -1 || b == 3;
                if (pass == 0 && edge) d.set(g[0], g[1] + b, g[2] + a, s(b == 3 && (a == -1 || a == 2) ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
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

    /** The Hall of Ten Statues: a long dark church. Walking past the statues, the colour of the air changes. At the end, the End portal. */
    static void hall(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, z1 = Z, z2 = Z + 86, H = 14;
        BlockState wall = s(Blocks.DEEPSLATE_BRICKS), trim = s(Blocks.CHISELED_DEEPSLATE), roof = s(Blocks.DEEPSLATE_TILES);
        for (int x = X - 11; x <= X + 11; x++) for (int z = z1 - 4; z <= z2 + 10; z++) {
            d.foundation(x, fy - 1, z, s(Blocks.DEEPSLATE_BRICKS), 10);
            for (int h = 1; h <= H + 14; h++) d.set(x, fy + h, z, Arch.AIR);
        }
        d.room(X - 8, fy, z1, X + 8, fy + H, z2, wall, s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE_TILES));
        for (int x = X - 8; x <= X + 8; x++) for (int z = z1; z <= z2; z++) if (Math.abs(x - X) == 8 || z == z1 || z == z2) d.set(x, fy + H, z, trim);
        Arch.gable(d, X - 8, z1, X + 8, z2, fy + H + 1, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, wall, false);
        Arch.vault(d, X - 8, z1, X + 8, z2, fy + H, 7, Blocks.DEEPSLATE_BRICK_STAIRS, trim);
        for (int z = z1 + 1; z < z2; z++) d.set(X, fy, z, s(Blocks.CRIMSON_PLANKS)); // a red carpet of planks down the middle
        // buttresses and tall red windows along both sides
        for (int z = z1 + 4; z < z2 - 2; z += 7) {
            Arch.buttress(d, X - 8, fy, z, Direction.WEST, H - 2, wall, Blocks.DEEPSLATE_BRICK_STAIRS);
            Arch.buttress(d, X + 8, fy, z, Direction.EAST, H - 2, wall, Blocks.DEEPSLATE_BRICK_STAIRS);
            for (int h = 7; h <= 11; h++) for (int sx : new int[]{X - 8, X + 8}) { d.set(sx, fy + h, z + 3, s(Blocks.RED_STAINED_GLASS)); d.set(sx, fy + h, z + 4, s(Blocks.RED_STAINED_GLASS)); }
        }
        // the front: an arched door between two towers, a round red window above
        Arch.archway(d, X, fy + 1, z1, 1, 6, Direction.EAST, Blocks.DEEPSLATE_BRICK_STAIRS, 1, Direction.SOUTH);
        for (int x = X - 2; x <= X + 2; x += 4) for (int h = 1; h <= 7; h++) d.set(x, fy + h, z1, trim);
        Arch.rose(d, X, fy + 11, z1, 3, true, s(Blocks.RED_STAINED_GLASS), trim);
        Arch.tower(d, X - 9, fy, z1, 3, H + 9, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        Arch.tower(d, X + 9, fy, z1, 3, H + 9, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        // a tall bell tower behind the End portal
        Arch.tower(d, X, fy, z2 + 5, 4, H + 14, wall, trim, roof, s(Blocks.SOUL_LANTERN));
        // ten statues, five on each side; the one with the cape and sword might be Commander Underscore
        for (int i = 0; i < 10; i++) {
            boolean west = i % 2 == 0;
            int sx = west ? X - 5 : X + 5, sz = z1 + 8 + (i / 2) * 14;
            statue(d, sx, fy + 1, sz, west ? Direction.EAST : Direction.WEST, i == 5);
            if (i == 5) sign(w, d, sx - 2, fy + 1, sz, Direction.WEST, "Commander Underscore?");
            if (west) Arch.chandelier(d, X, fy + H + 7, sz, 5, s(Blocks.SOUL_LANTERN));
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
        for (int[] c : new int[][]{{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) {
            for (int h = 1; h <= 4; h++) d.set(X + c[0], fy + h, pz + c[1], s(Blocks.OBSIDIAN));
            d.set(X + c[0], fy + 5, pz + c[1], s(Blocks.END_ROD));
        }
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

    /** The Wormhole and the Forge: a pit through broken layers of Overworld, Nether and End, then Halastair's domed hall. */
    static void forge(ServerWorld w, Draw d, Random r, int X, int surfaceY, int Z) {
        int bottom = FORGE_FLOOR;
        // Halastair's domed hall
        int R = 12;
        for (int dx = -R - 2; dx <= R + 2; dx++) for (int dz = -R - 2; dz <= R + 2; dz++) for (int dy = 0; dy <= 15; dy++) {
            double dd = Math.sqrt(dx * dx + dz * dz + (dy - 3) * (dy - 3) * (dy > 3 ? 0.9 : 0));
            int x = X + dx, yy = bottom + dy, z = Z + dz;
            if (dy == 0 && dd <= R + 1) d.set(x, yy, z, s((dx * dx + dz * dz) % 7 == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS));
            else if (dd < R) d.set(x, yy, z, s(Blocks.AIR));
            else if (dd < R + 1.5) d.set(x, yy, z, s((dy % 4 == 2) ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS));
        }
        // a ring of eight pillars holding the dome, with lava lamps between them
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + Math.PI / 8;
            int px = X + (int) Math.round(Math.cos(a) * 9.5), pz = Z + (int) Math.round(Math.sin(a) * 9.5);
            for (int h = 1; h <= 14 && d.air(px, bottom + h, pz); h++) d.set(px, bottom + h, pz, s(h == 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE : h % 5 == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE));
            d.set(px, bottom + 4, pz + (pz > Z ? -1 : 1), Blocks.SOUL_LANTERN.getDefaultState());
        }
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            int lx = X + (int) Math.round(Math.cos(a) * 7), lz = Z + (int) Math.round(Math.sin(a) * 7);
            d.set(lx, bottom - 1, lz, s(Blocks.REDSTONE_BLOCK));
            d.set(lx, bottom, lz, Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
        }
        // the pool you land in at the bottom of the Wormhole
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (dx * dx + dz * dz <= 16) {
            d.set(X + dx, bottom - 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE));
            d.set(X + dx, bottom, Z + dz, s(dx * dx + dz * dz > 12 ? Blocks.GILDED_BLACKSTONE : Blocks.WATER)); // one deep: stops the fall, and you can't drown
        }
        // the Wormhole: an open shaft up to the Hall's End portal level, with broken layers of the three worlds
        int top = surfaceY - 4;
        for (int yy = bottom + 15; yy <= top; yy++) for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            double dd = Math.sqrt(dx * dx + dz * dz);
            if (dd < 5.5) d.set(X + dx, yy, Z + dz, s(Blocks.AIR));
            else if (dd < 6.6) d.set(X + dx, yy, Z + dz, s((yy % 9 == 0) ? Blocks.OBSIDIAN : Blocks.CRYING_OBSIDIAN));
        }
        int span = top - bottom - 15;
        layer(d, r, X, Z, bottom + 15 + span * 3 / 4, new Block[]{Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.STONE, Blocks.OAK_LEAVES, Blocks.COBBLESTONE});
        layer(d, r, X, Z, bottom + 15 + span / 2, new Block[]{Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE, Blocks.SOUL_SAND, Blocks.MAGMA_BLOCK, Blocks.NETHER_BRICKS});
        layer(d, r, X, Z, bottom + 15 + span / 4, new Block[]{Blocks.END_STONE, Blocks.PURPUR_BLOCK, Blocks.END_STONE_BRICKS, Blocks.OBSIDIAN, Blocks.PURPUR_PILLAR});
        // the sealed Forge Core: a stepped golden tower with lava running down glass tubes. Nobody has seen inside.
        int cz = Z + R - 2;
        for (int k = 0; k < 4; k++) d.box(X - 4 + k, bottom + 1 + k * 3, cz - 1 + k / 2, X + 4 - k, bottom + 3 + k * 3, cz + 3, k % 2 == 0 ? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS);
        d.box(X - 2, bottom + 1, cz - 1, X + 2, bottom + 6, cz - 1, Blocks.CRYING_OBSIDIAN);
        d.box(X - 1, bottom + 1, cz - 1, X + 1, bottom + 4, cz - 1, Blocks.IRON_BARS);
        d.set(X - 1, bottom + 5, cz - 1, Arch.stairTop(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST));
        d.set(X + 1, bottom + 5, cz - 1, Arch.stairTop(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST));
        d.set(X, bottom + 8, cz - 1, s(Blocks.RESPAWN_ANCHOR));
        for (int sx : new int[]{X - 5, X + 5}) for (int h = 1; h <= 11; h++) {
            d.set(sx, bottom + h, cz, s(Blocks.ORANGE_STAINED_GLASS));
            d.set(sx, bottom + h, cz + 1, s(Blocks.LAVA));
            d.set(sx, bottom + h, cz + 2, s(Blocks.ORANGE_STAINED_GLASS));
            d.set(sx + (sx < X ? -1 : 1), bottom + h, cz + 1, s(Blocks.ORANGE_STAINED_GLASS));
        }
        for (int k = 0; k < 6; k++) d.set(X, bottom + 13 - k, cz - 2, Worlds.chain());
        // anvil, fires and tables of the forge
        d.set(X - 3, bottom + 1, Z + 4, s(Blocks.ANVIL)); d.set(X + 3, bottom + 1, Z + 4, s(Blocks.SMITHING_TABLE));
        d.set(X - 5, bottom + 1, Z + 2, s(Blocks.BLAST_FURNACE)); d.set(X + 5, bottom + 1, Z + 2, s(Blocks.SOUL_CAMPFIRE));
        d.set(X - 6, bottom + 1, Z - 2, s(Blocks.GRINDSTONE)); d.set(X + 6, bottom + 1, Z - 2, s(Blocks.LAVA_CAULDRON));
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

    /** The Ritual Castle: the Soul Keepers' blackstone headquarters, with red-roofed towers and a tall spire. */
    static void ritualCastle(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 22, H = 14;
        BlockState wall = s(Blocks.POLISHED_BLACKSTONE_BRICKS), trim = s(Blocks.CHISELED_POLISHED_BLACKSTONE), red = s(Blocks.RED_NETHER_BRICKS);
        for (int dx = -R - 3; dx <= R + 3; dx++) for (int dz = -R - 3; dz <= R + 3; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 12);
            for (int h = 1; h <= 60; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            if (Math.abs(dx) > R || Math.abs(dz) > R) continue;
            d.set(X + dx, fy, Z + dz, s((dx + dz) % 5 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS));
            boolean edge = Math.abs(dx) == R || Math.abs(dz) == R;
            if (edge) for (int h = 1; h <= H; h++) d.set(X + dx, fy + h, Z + dz, h == H ? trim : h <= 2 ? s(Blocks.BLACKSTONE) : wall);
            else if (Math.abs(dx) == R - 1 || Math.abs(dz) == R - 1) d.set(X + dx, fy + H, Z + dz, Arch.slab(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, true));
        }
        Arch.crenels(d, X - R, Z - R, X + R, Z + R, fy + H + 1, wall);
        for (int k = -R + 5; k <= R - 5; k += 5) {
            Arch.buttress(d, X + k, fy, Z - R, Direction.NORTH, H - 3, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X + k, fy, Z + R, Direction.SOUTH, H - 3, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X - R, fy, Z + k, Direction.WEST, H - 3, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
        }
        // the gatehouse facing the keep (east): an arch between two towers
        Arch.archway(d, X + R, fy + 1, Z, 2, 7, Direction.SOUTH, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.WEST);
        for (int dz = -2; dz <= 2; dz++) d.set(X + R + 1, fy + 8, Z + dz, s(Blocks.IRON_BARS));
        Arch.tower(d, X + R, fy, Z - 5, 3, H + 5, wall, trim, red, s(Blocks.SOUL_LANTERN));
        Arch.tower(d, X + R, fy, Z + 5, 3, H + 5, wall, trim, red, s(Blocks.SOUL_LANTERN));
        // four big corner towers with red roofs
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}})
            Arch.tower(d, X + c[0], fy, Z + c[1], 5, H + 8, s(Blocks.BLACKSTONE), trim, red, s(Blocks.SOUL_LANTERN));
        // the great hall with a pointed roof
        int hr = 11, hh = 16;
        for (int dx = -hr; dx <= hr; dx++) for (int dz = -hr; dz <= hr; dz++) {
            boolean edge = Math.abs(dx) == hr || Math.abs(dz) == hr;
            boolean win = edge && Math.abs(dx) != hr || edge && Math.abs(dz) != hr;
            for (int h = 1; h <= hh; h++) if (edge) {
                boolean glass = win && h >= 7 && h <= 12 && Math.floorMod(dx + dz, 4) == 0;
                d.set(X + dx, fy + h, Z + dz, glass ? s(Blocks.RED_STAINED_GLASS) : h == hh ? trim : s(Blocks.BLACKSTONE));
            }
            d.set(X + dx, fy + hh + 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE));
        }
        Arch.gable(d, X - hr, Z - hr, X + hr, Z + hr, fy + hh + 2, Blocks.BLACKSTONE_STAIRS, Blocks.BLACKSTONE_SLAB, s(Blocks.BLACKSTONE), true);
        for (int k = -hr + 3; k <= hr - 3; k += 6) {
            Arch.buttress(d, X + k, fy, Z - hr, Direction.NORTH, hh - 3, s(Blocks.BLACKSTONE), Blocks.BLACKSTONE_STAIRS);
            Arch.buttress(d, X + k, fy, Z + hr, Direction.SOUTH, hh - 3, s(Blocks.BLACKSTONE), Blocks.BLACKSTONE_STAIRS);
        }
        Arch.archway(d, X + hr, fy + 1, Z, 1, 5, Direction.SOUTH, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.WEST);
        // the spire on top of the hall
        int sy = fy + hh + 2;
        for (int h = 0; h <= 20; h++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
            if (!edge) continue;
            d.set(X + dx, sy + h, Z + dz, corner ? trim : (h % 6 >= 3 && h % 6 <= 4 && (dx == 0 || dz == 0)) ? s(Blocks.RED_STAINED_GLASS) : wall);
        }
        Arch.cone(d, X, sy + 21, Z, 3.6, 12, red);
        d.set(X, sy + 33, Z, s(Blocks.SOUL_LANTERN));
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
        // hanging sacrifice cages in the courtyard, on gallows
        for (int[] c : new int[][]{{-16, -16}, {16, -16}, {-16, 16}, {16, 16}, {-16, 0}, {0, -16}, {0, 16}}) {
            int cx = X + c[0], cz = Z + c[1], cy = fy + 6;
            d.box(cx - 1, cy, cz - 1, cx + 1, cy + 3, cz + 1, Blocks.IRON_BARS);
            d.box(cx, cy + 1, cz, cx, cy + 2, cz, Blocks.AIR);
            d.box(cx - 1, cy, cz - 1, cx + 1, cy, cz + 1, Blocks.POLISHED_BLACKSTONE_SLAB);
            d.set(cx, cy + 4, cz, Worlds.chain()); d.set(cx, cy + 5, cz, Worlds.chain());
            int gx = cx + (c[0] == 0 ? 3 : -Integer.signum(c[0]) * 3);
            for (int h = 1; h <= cy - fy + 6; h++) d.set(gx, fy + h, cz, s(Blocks.DARK_OAK_LOG));
            for (int k = Math.min(gx, cx); k <= Math.max(gx, cx); k++) d.set(k, cy + 6, cz, s(Blocks.DARK_OAK_PLANKS));
        }
    }

    /** Respite: a Soul Keeper village by a lava lake, with a brewing tower and the old Deep Quarries. */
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
        for (int[] c : new int[][]{{-15, -10}, {15, -10}, {-15, 10}, {15, 10}}) house(d, r, X + c[0], fy, Z + c[1], Arch.SOUL, c[1] < 0 ? Direction.SOUTH : Direction.NORTH);
        // the brewing tower
        int tx = X, tz = Z - 18;
        for (int h = 0; h <= 22; h++) {
            d.disc(tx, fy + h, tz, 4, s(h % 6 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR));
            d.ring(tx, fy + h, tz, 4.5, s(h % 4 == 2 ? Blocks.TINTED_GLASS : h % 11 == 10 ? Blocks.CHISELED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS));
        }
        for (int h = 0; h < 22; h += 6) {
            d.set(tx - 2, fy + h + 1, tz, s(Blocks.BREWING_STAND)); d.set(tx + 2, fy + h + 1, tz, s(Blocks.CAULDRON));
            d.set(tx, fy + h + 1, tz + 2, s(Blocks.SOUL_LANTERN));
            for (int k = 1; k <= 6; k++) d.set(tx, fy + h + k, tz - 3, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH));
        }
        Arch.archway(d, tx, fy + 1, tz + 4, 0, 3, Direction.EAST, Blocks.DEEPSLATE_BRICK_STAIRS, 1, Direction.NORTH);
        d.ring(tx, fy + 23, tz, 5.6, s(Blocks.CHISELED_DEEPSLATE));
        d.disc(tx, fy + 23, tz, 5, s(Blocks.DEEPSLATE_TILES));
        Arch.cone(d, tx, fy + 24, tz, 6, 14, s(Blocks.DEEPSLATE_TILES));
        d.set(tx, fy + 38, tz, s(Blocks.SOUL_LANTERN));
        // the lava lake next to it
        int lx = X + 26, lz = Z + 6;
        for (int dx = -12; dx <= 12; dx++) for (int dz = -9; dz <= 9; dz++) {
            double e = (dx * dx) / 144.0 + (dz * dz) / 81.0;
            if (e > 1) continue;
            int depth = (int) (5 * (1 - e)) + 1;
            for (int k = 0; k < depth; k++) d.set(lx + dx, fy - k, lz + dz, s(Blocks.LAVA));
            if (e > 0.82) d.set(lx + dx, fy, lz + dz, s(Blocks.BASALT));
        }
        // a little wooden dock over the lava
        for (int k = -13; k <= -6; k++) { d.set(lx + k, fy + 1, lz, Arch.slab(Blocks.DARK_OAK_SLAB, false)); if (k % 3 == 0) { d.set(lx + k, fy + 1, lz - 1, s(Blocks.DARK_OAK_FENCE)); d.set(lx + k, fy + 1, lz + 1, s(Blocks.DARK_OAK_FENCE)); } }
        // the Deep Quarries: stepped pits cut into the deepslate, with a crane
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
        for (int h = 1; h <= 12; h++) d.set(qx - 11, fy + h, qz - 11, s(Blocks.DARK_OAK_LOG));
        for (int k = 0; k <= 9; k++) d.set(qx - 11 + k, fy + 12, qz - 11 + k, s(Blocks.DARK_OAK_PLANKS));
        for (int k = 0; k < 8; k++) d.set(qx - 2, fy + 11 - k, qz - 2, Worlds.chain());
        d.set(qx - 2, fy + 3, qz - 2, s(Blocks.BARREL));
    }

    static void lamp(Draw d, int x, int y, int z) { WorldBuilds.lampPost(d, x, y, z); }

    static void house(Draw d, Random r, int x, int fy, int z, Arch.Style st, Direction door) {
        Arch.house(d, x - 4, fy, z - 3, x + 4, z + 3, 5, st, door, true);
        d.set(x - 3, fy + 1, z, s(Blocks.RED_BED)); d.set(x + 3, fy + 1, z - 1, s(Blocks.BARREL));
        d.set(x + 3, fy + 1, z + 1, s(Blocks.CRAFTING_TABLE));
    }

    /** The Graveyard: monuments to banned players, a chapel, half-destroyed bridges over a chasm. */
    static void graveyard(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        for (int dx = -20; dx <= 20; dx++) for (int dz = -20; dz <= 20; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.SOUL_SOIL), 8);
            d.set(X + dx, fy, Z + dz, s(r.nextInt(4) == 0 ? Blocks.COARSE_DIRT : Blocks.SOUL_SOIL));
            for (int h = 1; h < 24; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            boolean edge = Math.abs(dx) == 20 || Math.abs(dz) == 20;
            if (edge && Math.abs(dx) > 3) {
                boolean post = (dx + dz) % 4 == 0;
                d.set(X + dx, fy + 1, Z + dz, s(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
                d.set(X + dx, fy + 2, Z + dz, s(post ? Blocks.POLISHED_BLACKSTONE_BRICK_WALL : Blocks.IRON_BARS));
                if (post) d.set(X + dx, fy + 3, Z + dz, s(Blocks.SOUL_LANTERN));
            }
        }
        // the gate (north)
        for (int sx : new int[]{X - 3, X + 3}) { for (int h = 1; h <= 5; h++) d.set(sx, fy + h, Z - 20, s(Blocks.POLISHED_DEEPSLATE)); d.set(sx, fy + 6, Z - 20, s(Blocks.SOUL_LANTERN)); }
        for (int k = -3; k <= 3; k++) d.set(X + k, fy + 5, Z - 20, Math.abs(k) == 2 ? Arch.stairTop(Blocks.DEEPSLATE_BRICK_STAIRS, k < 0 ? Direction.WEST : Direction.EAST) : Math.abs(k) < 2 ? Arch.slab(Blocks.DEEPSLATE_BRICK_SLAB, true) : s(Blocks.POLISHED_DEEPSLATE));
        // the chasm through the middle
        for (int dx = -20; dx <= 20; dx++) for (int dz = -3; dz <= 3; dz++) for (int k = 0; k < 40; k++) d.set(X + dx, fy - k, Z + dz, s(Blocks.AIR));
        // half-destroyed bridges over it
        for (int bx : new int[]{X - 10, X + 8}) for (int dz = -4; dz <= 4; dz++) {
            if (bx > X && dz > 0) break; // this one broke in the middle
            for (int a = -1; a <= 1; a++) if (r.nextInt(6) != 0) d.set(bx + a, fy, Z + dz, s(Blocks.DARK_OAK_PLANKS));
            if (Math.abs(dz) == 4) for (int h = 1; h <= 2; h++) { d.set(bx - 2, fy + h, Z + dz, s(Blocks.DARK_OAK_FENCE)); d.set(bx + 2, fy + h, Z + dz, s(Blocks.DARK_OAK_FENCE)); }
        }
        // rows of gravestones and tall monuments
        for (int dx = -17; dx <= 3; dx += 4) for (int dz : new int[]{-16, -12, -8, 8, 12, 16}) {
            if (r.nextInt(6) == 0) continue;
            int gx = X + dx, gz = Z + dz;
            if (r.nextInt(6) == 0) { // a monument: a pointed stone with a lantern
                d.set(gx, fy + 1, gz, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
                for (int h = 2; h <= 6; h++) d.set(gx, fy + h, gz, s(Blocks.POLISHED_DEEPSLATE));
                d.set(gx, fy + 7, gz, s(Blocks.POLISHED_DEEPSLATE_WALL));
                d.set(gx, fy + 8, gz, s(Blocks.SOUL_LANTERN));
                for (Direction dir : Direction.Type.HORIZONTAL) d.set(gx + dir.getOffsetX(), fy + 1, gz + dir.getOffsetZ(), Arch.stair(Blocks.POLISHED_DEEPSLATE_STAIRS, dir.getOpposite()));
            } else {
                d.set(gx, fy + 1, gz, s(r.nextBoolean() ? Blocks.COBBLED_DEEPSLATE_WALL : Blocks.STONE_BRICK_WALL));
                d.set(gx, fy + 2, gz, s(Blocks.POLISHED_ANDESITE_SLAB));
                d.set(gx + 1, fy, gz, s(Blocks.PODZOL));
            }
        }
        // the chapel of the lost, with a bell tower (east side)
        Arch.Style grave = new Arch.Style(s(Blocks.COBBLED_DEEPSLATE), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.DEEPSLATE_BRICKS), s(Blocks.POLISHED_DEEPSLATE),
                Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, s(Blocks.COBBLED_DEEPSLATE), s(Blocks.PURPLE_STAINED_GLASS_PANE));
        int cx1 = X + 9, cx2 = X + 17, cz1 = Z - 18, cz2 = Z - 6;
        Arch.house(d, cx1, fy, cz1, cx2, cz2, 7, grave, Direction.SOUTH, false);
        int bx = X + 13, bz = cz2 - 1;
        for (int h = 8; h <= 17; h++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++)
            if (Math.abs(a) == 1 || Math.abs(b) == 1) d.set(bx + a, fy + h, bz + b, (h >= 14 && h <= 15 && (a == 0 || b == 0)) ? Arch.AIR : s(Blocks.POLISHED_DEEPSLATE));
        d.set(bx, fy + 15, bz, s(Blocks.BELL));
        Arch.pyramid(d, bx - 1, bz - 1, bx + 1, bz + 1, fy + 18, Blocks.DEEPSLATE_TILE_STAIRS, s(Blocks.DEEPSLATE_TILES));
        d.set(bx, fy + 21, bz, s(Blocks.SOUL_LANTERN));
        d.set(X + 13, fy + 1, cz1 + 2, s(Blocks.CHISELED_POLISHED_BLACKSTONE)); d.set(X + 13, fy + 2, cz1 + 2, s(Blocks.SOUL_LANTERN));
        for (int k = cz1 + 4; k < cz2 - 1; k += 2) { d.set(X + 11, fy + 1, k, Arch.stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH)); d.set(X + 15, fy + 1, k, Arch.stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH)); }
    }

    /** The OathBinder's Stronghold: a walled court with towers, a life-sized chessboard where some squares are traps over lava. */
    static void oathbinder(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, S = 3, half = 4 * S;
        BlockState wall = s(Blocks.POLISHED_BLACKSTONE_BRICKS), trim = s(Blocks.CHISELED_POLISHED_BLACKSTONE);
        for (int dx = -half - 6; dx < half + 6; dx++) for (int dz = -half - 6; dz < half + 6; dz++) {
            d.foundation(X + dx, fy - 1, Z + dz, s(Blocks.BLACKSTONE), 10);
            for (int h = 1; h < 30; h++) d.set(X + dx, fy + h, Z + dz, s(Blocks.AIR));
            if (dx < -half - 3 || dz < -half - 3 || dx > half + 2 || dz > half + 2) continue;
            boolean board = dx >= -half && dx < half && dz >= -half && dz < half;
            if (!board) {
                d.set(X + dx, fy, Z + dz, s(Blocks.POLISHED_BLACKSTONE_BRICKS));
                if (dx == -half - 3 || dz == -half - 3 || dx == half + 2 || dz == half + 2)
                    for (int h = 1; h <= 8; h++) d.set(X + dx, fy + h, Z + dz, h == 8 ? trim : wall);
                continue;
            }
            int sx = Math.floorDiv(dx + half, S), sz = Math.floorDiv(dz + half, S);
            boolean white = (sx + sz) % 2 == 0;
            d.set(X + dx, fy, Z + dz, s(white ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE));
        }
        int a1 = -half - 3, a2 = half + 2;
        Arch.crenels(d, X + a1, Z + a1, X + a2, Z + a2, fy + 9, wall);
        for (int[] c : new int[][]{{a1, a1}, {a2, a1}, {a1, a2}, {a2, a2}})
            Arch.tower(d, X + c[0], fy, Z + c[1], 3, 13, wall, trim, s(Blocks.DEEPSLATE_TILES), s(Blocks.SOUL_LANTERN));
        for (int k = a1 + 5; k <= a2 - 5; k += 5) {
            Arch.buttress(d, X + a1, fy, Z + k, Direction.WEST, 6, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
            Arch.buttress(d, X + a2, fy, Z + k, Direction.EAST, 6, wall, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS);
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
        // giant chess pieces on the back rows (quartz against blackstone), each with its own shape
        for (int sx = 0; sx < 8; sx++) for (int row : new int[]{0, 1, 6, 7}) {
            int x = X - half + sx * S + 1, z = Z - half + row * S + 1;
            boolean light = row < 2;
            Block mat = light ? Blocks.QUARTZ_BLOCK : Blocks.POLISHED_BLACKSTONE, slabB = light ? Blocks.QUARTZ_SLAB : Blocks.POLISHED_BLACKSTONE_SLAB;
            Block wallB = light ? Blocks.DIORITE_WALL : Blocks.POLISHED_BLACKSTONE_WALL, stairsB = light ? Blocks.QUARTZ_STAIRS : Blocks.POLISHED_BLACKSTONE_STAIRS;
            for (Direction dir : Direction.Type.HORIZONTAL) d.set(x + dir.getOffsetX(), fy + 1, z + dir.getOffsetZ(), Arch.stair(stairsB, dir.getOpposite()));
            d.set(x, fy + 1, z, s(mat));
            String kind = (row == 1 || row == 6) ? "pawn" : sx == 0 || sx == 7 ? "rook" : sx == 1 || sx == 6 ? "knight" : sx == 2 || sx == 5 ? "bishop" : sx == 3 ? "queen" : "king";
            switch (kind) {
                case "pawn" -> { d.set(x, fy + 2, z, s(wallB)); d.set(x, fy + 3, z, s(mat)); }
                case "rook" -> { d.set(x, fy + 2, z, s(mat)); d.set(x, fy + 3, z, s(mat)); for (Direction dir : Direction.Type.HORIZONTAL) d.set(x + dir.getOffsetX(), fy + 4, z + dir.getOffsetZ(), Arch.slab(slabB, false)); }
                case "knight" -> { d.set(x, fy + 2, z, s(mat)); d.set(x, fy + 3, z, s(mat)); d.set(x, fy + 4, z + (light ? 1 : -1), s(mat)); d.set(x, fy + 4, z, Arch.stair(stairsB, light ? Direction.NORTH : Direction.SOUTH)); }
                case "bishop" -> { d.set(x, fy + 2, z, s(wallB)); d.set(x, fy + 3, z, s(mat)); d.set(x, fy + 4, z, s(mat)); d.set(x, fy + 5, z, s(wallB)); }
                case "queen" -> { for (int h = 2; h <= 4; h++) d.set(x, fy + h, z, s(h == 2 ? wallB : mat)); d.set(x, fy + 5, z, s(light ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.CHISELED_POLISHED_BLACKSTONE)); for (Direction dir : Direction.Type.HORIZONTAL) d.set(x + dir.getOffsetX(), fy + 5, z + dir.getOffsetZ(), s(wallB)); }
                default -> { for (int h = 2; h <= 5; h++) d.set(x, fy + h, z, s(h == 2 ? wallB : mat)); d.set(x, fy + 6, z, s(wallB)); d.set(x, fy + 7, z, s(light ? Blocks.GOLD_BLOCK : Blocks.CRYING_OBSIDIAN)); }
            }
        }
        // the OathBinder's throne behind the board, under a red canopy
        int tz = Z + half + 1;
        d.box(X - 1, fy + 1, tz, X + 1, fy + 1, tz, Blocks.CRYING_OBSIDIAN);
        d.set(X, fy + 2, tz, Blocks.POLISHED_BLACKSTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
        d.lamp(X - 2, fy + 2, tz); d.lamp(X + 2, fy + 2, tz);
        for (int[] c : new int[][]{{-2, -1}, {2, -1}, {-2, 1}, {2, 1}}) for (int h = 1; h <= 5; h++) d.set(X + c[0], fy + h, tz + c[1], s(Blocks.CRIMSON_STEM));
        Arch.pyramid(d, X - 1, tz, X + 1, tz, fy + 6, Blocks.CRIMSON_STAIRS, s(Blocks.CRIMSON_PLANKS));
        Arch.archway(d, X, fy + 1, Z - half - 3, 1, 5, Direction.EAST, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, 1, Direction.SOUTH);
        for (int sx : new int[]{X - 3, X + 3}) { for (int h = 1; h <= 10; h++) d.set(sx, fy + h, Z - half - 3, trim); d.set(sx, fy + 11, Z - half - 3, s(Blocks.SOUL_LANTERN)); }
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
        BlockState purpur = s(Blocks.PURPUR_BLOCK), pillar = s(Blocks.PURPUR_PILLAR);
        d.room(cx - R, fy, cz - R, cx + R, fy + H, cz + R, purpur, s(Blocks.END_STONE_BRICKS), purpur);
        for (int x = cx - R; x <= cx + R; x++) for (int z = cz - R; z <= cz + R; z++) {
            boolean edge = Math.abs(x - cx) == R || Math.abs(z - cz) == R;
            if (!edge) continue;
            d.set(x, fy + H, z, s(Blocks.END_STONE_BRICKS));
            if ((x + z) % 4 == 0 && Math.abs(x - cx) != R | Math.abs(z - cz) != R) for (int h = 5; h <= 8; h++) d.set(x, fy + h, z, s(Blocks.MAGENTA_STAINED_GLASS));
        }
        Arch.crenels(d, cx - R, cz - R, cx + R, cz + R, fy + H + 1, purpur);
        // round towers on the corners with pointed purple roofs
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}})
            Arch.tower(d, cx + c[0], fy, cz + c[1], 2, H + 4, pillar, s(Blocks.END_STONE_BRICKS), purpur, s(Blocks.END_ROD));
        // a spire on the roof
        for (int h = 1; h <= 5; h++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++)
            if (Math.abs(a) == 2 || Math.abs(b) == 2) d.set(cx + a, fy + H + h, cz + b, (h == 3 && (a == 0 || b == 0)) ? s(Blocks.MAGENTA_STAINED_GLASS) : pillar);
        d.box(cx - 2, fy + H + 6, cz - 2, cx + 2, fy + H + 6, cz + 2, Blocks.END_STONE_BRICKS);
        Arch.cone(d, cx, fy + H + 7, cz, 3.2, 9, purpur);
        d.set(cx, fy + H + 16, cz, s(Blocks.END_ROD));
        // way in (east, an arch) and way out (west, up high for trials 1 and 2)
        Arch.archway(d, cx + R, fy + 1, cz, 1, 4, Direction.SOUTH, Blocks.PURPUR_STAIRS, 1, Direction.WEST);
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
            default -> { // an iron door; the lever that opens it is hidden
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
        BlockState qb = s(Blocks.QUARTZ_BRICKS), trim = s(Blocks.CHISELED_QUARTZ_BLOCK);
        island(d, r, X, fy, Z, R + 8);
        d.room(X - R, fy, Z - R, X + R, fy + H, Z + R, qb, s(Blocks.POLISHED_DEEPSLATE), s(Blocks.QUARTZ_BLOCK));
        for (int x = X - R; x <= X + R; x++) for (int z = Z - R; z <= Z + R; z++) {
            boolean edge = Math.abs(x - X) == R || Math.abs(z - Z) == R;
            if (!edge) continue;
            d.set(x, fy + H, z, trim); d.set(x, fy + 1, z, s(Blocks.SMOOTH_QUARTZ));
            if (Math.floorMod(x + z, 6) == 3) for (int h = 4; h <= 15; h++) if (h != 10) d.set(x, fy + h, z, s(Blocks.LIGHT_BLUE_STAINED_GLASS));
        }
        Arch.crenels(d, X - R, Z - R, X + R, Z + R, fy + H + 1, qb);
        for (int k = -R + 3; k <= R - 3; k += 6) {
            Arch.buttress(d, X + k, fy, Z - R, Direction.NORTH, H - 4, s(Blocks.QUARTZ_PILLAR), Blocks.QUARTZ_STAIRS);
            Arch.buttress(d, X + k, fy, Z + R, Direction.SOUTH, H - 4, s(Blocks.QUARTZ_PILLAR), Blocks.QUARTZ_STAIRS);
            Arch.buttress(d, X - R, fy, Z + k, Direction.WEST, H - 4, s(Blocks.QUARTZ_PILLAR), Blocks.QUARTZ_STAIRS);
        }
        for (int dz = -2; dz <= 2; dz++) for (int h = 1; h <= 6; h++) d.set(X + R, fy + h, Z + dz, s(Blocks.AIR));
        // a glass dome and four towers with purple roofs
        for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) for (int dy = 0; dy <= 10; dy++) {
            double dd = Math.sqrt(dx * dx + dz * dz + dy * dy);
            if (dd < 10.5 && dd > 9.4) d.set(X + dx, fy + H + dy, Z + dz, s((dx == 0 || dz == 0) ? Blocks.QUARTZ_BLOCK : Blocks.LIGHT_BLUE_STAINED_GLASS));
        }
        d.set(X, fy + H + 11, Z, s(Blocks.GOLD_BLOCK)); d.set(X, fy + H + 12, Z, s(Blocks.END_ROD));
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) {
            for (int h = 0; h <= H + 8; h++) d.disc(X + c[0], fy + h, Z + c[1], 3, s(h % 7 == 6 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR));
            d.disc(X + c[0], fy + H + 9, Z + c[1], 4, trim);
            Arch.cone(d, X + c[0], fy + H + 10, Z + c[1], 4.4, 12, s(Blocks.PURPUR_BLOCK));
            d.set(X + c[0], fy + H + 22, Z + c[1], s(Blocks.END_ROD));
        }
        // the entrance porch: columns and a pointed roof (facing east, where the glass bridge arrives)
        int px1 = X + R + 1, px2 = X + R + 5;
        for (int x = px1; x <= px2; x++) for (int z = Z - 6; z <= Z + 6; z++) { d.set(x, fy, z, s(Blocks.QUARTZ_BRICKS)); d.foundation(x, fy - 1, z, s(Blocks.END_STONE), 5); }
        for (int z : new int[]{Z - 5, Z - 2, Z + 2, Z + 5}) Arch.column(d, px2 - 1, fy + 1, z, 8, s(Blocks.QUARTZ_PILLAR), trim, Blocks.QUARTZ_STAIRS);
        d.box(px1, fy + 9, Z - 6, px2, fy + 9, Z + 6, Blocks.SMOOTH_QUARTZ);
        Arch.gable(d, px1, Z - 6, px2, Z + 6, fy + 10, Blocks.QUARTZ_STAIRS, Blocks.QUARTZ_SLAB, qb, false);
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

    /** Lakerek's Temple: a stepped temple with a grand staircase and the guarded portal to the Forge under a stone roof. */
    static void lakerek(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        for (int t = 0; t < 4; t++) {
            int R = 18 - t * 4;
            for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
                for (int h = 0; h < 4; h++) d.set(X + dx, fy + t * 4 + h, Z + dz, s((Math.abs(dx) == R || Math.abs(dz) == R) && h == 3 ? Blocks.CHISELED_STONE_BRICKS : (Math.abs(dx) == R || Math.abs(dz) == R) && h == 0 ? Blocks.POLISHED_ANDESITE : (dx + dz + h) % 5 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS));
            // a ledge of slabs and a lantern on every corner of each step
            for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) {
                for (int h = 4; h <= 6; h++) d.set(X + c[0], fy + t * 4 + h, Z + c[1], s(h == 6 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICK_WALL));
                d.set(X + c[0], fy + t * 4 + 7, Z + c[1], s(Blocks.LANTERN));
            }
            for (int dx = -R - 1; dx <= R + 1; dx++) for (int dz = -R - 1; dz <= R + 1; dz++)
                if ((Math.abs(dx) == R + 1 || Math.abs(dz) == R + 1) && d.air(X + dx, fy + t * 4 + 3, Z + dz)) d.set(X + dx, fy + t * 4 + 3, Z + dz, Arch.slab(Blocks.STONE_BRICK_SLAB, true));
        }
        // the grand staircase up the west side (towards the camp), with walls and lanterns
        for (int i = 0; i <= 16; i++) for (int dz = -4; dz <= 4; dz++) {
            int x = X - 22 + i;
            d.foundation(x, fy + i - 1, Z + dz, s(Blocks.STONE_BRICKS), 20);
            if (Math.abs(dz) == 4) { d.set(x, fy + i, Z + dz, s(Blocks.STONE_BRICKS)); d.set(x, fy + i + 1, Z + dz, s(Blocks.STONE_BRICK_WALL)); if (i % 4 == 0) d.set(x, fy + i + 2, Z + dz, s(Blocks.LANTERN)); }
            else d.set(x, fy + i, Z + dz, Blocks.STONE_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST));
        }
        // two guardian statues at the foot of the stairs
        for (int sz : new int[]{Z - 6, Z + 6}) {
            d.box(X - 24, fy, sz - 1, X - 22, fy, sz + 1, Blocks.CHISELED_STONE_BRICKS);
            for (int h = 1; h <= 4; h++) d.set(X - 23, fy + h, sz, s(h == 4 ? Blocks.CARVED_PUMPKIN : Blocks.MOSSY_STONE_BRICKS));
            d.set(X - 23, fy + 3, sz - 1, s(Blocks.MOSSY_STONE_BRICK_WALL)); d.set(X - 23, fy + 3, sz + 1, s(Blocks.MOSSY_STONE_BRICK_WALL));
        }
        // the shrine on top with the Forge portal, under a pyramid roof on four pillars
        int ty = fy + 16;
        d.box(X - 3, ty, Z - 3, X + 3, ty, Z + 3, Blocks.POLISHED_DEEPSLATE);
        for (int pass = 0; pass < 2; pass++) for (int a = -2; a <= 1; a++) for (int b = 0; b <= 5; b++) {
            boolean edge = a == -2 || a == 1 || b == 0 || b == 5;
            if (pass == 0 && edge) d.set(X, ty + b, Z + a, s(b == 0 || r.nextInt(3) > 0 ? Blocks.OBSIDIAN : Blocks.CRYING_OBSIDIAN));
            if (pass == 1 && !edge) d.raw(X, ty + b, Z + a, Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, Direction.Axis.Z));
        }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            for (int h = 1; h <= 6; h++) d.set(X + c[0], ty + h, Z + c[1], s(h == 1 || h == 6 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS));
            d.set(X + c[0] - Integer.signum(c[0]), ty + 5, Z + c[1], Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        }
        d.box(X - 3, ty + 7, Z - 3, X + 3, ty + 7, Z + 3, Blocks.STONE_BRICKS);
        Arch.pyramid(d, X - 2, Z - 2, X + 2, Z + 2, ty + 8, Blocks.MOSSY_STONE_BRICK_STAIRS, s(Blocks.CHISELED_STONE_BRICKS));
        d.set(X, ty + 12, Z, s(Blocks.LANTERN));
    }

    /** The Far Lands Civilization: a medieval town carved into the walls, with towers, three districts and a castle. */
    static void civilization(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 42;
        BlockState wall = s(Blocks.STONE_BRICKS), trim = s(Blocks.CHISELED_STONE_BRICKS), roof = s(Blocks.DEEPSLATE_TILES);
        // city wall with battlements, towers on the corners and a gatehouse
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            if (Math.abs(dx) != R && Math.abs(dz) != R) continue;
            for (int h = 0; h <= 7; h++) d.set(X + dx, fy + h, Z + dz, h == 7 ? trim : h <= 1 ? s(Blocks.COBBLESTONE) : wall);
        }
        Arch.crenels(d, X - R, Z - R, X + R, Z + R, fy + 8, wall);
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}, {-R, 0}, {R, 0}, {0, R}})
            Arch.tower(d, X + c[0], fy, Z + c[1], 3, 12, wall, trim, roof, s(Blocks.LANTERN));
        Arch.archway(d, X, fy + 1, Z - R, 2, 6, Direction.EAST, Blocks.STONE_BRICK_STAIRS, 1, Direction.SOUTH); // gate to the camp
        Arch.tower(d, X - 5, fy, Z - R, 3, 13, wall, trim, roof, s(Blocks.LANTERN));
        Arch.tower(d, X + 5, fy, Z - R, 3, 13, wall, trim, roof, s(Blocks.LANTERN));
        // streets
        for (int dx = -R + 1; dx < R; dx++) for (int dz = -2; dz <= 2; dz++) { d.set(X + dx, fy, Z + dz, s(Math.abs(dz) == 2 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE)); d.set(X + dz, fy, Z + dx, s(Math.abs(dz) == 2 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE)); }
        for (int k = -R + 6; k < R - 4; k += 8) if (Math.abs(k) > 8) { lamp(d, X + k, fy + 1, Z + 3); lamp(d, X + 3, fy + 1, Z + k); }
        // Warriors district (north-west): barracks, training dummies, an arena
        for (int i = 0; i < 2; i++) house(d, r, X - 30, fy, Z - 30 + i * 12, Arch.VILLAGE, Direction.EAST);
        for (int i = 0; i < 4; i++) { int tx = X - 12 - i * 4, tz = Z - 12; d.set(tx, fy + 1, tz, s(Blocks.OAK_FENCE)); d.set(tx, fy + 2, tz, s(Blocks.HAY_BLOCK)); d.set(tx, fy + 3, tz, s(Blocks.CARVED_PUMPKIN)); }
        for (int i = 0; i < 24; i++) { double a = i * Math.PI / 12; int ax = X - 18 + (int) Math.round(Math.cos(a) * 7), az = Z - 28 + (int) Math.round(Math.sin(a) * 7); d.set(ax, fy + 1, az, s(Blocks.SPRUCE_FENCE)); if (i % 3 == 0) { d.set(ax, fy + 2, az, s(Blocks.SPRUCE_FENCE)); d.set(ax, fy + 3, az, s(Blocks.TORCH)); } }
        d.disc(X - 18, fy, Z - 28, 6.5, s(Blocks.SAND));
        // Farmers district (north-east): fields with water and crops, a barn
        for (int dx = 6; dx <= 36; dx++) for (int dz = -36; dz <= -18; dz++) {
            boolean water = dx % 9 == 0;
            d.set(X + dx, fy, Z + dz, water ? s(Blocks.WATER) : Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7));
            if (!water) d.set(X + dx, fy + 1, Z + dz, (dz % 3 == 0 ? Blocks.CARROTS : dz % 3 == 1 ? Blocks.WHEAT : Blocks.POTATOES).getDefaultState());
        }
        Arch.house(d, X + 12, fy, Z - 14, X + 22, Z - 7, 6, new Arch.Style(s(Blocks.RED_TERRACOTTA), s(Blocks.OAK_LOG), s(Blocks.COBBLESTONE), s(Blocks.OAK_PLANKS),
                Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, s(Blocks.OAK_PLANKS), s(Blocks.GLASS_PANE)), Direction.SOUTH, false);
        house(d, r, X + 30, fy, Z - 10, Arch.VILLAGE, Direction.SOUTH);
        // houses along the main street
        for (int hx : new int[]{-32, -20, 12, 24, 34}) house(d, r, X + hx, fy, Z + 8, Arch.VILLAGE, Direction.NORTH);
        // Builders district (south): half-built towers with scaffolding and a crane
        for (int i = 0; i < 3; i++) {
            int bx = X - 24 + i * 22, bz = Z + 24;
            int h = 8 + r.nextInt(10);
            for (int k = 0; k < h; k++) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++)
                if ((Math.abs(a) == 3 || Math.abs(b) == 3) && (k < h - 3 || r.nextBoolean())) d.set(bx + a, fy + 1 + k, bz + b, s(k % 4 == 3 ? Blocks.SPRUCE_PLANKS : Blocks.STONE_BRICKS));
            for (int k = 0; k < h + 2; k++) d.set(bx + 4, fy + 1 + k, bz, s(Blocks.SCAFFOLDING));
        }
        for (int k = 0; k < 20; k++) d.set(X + 30, fy + 1 + k, Z + 30, s(Blocks.SPRUCE_FENCE));
        for (int k = 0; k < 10; k++) d.set(X + 30 - k, fy + 20, Z + 30, s(Blocks.SPRUCE_PLANKS));
        for (int k = 0; k < 6; k++) d.set(X + 22, fy + 19 - k, Z + 30, Worlds.chain());
        // the scars of the TNT bombings
        for (int i = 0; i < 3; i++) d.ball(X - 34 + r.nextInt(12), fy, Z + 30 + r.nextInt(8), 3 + r.nextInt(2), s(Blocks.AIR));
        // the castle in the middle
        int k1 = 6, kh = 12;
        for (int dx = -k1; dx <= k1; dx++) for (int dz = -k1; dz <= k1; dz++) {
            boolean edge = Math.abs(dx) == k1 || Math.abs(dz) == k1;
            d.set(X + dx, fy, Z + dz, s(Blocks.POLISHED_ANDESITE));
            for (int h = 1; h <= kh; h++) d.set(X + dx, fy + h, Z + dz, edge ? (h == kh ? trim : (h % 5 == 3 && (dx + dz) % 3 == 0) ? s(Blocks.GLASS_PANE) : wall) : (h == 6 ? s(Blocks.DARK_OAK_PLANKS) : Arch.AIR));
        }
        Arch.crenels(d, X - k1, Z - k1, X + k1, Z + k1, fy + kh + 1, wall);
        Arch.pyramid(d, X - k1 + 2, Z - k1 + 2, X + k1 - 2, Z + k1 - 2, fy + kh + 1, Blocks.DEEPSLATE_TILE_STAIRS, roof);
        for (int[] c : new int[][]{{-k1, -k1}, {k1, -k1}, {-k1, k1}, {k1, k1}}) Arch.tower(d, X + c[0], fy, Z + c[1], 2, kh + 4, wall, trim, roof, s(Blocks.LANTERN));
        Arch.archway(d, X, fy + 1, Z - k1, 1, 4, Direction.EAST, Blocks.STONE_BRICK_STAIRS, 1, Direction.SOUTH);
        for (int h = 1; h <= 6; h++) d.set(X + k1 - 1, fy + h, Z, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
        d.set(X + k1 - 1, fy + 6, Z, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
        d.set(X, fy + 1, Z + 4, s(Blocks.LECTERN));
        d.set(X, fy + 5, Z, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }

    /** PlanetLord's Base: a cosy log cabin rescue station in the Wavy Lands with enchanting, tree farms and crop farms. */
    static void planetlord(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1;
        Arch.Style cabin = new Arch.Style(s(Blocks.SPRUCE_PLANKS), s(Blocks.SPRUCE_LOG), s(Blocks.COBBLESTONE), s(Blocks.POLISHED_ANDESITE),
                Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, s(Blocks.SPRUCE_PLANKS), s(Blocks.GLASS_PANE));
        Arch.house(d, X - 8, fy, Z - 6, X + 8, Z + 6, 6, cabin, Direction.NORTH, true);
        // a porch in front of the door
        for (int x = X - 3; x <= X + 3; x++) for (int z = Z - 9; z <= Z - 7; z++) { d.set(x, fy, z, s(Blocks.SPRUCE_PLANKS)); d.foundation(x, fy - 1, z, s(Blocks.COBBLESTONE), 6); }
        for (int[] c : new int[][]{{-3, -9}, {3, -9}}) for (int h = 1; h <= 3; h++) d.set(X + c[0], fy + h, Z + c[1], s(Blocks.SPRUCE_FENCE));
        for (int x = X - 4; x <= X + 4; x++) { d.set(x, fy + 4, Z - 9, Arch.stair(Blocks.SPRUCE_STAIRS, Direction.SOUTH)); d.set(x, fy + 4, Z - 8, Arch.slab(Blocks.SPRUCE_SLAB, false)); d.set(x, fy + 4, Z - 7, Arch.slab(Blocks.SPRUCE_SLAB, false)); }
        d.set(X - 2, fy + 1, Z - 8, Arch.stair(Blocks.SPRUCE_STAIRS, Direction.NORTH)); d.set(X + 2, fy + 1, Z - 8, s(Blocks.FLOWER_POT));
        // maxed enchanting setup: table + 15 bookshelves + anvil
        d.set(X - 4, fy + 1, Z, s(Blocks.ENCHANTING_TABLE));
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            if (Math.abs(a) != 2 && Math.abs(b) != 2) continue;
            if (a == 0 && b == -2) continue;
            d.set(X - 4 + a, fy + 1, Z + b, s(Blocks.BOOKSHELF)); d.set(X - 4 + a, fy + 2, Z + b, s(Blocks.BOOKSHELF));
        }
        d.set(X + 4, fy + 1, Z + 3, s(Blocks.ANVIL)); d.set(X + 5, fy + 1, Z + 3, s(Blocks.CRAFTING_TABLE));
        d.set(X + 6, fy + 1, Z + 3, s(Blocks.CHEST)); d.set(X + 4, fy + 1, Z - 3, s(Blocks.WHITE_BED));
        // tree farm (rows of spruce and birch trees)
        for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) {
            int tx = X - 12 + i * 6, tz = Z + 14 + j * 6;
            d.set(tx, fy, tz, s(Blocks.DIRT));
            tree(d, tx, fy + 1, tz, j == 0);
        }
        // crop farm with a fence
        for (int dx = 12; dx <= 22; dx++) for (int dz = -6; dz <= 6; dz++) {
            boolean water = dz == 0, edge = dx == 12 || dx == 22 || Math.abs(dz) == 6;
            if (edge) { d.set(X + dx, fy, Z + dz, s(Blocks.GRASS_BLOCK)); d.set(X + dx, fy + 1, Z + dz, s(Blocks.SPRUCE_FENCE)); continue; }
            d.set(X + dx, fy, Z + dz, water ? s(Blocks.WATER) : Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7));
            if (!water) d.set(X + dx, fy + 1, Z + dz, Blocks.WHEAT.getDefaultState().with(CropBlock.AGE, 7));
        }
        d.set(X + 12, fy + 1, Z, Arch.AIR);
        // a beacon so trapped players can find it
        d.box(X - 15, fy, Z - 10, X - 13, fy, Z - 8, Blocks.IRON_BLOCK);
        d.set(X - 14, fy + 1, Z - 9, s(Blocks.BEACON));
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
        BlockState q = s(Blocks.SMOOTH_QUARTZ), gold = s(Blocks.GOLD_BLOCK), trim = s(Blocks.CHISELED_QUARTZ_BLOCK);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) d.set(X + dx, fy, Z + dz, s((dx + dz) % 6 == 0 ? Blocks.GOLD_BLOCK : Blocks.SMOOTH_QUARTZ));
        // the great temple on three steps: columns all around, a golden band and a pointed roof facing the entrance (north)
        int tr = 12;
        for (int k = 1; k <= 3; k++) for (int dx = -tr - 4 + k; dx <= tr + 4 - k; dx++) for (int dz = -tr - 4 + k; dz <= tr + 4 - k; dz++)
            d.set(X + dx, fy + k, Z + dz, (Math.abs(dx) == tr + 4 - k || Math.abs(dz) == tr + 4 - k) ? Arch.stair(Blocks.QUARTZ_STAIRS, Math.abs(dx) == tr + 4 - k ? (dx < 0 ? Direction.EAST : Direction.WEST) : (dz < 0 ? Direction.SOUTH : Direction.NORTH)) : q);
        int by = fy + 4;
        for (int dx = -tr; dx <= tr; dx += 3) for (int dz : new int[]{-tr, tr}) Arch.column(d, X + dx, by, Z + dz, 11, s(Blocks.QUARTZ_PILLAR), trim, Blocks.QUARTZ_STAIRS);
        for (int dz = -tr + 3; dz < tr; dz += 3) for (int dx : new int[]{-tr, tr}) Arch.column(d, X + dx, by, Z + dz, 11, s(Blocks.QUARTZ_PILLAR), trim, Blocks.QUARTZ_STAIRS);
        // the inner room (cella) with golden doors
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 9; dz++) if (Math.abs(dx) == 7 || dz == -7 || dz == 9) for (int h = 0; h < 10; h++) d.set(X + dx, by + h, Z + dz, s(Blocks.QUARTZ_BRICKS));
        Arch.archway(d, X, by, Z - 7, 1, 6, Direction.EAST, Blocks.QUARTZ_STAIRS, 1, Direction.SOUTH);
        for (int dx = -tr - 1; dx <= tr + 1; dx++) for (int dz = -tr - 1; dz <= tr + 1; dz++) {
            d.set(X + dx, by + 11, Z + dz, q);
            if (Math.abs(dx) == tr + 1 || Math.abs(dz) == tr + 1) d.set(X + dx, by + 12, Z + dz, gold);
            else d.set(X + dx, by + 12, Z + dz, q);
        }
        Arch.gable(d, X - tr - 1, Z - tr - 1, X + tr + 1, Z + tr + 1, by + 13, Blocks.QUARTZ_STAIRS, Blocks.QUARTZ_SLAB, q, false);
        for (int dx = -2; dx <= 2; dx++) for (int h = 0; h <= 2 - Math.abs(dx); h++) { d.set(X + dx, by + 15 + h, Z - tr - 1, gold); d.set(X + dx, by + 15 + h, Z + tr + 1, gold); } // golden suns on the gables
        // Serpentbound's throne
        d.box(X - 2, by, Z + 6, X + 2, by, Z + 8, Blocks.GOLD_BLOCK);
        d.set(X, by + 1, Z + 7, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
        d.set(X - 1, by + 1, Z + 7, s(Blocks.GOLD_BLOCK)); d.set(X + 1, by + 1, Z + 7, s(Blocks.GOLD_BLOCK));
        for (int k = 0; k < 4; k++) d.set(X, by + 2 + k, Z + 8, s(Blocks.GOLD_BLOCK));
        d.set(X - 1, by + 5, Z + 8, gold); d.set(X + 1, by + 5, Z + 8, gold);
        d.roofLamp(X, by + 9, Z);
        // small temples of the First Generation around the great temple
        for (int i = 0; i < 8; i++) {
            if (i == 4) continue; // the pool is there
            double a = i * Math.PI / 4;
            int hx = X + (int) Math.round(Math.cos(a) * 22), hz = Z + (int) Math.round(Math.sin(a) * 22);
            d.box(hx - 3, fy + 1, hz - 3, hx + 3, fy + 1, hz + 3, Blocks.SMOOTH_QUARTZ);
            for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) for (int h = 2; h <= 6; h++) d.set(hx + c[0], fy + h, hz + c[1], s(h == 6 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR));
            d.box(hx - 2, fy + 7, hz - 2, hx + 2, fy + 7, hz + 2, Blocks.SMOOTH_QUARTZ);
            Arch.gable(d, hx - 2, hz - 2, hx + 2, hz + 2, fy + 8, Blocks.QUARTZ_STAIRS, Blocks.QUARTZ_SLAB, gold, i % 2 == 0);
            d.set(hx, fy + 2, hz, gold); d.set(hx, fy + 3, hz, s(Blocks.GOLD_BLOCK)); d.set(hx, fy + 4, hz, s(Blocks.LIGHTNING_ROD));
        }
        // golden-topped obelisks on the corners of the square
        for (int[] c : new int[][]{{-R + 2, -R + 2}, {R - 2, -R + 2}, {-R + 2, R - 2}, {R - 2, R - 2}}) {
            d.box(X + c[0] - 1, fy + 1, Z + c[1] - 1, X + c[0] + 1, fy + 1, Z + c[1] + 1, Blocks.CHISELED_QUARTZ_BLOCK);
            for (int h = 2; h <= 12; h++) d.set(X + c[0], fy + h, Z + c[1], s(Blocks.QUARTZ_PILLAR));
            d.set(X + c[0], fy + 13, Z + c[1], gold);
        }
        // NULL's scars: black holes torn into the city
        for (int i = 0; i < 4; i++) {
            int bx = X + (r.nextBoolean() ? 1 : -1) * (16 + r.nextInt(8)), bz = Z + (r.nextBoolean() ? 1 : -1) * (16 + r.nextInt(8));
            d.ball(bx, fy + 2, bz, 3 + r.nextInt(2), s(Blocks.AIR));
            d.disc(bx, fy - 1, bz, 3, s(Blocks.BLACK_CONCRETE));
        }
        // a pool where an echo of the past still plays out: an Elder Guardian (built once)
        int px = X - 21, pz = Z;
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int k = 0; k < 5; k++) d.set(px + dx, fy - k, pz + dz, s(Math.abs(dx) == 4 || Math.abs(dz) == 4 || k == 4 ? Blocks.PRISMARINE_BRICKS : Blocks.WATER));
        var eg = EntityType.ELDER_GUARDIAN.create(w, SpawnReason.STRUCTURE);
        if (eg != null) { eg.refreshPositionAndAngles(px + 0.5, fy - 2, pz + 0.5, 0, 0); eg.setPersistent(); eg.setCustomName(Text.literal("Echo of the Elder Guardian")); w.spawnEntity(eg); }
    }

    static void column(Draw d, int x, int y, int z, int h) {
        for (int k = 0; k < h; k++) d.set(x, y + k, z, s(k == 0 || k == h - 1 ? Blocks.CHISELED_QUARTZ_BLOCK : k % 4 == 2 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_PILLAR));
    }

    /** The Zam Empire Echo: a ghostly copy of the old Zam castle, made of pale glass and cobwebs. */
    static void zamEcho(ServerWorld w, Draw d, Random r, int X, int y, int Z) {
        int fy = y - 1, R = 18;
        BlockState ghost = s(Blocks.WHITE_STAINED_GLASS), ghost2 = s(Blocks.LIGHT_GRAY_STAINED_GLASS), roof = s(Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            boolean wall = Math.abs(dx) == R || Math.abs(dz) == R;
            if (wall) for (int h = 0; h <= 9; h++) if (r.nextInt(7) != 0) d.set(X + dx, fy + h, Z + dz, h == 9 ? ghost2 : (h + dx + dz) % 3 == 0 ? ghost2 : ghost);
            if (!wall && r.nextInt(30) == 0) d.set(X + dx, fy + 1, Z + dz, s(Blocks.COBWEB));
        }
        Arch.crenels(d, X - R, Z - R, X + R, Z + R, fy + 10, ghost);
        for (int[] c : new int[][]{{-R, -R}, {R, -R}, {-R, R}, {R, R}}) Arch.tower(d, X + c[0], fy, Z + c[1], 3, 15, ghost, ghost2, roof, s(Blocks.SEA_LANTERN));
        Arch.archway(d, X, fy + 1, Z - R, 2, 6, Direction.EAST, Blocks.QUARTZ_STAIRS, 1, Direction.SOUTH);
        Arch.tower(d, X - 4, fy, Z - R, 2, 13, ghost, ghost2, roof, null);
        Arch.tower(d, X + 4, fy, Z - R, 2, 13, ghost, ghost2, roof, null);
        // the throne keep, all pale, with a stepped glass roof and a tall spire
        int k = 7, kh = 12;
        for (int dx = -k; dx <= k; dx++) for (int dz = -k; dz <= k; dz++) for (int h = 0; h <= kh; h++)
            if ((Math.abs(dx) == k || Math.abs(dz) == k) && r.nextInt(6) != 0) d.set(X + dx, fy + h, Z + dz, (h % 4 == 0) ? ghost2 : ghost);
        Arch.crenels(d, X - k, Z - k, X + k, Z + k, fy + kh + 1, ghost);
        for (int L = 0; L < 6; L++) for (int dx = -k + 1 + L; dx <= k - 1 - L; dx++) for (int dz = -k + 1 + L; dz <= k - 1 - L; dz++)
            if (Math.abs(dx) == k - 1 - L || Math.abs(dz) == k - 1 - L) d.set(X + dx, fy + kh + 1 + L, Z + dz, L % 2 == 0 ? roof : ghost);
        for (int h = kh + 7; h <= kh + 13; h++) d.ring(X, fy + h, Z, 2, ghost2);
        Arch.cone(d, X, fy + kh + 14, Z, 3, 9, roof);
        d.set(X, fy + kh + 23, Z, s(Blocks.SEA_LANTERN));
        for (int h = 1; h <= 4; h++) for (int dx = -1; dx <= 1; dx++) d.set(X + dx, fy + h, Z - k, s(Blocks.AIR));
        d.set(X, fy + 1, Z + 5, s(Blocks.QUARTZ_STAIRS));
        d.set(X, fy + 11, Z, s(Blocks.SEA_LANTERN));
    }
}
