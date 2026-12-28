package fun.kuzeyarcade.fracture.world;

import com.mojang.brigadier.CommandDispatcher;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import fun.kuzeyarcade.fracture.smp.Teleports;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RedstoneLampBlock;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.BlockItem;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.server.command.CommandManager.literal;

/**
 * The Far Lands and the Underworld (made for Fracture, after the places in the Unstable SMP videos).
 *
 * - Far Lands: giant broken walls of land. Go with /farlands (or the menu). Deep in the Far Lands
 *   (at X 1200) there is the Rift: step into it and you fall into the Underworld.
 * - Underworld: the dark world under the Nether. Fall into the void under the Nether's bedrock and you
 *   land here instead of dying. Only the Soul Keepers (and ops) may break or place blocks here.
 *   Their keep is at the middle; Halastair, the Mage of the Deep, waits in the Forge below it.
 *   Fall into the Underworld's own void and you wake up at spawn.
 */
public final class Worlds {
    private Worlds() {}

    public static final RegistryKey<World> FARLANDS = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "farlands"));
    public static final RegistryKey<World> UNDERWORLD = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "underworld"));

    /** The Rift in the Far Lands that leads to the Underworld. */
    static int RIFT_X = 1200, RIFT_Z = 0;
    /** The Soul Keepers' keep (middle of the Underworld) and the Forge. */
    static final int KEEP_X = 0, KEEP_Z = 0, FORGE_X = 0, FORGE_Z = 90;

    static final String SOUL = "fracture_soul_keeper", HALA = "fracture_halastair";
    static final Map<UUID, Long> TALKED = new HashMap<>();
    static final Map<UUID, Long> WARNED = new HashMap<>();
    static final Map<UUID, RegistryKey<World>> LAST = new HashMap<>();
    static int riftY = Integer.MIN_VALUE, keepY = Integer.MIN_VALUE, forgeY = Integer.MIN_VALUE;

    public static void init() {
        Registry.register(Registries.DENSITY_FUNCTION_TYPE, Identifier.of(FractureSMP.MOD_ID, "farlands"), FarlandsDensity.CODEC);

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayerEntity p) || !locked(p)) return true;
            warn(p);
            return false;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || !locked(p)) return ActionResult.PASS;
            if (!(p.getStackInHand(hand).getItem() instanceof BlockItem)) return ActionResult.PASS;
            warn(p);
            return ActionResult.FAIL;
        });
    }

    static boolean locked(ServerPlayerEntity p) {
        return Config.I.underworldOnlySoulKeepersBuild && p.getEntityWorld().getRegistryKey() == UNDERWORLD && !Msg.isOp(p) && !p.isCreative();
    }
    static void warn(ServerPlayerEntity p) {
        long now = System.currentTimeMillis();
        if (now - WARNED.getOrDefault(p.getUuid(), 0L) < 3000) return;
        WARNED.put(p.getUuid(), now);
        Msg.bar(p, Text.literal("Only the Soul Keepers can break or place blocks in the Underworld.").formatted(Formatting.DARK_AQUA));
    }

    // ------------------------------------------------------------------ travel

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("farlands").requires(s -> Config.I.worldTravelForEveryone || Msg.isOp(s))
            .executes(c -> { go(c.getSource().getPlayerOrThrow(), FARLANDS); return 1; }));
        d.register(literal("underworld").requires(s -> Config.I.worldTravelForEveryone || Msg.isOp(s))
            .executes(c -> { go(c.getSource().getPlayerOrThrow(), UNDERWORLD); return 1; }));
    }

    public static void go(ServerPlayerEntity p, RegistryKey<World> where) {
        double[] a = arrival(p.getEntityWorld().getServer(), where);
        if (a == null) { p.sendMessage(Msg.bad("That world is missing (is the mod up to date on the server?)"), false); return; }
        String name = where == FARLANDS ? "the Far Lands" : "the Underworld";
        String err = Teleports.go(p, new Data.Loc(where.getValue().toString(), a[0], a[1], a[2], (float) a[3], 0), name);
        if (err != null) p.sendMessage(Msg.bad(err), false);
    }

    /** Where you arrive in a world: x, y, z, yaw (or null if the world is missing). */
    public static double[] arrival(MinecraftServer server, RegistryKey<World> where) {
        ServerWorld w = server.getWorld(where);
        if (w == null) return null;
        landmarks(server);
        if (where == FARLANDS) {
            BlockPos at = camp(w);
            return new double[]{at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90};
        }
        return new double[]{KEEP_X + 0.5, keepY + 1, KEEP_Z - 6 + 0.5, 0};
    }

    /** Fall into the Underworld at about this spot. */
    static void fallInto(ServerPlayerEntity p, int x, int z) {
        ServerWorld w = p.getEntityWorld().getServer().getWorld(UNDERWORLD);
        if (w == null) return;
        BlockPos at = null;
        for (int r = 0; r <= 64 && at == null; r += 8)
            for (int k = 0; k < (r == 0 ? 1 : 8) && at == null; k++) {
                double ang = k * Math.PI / 4;
                at = floorAt(w, x + (int) (Math.cos(ang) * r), z + (int) (Math.sin(ang) * r));
            }
        if (at == null) { landmarks(w.getServer()); at = new BlockPos(KEEP_X, keepY + 1, KEEP_Z - 6); }
        Data.I.backs.put(p.getUuidAsString(), Data.Loc.of(p));
        p.teleport(w, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, java.util.Set.of(), p.getYaw(), 30, false);
        p.fallDistance = 0;
        title(p, "THE UNDERWORLD", "Below the Nether. The Soul Keepers are watching.", Formatting.DARK_AQUA);
        w.playSound(null, at, SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), SoundCategory.AMBIENT, 2f, 0.6f);
    }

    /** A dry floor with room to stand, scanning down from the roof (null if none). */
    static BlockPos floorAt(ServerWorld w, int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = 240; y > 30; y--) {
            m.set(x, y, z);
            BlockState below = w.getBlockState(m.down());
            if (w.getBlockState(m).isAir() && w.getBlockState(m.up()).isAir() && below.isSolidBlock(w, m.down())
                && below.getFluidState().isEmpty() && !below.isOf(Blocks.BEDROCK)) return m.toImmutable();
        }
        return null;
    }

    static void title(ServerPlayerEntity p, String t, String sub, Formatting color) {
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(t).formatted(color, Formatting.BOLD)));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(sub).formatted(Formatting.GRAY)));
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 5 != 0) return;
        for (ServerPlayerEntity p : List.copyOf(server.getPlayerManager().getPlayerList())) {
            ServerWorld w = p.getEntityWorld();
            RegistryKey<World> k = w.getRegistryKey();
            if (LAST.put(p.getUuid(), k) != k && k == FARLANDS) {
                landmarks(server);
                title(p, "THE FAR LANDS", "Where the world breaks. The Rift is at X " + RIFT_X + ", Z " + RIFT_Z, Formatting.LIGHT_PURPLE);
                p.sendMessage(Msg.info("The Rift to the Underworld is at X " + RIFT_X + ", Z " + RIFT_Z + ". Step into its purple light."), false);
            }
            if (k == World.NETHER && p.getY() < w.getBottomY() - 6 && !p.isSpectator()) {
                fallInto(p, (int) Math.floor(p.getX()), (int) Math.floor(p.getZ()));
            } else if (k == UNDERWORLD && p.getY() < w.getBottomY() - 6 && !p.isSpectator()) {
                ServerWorld ow = server.getOverworld();
                BlockPos s = ow.getSpawnPoint().getPos();
                Teleports.now(p, new Data.Loc("minecraft:overworld", s.getX() + 0.5, ow.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ()), s.getZ() + 0.5, 0, 0), "spawn");
                title(p, "You escaped", "The void of the Underworld threw you back home.", Formatting.AQUA);
            } else if (k == FARLANDS && riftY != Integer.MIN_VALUE && Math.abs(p.getX() - (RIFT_X + 0.5)) < 1.6
                    && Math.abs(p.getZ() - (RIFT_Z + 0.5)) < 1.6 && p.getY() > riftY - 2 && p.getY() < riftY + 24) {
                fallInto(p, KEEP_X, KEEP_Z - 6);
            }
        }
        if (server.getTicks() % 20 == 0) {
            ServerWorld fl = server.getWorld(FARLANDS);
            if (fl != null && riftY != Integer.MIN_VALUE && fl.isChunkLoaded(RIFT_X >> 4, RIFT_Z >> 4))
                fl.spawnParticles(ParticleTypes.REVERSE_PORTAL, RIFT_X + 0.5, riftY + 1, RIFT_Z + 0.5, 40, 0.6, 1.2, 0.6, 0.05);
            ServerWorld uw = server.getWorld(UNDERWORLD);
            if (uw != null && keepY != Integer.MIN_VALUE) people(uw);
        }
    }

    // ------------------------------------------------------------------ landmarks

    static boolean built;

    /** Builds the camp, the Rift, the keep and the Forge the first time they are needed. */
    static void landmarks(MinecraftServer server) {
        if (built) return;
        built = true;
        ServerWorld fl = server.getWorld(FARLANDS), uw = server.getWorld(UNDERWORLD);
        if (fl != null) { camp(fl); rift(fl); }
        if (uw != null) { keep(uw); forge(uw); }
    }

    /** A small stone camp in the Far Lands where you arrive (on the ground, or a platform over water). */
    /** Open ground in the Far Lands near x0, z0 (not on top of a wall, not in water): x, standing y, z. */
    static BlockPos openGround(ServerWorld w, int x0, int z0) {
        for (int r = 0; r <= 384; r += 32)
            for (int k = 0; k < (r == 0 ? 1 : 12); k++) {
                double ang = k * Math.PI / 6;
                int tx = x0 + (int) (Math.cos(ang) * r), tz = z0 + (int) (Math.sin(ang) * r);
                w.getChunk(tx >> 4, tz >> 4);
                int ty = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx, tz);
                if (ty >= 64 && ty <= 110 && w.getFluidState(new BlockPos(tx, ty - 1, tz)).isEmpty()) return new BlockPos(tx, ty, tz);
            }
        return new BlockPos(x0, Math.max(66, Math.min(250, w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x0, z0))), z0);
    }

    static BlockPos campAt;
    static BlockPos camp(ServerWorld w) {
        if (campAt != null) return campAt;
        campAt = openGround(w, 0, 0);
        final int X = campAt.getX(), Z = campAt.getZ(), y = campAt.getY();
        BlockPos.Mutable m = new BlockPos.Mutable();
        if (!w.getBlockState(m.set(X, y - 1, Z)).isOf(Blocks.STONE_BRICKS)) {
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                w.setBlockState(m.set(X + dx, y - 1, Z + dz), Blocks.STONE_BRICKS.getDefaultState());
                for (int dy = 0; dy < 4; dy++) w.setBlockState(m.set(X + dx, y + dy, Z + dz), Blocks.AIR.getDefaultState());
            }
            for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
                w.setBlockState(m.set(X + c[0], y, Z + c[1]), Blocks.STONE_BRICK_WALL.getDefaultState());
                w.setBlockState(m.set(X + c[0], y + 1, Z + c[1]), Blocks.LANTERN.getDefaultState());
            }
        }
        return campAt;
    }

    /** The Rift: a ring of crying obsidian around a hole of purple light. Step in to fall to the Underworld. */
    static void rift(ServerWorld w) {
        BlockPos at = openGround(w, 1200, 0);
        RIFT_X = at.getX(); RIFT_Z = at.getZ();
        int y = at.getY();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > 4.4) continue;
            w.setBlockState(m.set(RIFT_X + dx, y - 1, RIFT_Z + dz), d > 3.2 ? Blocks.CRYING_OBSIDIAN.getDefaultState() : d > 1.5 ? Blocks.OBSIDIAN.getDefaultState() : Blocks.PURPLE_STAINED_GLASS.getDefaultState());
            for (int dy = 0; dy < 5; dy++) w.setBlockState(m.set(RIFT_X + dx, y + dy, RIFT_Z + dz), Blocks.AIR.getDefaultState());
            if (d > 3.2 && (dx + dz) % 2 == 0) {
                w.setBlockState(m.set(RIFT_X + dx, y, RIFT_Z + dz), Blocks.CRYING_OBSIDIAN.getDefaultState());
                w.setBlockState(m.set(RIFT_X + dx, y + 1, RIFT_Z + dz), Blocks.SOUL_LANTERN.getDefaultState());
            }
        }
        riftY = y;
    }

    /** The Soul Keepers' keep: dark walls, soul lanterns, lit lamps and prison cells. */
    static void keep(ServerWorld w) {
        BlockPos f = floorAt(w, KEEP_X, KEEP_Z);
        int y = f == null ? 60 : f.getY();
        keepY = y - 1;
        BlockPos.Mutable m = new BlockPos.Mutable();
        if (w.getBlockState(m.set(KEEP_X, keepY, KEEP_Z)).isOf(Blocks.POLISHED_BLACKSTONE_BRICKS)) return; // built before
        int R = 11, H = 8;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            boolean wall = Math.abs(dx) == R || Math.abs(dz) == R;
            for (int dy = 0; dy <= H + 1; dy++) {
                m.set(KEEP_X + dx, keepY + dy, KEEP_Z + dz);
                BlockState s;
                if (dy == 0) s = (dx + dz) % 4 == 0 ? Blocks.SOUL_SOIL.getDefaultState() : Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
                else if (dy == H + 1) s = Blocks.POLISHED_BLACKSTONE.getDefaultState();
                else if (wall) s = dy % 4 == 2 && (dx + dz) % 3 == 0 ? Blocks.IRON_BARS.getDefaultState() : Blocks.BLACKSTONE.getDefaultState();
                else s = Blocks.AIR.getDefaultState();
                w.setBlockState(m, s);
            }
        }
        // door
        for (int dy = 1; dy <= 3; dy++) for (int dx = -1; dx <= 1; dx++) w.setBlockState(m.set(KEEP_X + dx, keepY + dy, KEEP_Z - R), Blocks.AIR.getDefaultState());
        // four lit lamps in the ceiling (with redstone above so they stay on) and soul lanterns
        for (int[] c : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            w.setBlockState(m.set(KEEP_X + c[0], keepY + H + 2, KEEP_Z + c[1]), Blocks.REDSTONE_BLOCK.getDefaultState());
            w.setBlockState(m.set(KEEP_X + c[0], keepY + H + 1, KEEP_Z + c[1]), Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
            w.setBlockState(m.set(KEEP_X + c[0], keepY + 1, KEEP_Z + c[1]), Blocks.SOUL_LANTERN.getDefaultState());
        }
        // prison cells along the back wall
        for (int c = -2; c <= 2; c++) {
            int cx = KEEP_X + c * 4;
            for (int dy = 1; dy <= 3; dy++) {
                w.setBlockState(m.set(cx - 2, keepY + dy, KEEP_Z + R - 3), Blocks.BLACKSTONE.getDefaultState());
                for (int dx = -1; dx <= 1; dx++) w.setBlockState(m.set(cx + dx, keepY + dy, KEEP_Z + R - 3), Blocks.IRON_BARS.getDefaultState());
            }
        }
        // stairs down to the Forge
        for (int i = 0; i < 4; i++) w.setBlockState(m.set(KEEP_X + 7 + i, keepY, KEEP_Z), Blocks.AIR.getDefaultState());
    }

    /** The Forge: Halastair's hall at the bottom of the Underworld. */
    static void forge(ServerWorld w) {
        w.getChunk(FORGE_X >> 4, FORGE_Z >> 4);
        int y = 34;
        forgeY = y;
        BlockPos.Mutable m = new BlockPos.Mutable();
        if (w.getBlockState(m.set(FORGE_X, y - 1, FORGE_Z)).isOf(Blocks.GILDED_BLACKSTONE)) return;
        int R = 9;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) for (int dy = -1; dy <= 9; dy++) {
            double d = Math.sqrt(dx * dx + dz * dz + (dy - 4) * (dy - 4) * 1.4);
            m.set(FORGE_X + dx, y + dy, FORGE_Z + dz);
            if (dy == -1 && d <= R + 1) w.setBlockState(m, (dx + dz) % 3 == 0 ? Blocks.GILDED_BLACKSTONE.getDefaultState() : Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
            else if (d < R) w.setBlockState(m, Blocks.AIR.getDefaultState());
            else if (d < R + 1.2) w.setBlockState(m, Blocks.BLACKSTONE.getDefaultState());
        }
        w.setBlockState(m.set(FORGE_X, y - 1, FORGE_Z), Blocks.GILDED_BLACKSTONE.getDefaultState());
        // the anvil, the forge fires and the ring of lamps
        w.setBlockState(m.set(FORGE_X, y, FORGE_Z + 3), Blocks.ANVIL.getDefaultState());
        w.setBlockState(m.set(FORGE_X - 2, y, FORGE_Z + 4), Blocks.BLAST_FURNACE.getDefaultState());
        w.setBlockState(m.set(FORGE_X + 2, y, FORGE_Z + 4), Blocks.SMITHING_TABLE.getDefaultState());
        w.setBlockState(m.set(FORGE_X, y - 1, FORGE_Z + 6), Blocks.LAVA.getDefaultState());
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int lx = FORGE_X + (int) Math.round(Math.cos(a) * 6), lz = FORGE_Z + (int) Math.round(Math.sin(a) * 6);
            w.setBlockState(m.set(lx, y - 2, lz), Blocks.REDSTONE_BLOCK.getDefaultState());
            w.setBlockState(m.set(lx, y - 1, lz), Blocks.REDSTONE_LAMP.getDefaultState().with(RedstoneLampBlock.LIT, true));
        }
        // a shaft from the keep's stairs down to the Forge
        for (int yy = y; yy <= keepY + 3; yy++) for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) {
            m.set(KEEP_X + 9 + dx, yy, KEEP_Z + dz);
            if (yy <= keepY) w.setBlockState(m, Blocks.AIR.getDefaultState());
        }
        for (int yy = y; yy <= keepY; yy++) w.setBlockState(m.set(KEEP_X + 11, yy, KEEP_Z), Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, net.minecraft.util.math.Direction.WEST));
        // tunnel from the bottom of the shaft to the Forge
        for (int zz = KEEP_Z; zz <= FORGE_Z - R + 1; zz++) for (int dx = 0; dx <= 1; dx++) for (int dy = 0; dy < 3; dy++)
            w.setBlockState(m.set(KEEP_X + 9 + dx, y + dy, zz), Blocks.AIR.getDefaultState());
        for (int zz = KEEP_Z; zz <= FORGE_Z - R + 1; zz += 6) w.setBlockState(m.set(KEEP_X + 9, y + 2, zz), Blocks.SOUL_LANTERN.getDefaultState().with(net.minecraft.block.LanternBlock.HANGING, true));
        for (int xx = FORGE_X; xx <= KEEP_X + 10; xx++) for (int dy = 0; dy < 3; dy++) for (int dz = 0; dz <= 1; dz++)
            w.setBlockState(m.set(xx, y + dy, FORGE_Z - R + dz), Blocks.AIR.getDefaultState());
    }

    // ------------------------------------------------------------------ the people of the Underworld

    static final String[] HALASTAIR_LINES = {
        "So. Another soul fell through the floor of the Nether.",
        "I am Halastair, the Mage of the Deep. The Soul Keepers answer to me.",
        "The Forge is whatever you need it to be. But it does not give. It trades.",
        "Prove yourself in my trials, apprentice, and the Forge will open for you.",
        "Few climb out of the Underworld. Most simply... fall further.",
    };

    static final UUID[] KEEPERS = new UUID[4];
    static UUID halastair;
    static boolean alive(ServerWorld w, UUID id) { return id != null && w.getEntity(id) instanceof BotEntity b && b.isAlive(); }
    static boolean playerNear(ServerWorld w, double x, double y, double z, double r) {
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(x, y, z) < r * r) return true;
        return false;
    }

    /** Keeps 4 Soul Keepers at the keep and Halastair at the Forge while a player is near. */
    static void people(ServerWorld w) {
        if (playerNear(w, KEEP_X, keepY, KEEP_Z, 40)) {
            for (int i = 0; i < 4; i++) {
                if (alive(w, KEEPERS[i])) continue;
                if (KEEPERS[i] == null) { // after a restart: take the ones that are already there
                    final int n = i;
                    var old = w.getEntitiesByClass(BotEntity.class, new Box(KEEP_X - 40, keepY - 40, KEEP_Z - 40, KEEP_X + 40, keepY + 40, KEEP_Z + 40),
                        b -> b.getCommandTags().contains(SOUL) && !java.util.Arrays.asList(KEEPERS).contains(b.getUuid()));
                    if (!old.isEmpty()) { KEEPERS[n] = old.get(0).getUuid(); continue; }
                }
                KEEPERS[i] = person(w, "Soul Keeper", SOUL, KEEP_X - 6 + i * 4, keepY + 1, KEEP_Z - 3, BotMode.GUARD, BotDifficulty.HARD);
            }
        }
        if (forgeY != Integer.MIN_VALUE && playerNear(w, FORGE_X, forgeY, FORGE_Z, 40)) {
            if (!alive(w, halastair)) {
                var old = w.getEntitiesByClass(BotEntity.class, new Box(FORGE_X - 20, forgeY - 10, FORGE_Z - 20, FORGE_X + 20, forgeY + 20, FORGE_Z + 20), b -> b.getCommandTags().contains(HALA));
                halastair = old.isEmpty() ? person(w, "Halastair", HALA, FORGE_X, forgeY, FORGE_Z, BotMode.IDLE, BotDifficulty.INSANE) : old.get(0).getUuid();
                for (int i = 1; i < old.size(); i++) old.get(i).discard(); // never more than one Halastair
            }
            var h = w.getEntity(halastair);
            if (h != null) for (ServerPlayerEntity p : w.getPlayers()) {
                if (p.squaredDistanceTo(h) > 8 * 8) continue;
                long now = System.currentTimeMillis();
                long last = TALKED.getOrDefault(p.getUuid(), 0L);
                if (now - last < 9000) continue;
                TALKED.put(p.getUuid(), now);
                int n = (int) ((now / 9000) % HALASTAIR_LINES.length);
                p.sendMessage(Text.literal("<Halastair> ").formatted(Formatting.DARK_PURPLE).append(Text.literal(HALASTAIR_LINES[n]).formatted(Formatting.LIGHT_PURPLE)), false);
            }
        }
    }

    static UUID person(ServerWorld w, String name, String tag, int x, int y, int z, BotMode mode, BotDifficulty diff) {
        BotEntity bot = ModEntities.BOT.create(w, SpawnReason.STRUCTURE);
        if (bot == null) return null;
        bot.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 180, 0);
        bot.setBotName(BotManager.get(name) == null ? name : BotManager.uniqueName(name));
        bot.applyDifficulty(diff, true);
        bot.setSkin("auto");
        bot.setTeam(tag.equals(SOUL) ? "aqua" : "purple");
        bot.mode = mode;
        bot.guardPos = new BlockPos(x, y, z);
        for (EquipmentSlot s : EquipmentSlot.values()) bot.setEquipmentDropChance(s, 0f);
        bot.addCommandTag(tag);
        w.spawnEntity(bot);
        BotManager.onLoad(bot);
        return bot.getUuid();
    }
}
