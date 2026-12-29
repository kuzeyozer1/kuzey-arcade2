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
import net.minecraft.block.Block;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.trim.ArmorTrim;
import net.minecraft.item.equipment.trim.ArmorTrimMaterials;
import net.minecraft.item.equipment.trim.ArmorTrimPatterns;
import net.minecraft.nbt.NbtCompound;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * The Far Lands and the Underworld (made for Fracture, after the places in the Unstable SMP lore).
 *
 * - Far Lands (/farlands): the land breaks more the further you go (+Z), ending in the Voidlands. A long
 *   broken path leads east to Lakerek's Temple, whose guarded portal goes straight to the Forge sector.
 * - Underworld (/underworld): under the Nether. Fall through the Nether's bedrock and you land here.
 *   Only Soul Keepers (green armour trims), ops, and players holding a Bound Soul can build here.
 *   The 20-Portal Hub takes you to the important places; the Hall of Ten Statues leads through an End
 *   portal into the Wormhole, which drops you to the Forge, where Halastair waits.
 *   Fall into the Underworld's own void and you wake up at spawn.
 */
public final class Worlds {
    private Worlds() {}

    public static final RegistryKey<World> FARLANDS = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "farlands"));
    public static final RegistryKey<World> UNDERWORLD = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "underworld"));

    /** Lakerek's Temple (with the Forge portal) in the Far Lands. Kept in the middle of normal Far Lands. */
    static final int RIFT_X = Landmarks.LAKEREK_X, RIFT_Z = 0;

    static final String SOUL = "fracture_soul_keeper", HALA = "fracture_halastair", ECHO = "fracture_echo", PERSON = "fracture_world_person";
    static final String BOUND_SOUL = "fracture_bound_soul";
    static final Map<UUID, Long> TALKED = new HashMap<>(), WARNED = new HashMap<>();
    static final Map<UUID, RegistryKey<World>> LAST = new HashMap<>();

    public static void init() {
        Registry.register(Registries.DENSITY_FUNCTION_TYPE, Identifier.of(FractureSMP.MOD_ID, "farlands"), FarlandsDensity.CODEC);
        Registry.register(Registries.DENSITY_FUNCTION_TYPE, Identifier.of(FractureSMP.MOD_ID, "underworld"), UnderworldDensity.CODEC);
        Registry.register(Registries.BIOME_SOURCE, Identifier.of(FractureSMP.MOD_ID, "zones"), ZoneBiomeSource.CODEC);
        WorldBuilds.registerAll();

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

    static BlockState chain() { return Blocks.IRON_CHAIN.getDefaultState(); }

    // ------------------------------------------------------------------ building rules

    static boolean locked(ServerPlayerEntity p) {
        return Config.I.underworldOnlySoulKeepersBuild && p.getEntityWorld().getRegistryKey() == UNDERWORLD && !Msg.isOp(p) && !p.isCreative()
                && !isBoundSoul(p.getStackInHand(Hand.MAIN_HAND)) && !isBoundSoul(p.getStackInHand(Hand.OFF_HAND));
    }
    static void warn(ServerPlayerEntity p) {
        long now = System.currentTimeMillis();
        if (now - WARNED.getOrDefault(p.getUuid(), 0L) < 3000) return;
        WARNED.put(p.getUuid(), now);
        Msg.bar(p, Text.literal("Only Soul Keepers, or someone holding a Bound Soul, can build in the Underworld.").formatted(Formatting.DARK_AQUA));
    }

    /** A Bound Soul: hold it (either hand) to break and place blocks in the Underworld. */
    public static ItemStack boundSoul() {
        ItemStack it = new ItemStack(Items.ECHO_SHARD);
        it.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Bound Soul").formatted(Formatting.AQUA, Formatting.BOLD));
        NbtCompound tag = new NbtCompound();
        tag.putBoolean(BOUND_SOUL, true);
        it.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));
        it.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return it;
    }
    static boolean isBoundSoul(ItemStack it) {
        if (!it.isOf(Items.ECHO_SHARD)) return false;
        NbtComponent c = it.get(DataComponentTypes.CUSTOM_DATA);
        return c != null && c.copyNbt().getBoolean(BOUND_SOUL).orElse(false);
    }

    // ------------------------------------------------------------------ travel

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("farlands").requires(s -> Config.I.worldTravelForEveryone || Msg.isOp(s))
            .executes(c -> { go(c.getSource().getPlayerOrThrow(), FARLANDS); return 1; }));
        d.register(literal("underworld").requires(s -> Config.I.worldTravelForEveryone || Msg.isOp(s))
            .executes(c -> { go(c.getSource().getPlayerOrThrow(), UNDERWORLD); return 1; })
            .then(literal("soul").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                t.giveItemStack(boundSoul());
                t.sendMessage(Msg.info("You got a Bound Soul. Hold it to build in the Underworld."), false);
                return 1;
            }))));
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
        if (where == FARLANDS) {
            BlockPos at = camp(w);
            return new double[]{at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90};
        }
        int ky = Landmarks.ensure(server, "keep");
        return new double[]{0.5, ky, -14 + 0.5, 0};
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
        if (at == null) { int ky = Landmarks.ensure(w.getServer(), "keep"); at = new BlockPos(0, ky, -14); }
        Data.I.backs.put(p.getUuidAsString(), Data.Loc.of(p));
        p.teleport(w, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), p.getYaw(), 30, false);
        p.fallDistance = 0;
        title(p, "THE UNDERWORLD", "Below the Nether. The Soul Keepers are watching.", Formatting.DARK_AQUA);
        w.playSound(null, at, SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), SoundCategory.AMBIENT, 2f, 0.6f);
    }

    /** A dry floor with room to stand, scanning down from the roof (null if none). */
    static BlockPos floorAt(ServerWorld w, int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = 240; y > 12; y--) {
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

    static void send(ServerPlayerEntity p, RegistryKey<World> world, double x, double y, double z, float yaw, String label) {
        ServerWorld w = p.getEntityWorld().getServer().getWorld(world);
        if (w == null) return;
        Data.I.backs.put(p.getUuidAsString(), Data.Loc.of(p));
        p.teleport(w, x, y, z, Set.of(), yaw, 0, false);
        p.fallDistance = 0;
        p.setPortalCooldown(60);
        if (label != null) Msg.bar(p, Text.literal(label).formatted(Formatting.LIGHT_PURPLE));
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.PLAYERS, 0.4f, 1.3f);
    }

    /** Ground in the Far Lands near x, z (searches a little; builds a small platform if all is water/void). */
    static BlockPos farGround(ServerWorld w, int x, int z) {
        for (int r = 0; r <= 96; r += 16) for (int k = 0; k < (r == 0 ? 1 : 8); k++) {
            int tx = x + (int) (Math.cos(k * Math.PI / 4) * r), tz = z + (int) (Math.sin(k * Math.PI / 4) * r);
            w.getChunk(tx >> 4, tz >> 4);
            int ty = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            if (ty > w.getBottomY() + 5 && ty < 250 && w.getFluidState(new BlockPos(tx, ty - 1, tz)).isEmpty()) return new BlockPos(tx, ty, tz);
        }
        Draw d = new Draw(w);
        d.box(x - 2, 99, z - 2, x + 2, 99, z + 2, Blocks.GLASS);
        return new BlockPos(x, 100, z);
    }

    // ------------------------------------------------------------------ the 20-Portal Hub

    record Dest(String label, java.util.function.Function<ServerPlayerEntity, Boolean> go) {}

    static Dest far(String label, int x, int z) {
        return new Dest(label, p -> { BlockPos g = farGround(p.getEntityWorld().getServer().getWorld(FARLANDS), x, z); send(p, FARLANDS, g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 0, label); return true; });
    }
    static Dest mark(String label, String name, int dx, int dy, int dz, float yaw) {
        return new Dest(label, p -> {
            MinecraftServer s = p.getEntityWorld().getServer();
            Landmarks.Mark m = Landmarks.mark(name);
            int y = Landmarks.ensure(s, name);
            if (y == Integer.MIN_VALUE) return false;
            send(p, m.world(), m.x() + dx + 0.5, y + dy, m.z() + dz + 0.5, yaw, label);
            return true;
        });
    }

    static final Dest[] HUB = {
        new Dest("Overworld spawn", p -> { ServerWorld ow = p.getEntityWorld().getServer().getOverworld(); BlockPos s = ow.getSpawnPoint().getPos();
            send(p, World.OVERWORLD, s.getX() + 0.5, ow.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ()), s.getZ() + 0.5, 0, "Overworld spawn"); return true; }),
        new Dest("Far Lands camp", p -> { BlockPos c = camp(p.getEntityWorld().getServer().getWorld(FARLANDS)); send(p, FARLANDS, c.getX() + 0.5, c.getY(), c.getZ() + 0.5, -90, "The Far Lands"); return true; }),
        mark("Lakerek's Temple", "lakerek", -25, 1, 0, -90),
        mark("Far Lands Civilization", "civilization", 0, 0, -44, 0),
        mark("City of Gods", "city_of_gods", 0, 0, -26, 0),
        mark("PlanetLord's Base", "planetlord", 0, 0, -9, 0),
        mark("Zam Empire Echo", "zam_echo", 0, 0, -22, 0),
        far("The Spikelands", 0, Zones.bandZ(Zones.Far.SPIKES)),
        far("The Red Plains", 0, Zones.bandZ(Zones.Far.RED_PLAINS)),
        far("The Rainbow Forest", 0, Zones.bandZ(Zones.Far.RAINBOW_FOREST)),
        far("The Skyscraper Lands", 0, Zones.bandZ(Zones.Far.SKYSCRAPERS)),
        mark("The Ritual Castle", "ritual_castle", 26, 0, 0, 90),
        mark("Respite", "respite", 0, 0, 10, 180),
        mark("The Graveyard", "graveyard", 0, 0, -22, 0),
        mark("The OathBinder's Stronghold", "oathbinder", 0, 0, -17, 0),
        mark("The Hall of Ten Statues", "hall", 0, 0, -3, 0),
        mark("The Void Trials", "void_trials", 18, 0, 0, 90),
        new Dest("The End", p -> { ServerWorld e = p.getEntityWorld().getServer().getWorld(World.END);
            if (e != null) { e.getChunk(6, 0); new Draw(e).box(98, 48, -2, 102, 48, 2, Blocks.OBSIDIAN); }
            send(p, World.END, 100.5, 49, 0.5, 90, "The End"); return true; }),
        new Dest("Your home", p -> { var h = Data.I.homes.get(p.getUuidAsString()); if (h == null || h.isEmpty()) { p.sendMessage(Msg.bad("You have no home yet (/sethome)."), false); return false; }
            Teleports.now(p, h.values().iterator().next(), "home"); return true; }),
        mark("The Soul Keepers' Keep", "keep", 0, 0, -14, 0),
    };

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 5 != 0) return;
        for (ServerPlayerEntity p : List.copyOf(server.getPlayerManager().getPlayerList())) {
            ServerWorld w = p.getEntityWorld();
            RegistryKey<World> k = w.getRegistryKey();
            if (LAST.put(p.getUuid(), k) != k) arrived(p, k);
            if (p.isSpectator()) continue;
            if (k == World.NETHER && p.getY() < w.getBottomY() - 6) {
                fallInto(p, (int) Math.floor(p.getX()), (int) Math.floor(p.getZ()));
            } else if (k == UNDERWORLD) {
                p.setPortalCooldown(20); // our portals here, not vanilla's
                if (p.getY() < w.getBottomY() - 6) {
                    ServerWorld ow = server.getOverworld();
                    BlockPos s = ow.getSpawnPoint().getPos();
                    Teleports.now(p, new Data.Loc("minecraft:overworld", s.getX() + 0.5, ow.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ()), s.getZ() + 0.5, 0, 0), "spawn");
                    title(p, "You escaped", "The void of the Underworld threw you back home.", Formatting.AQUA);
                } else underworldGates(p);
            } else if (k == FARLANDS) farGates(p);
        }
        if (server.getTicks() % 20 == 0) {
            Landmarks.tick(server);
            ServerWorld uw = server.getWorld(UNDERWORLD), fl = server.getWorld(FARLANDS);
            if (uw != null) { people(uw); echoes(uw); goldBlock(uw); }
            if (fl != null) people(fl);
        }
    }

    static void arrived(ServerPlayerEntity p, RegistryKey<World> k) {
        if (k == FARLANDS) {
            title(p, "THE FAR LANDS", "Where the world breaks. Lakerek's Temple is at X " + RIFT_X + ", Z " + RIFT_Z, Formatting.LIGHT_PURPLE);
            p.sendMessage(Msg.info("Follow the old stone path east to Lakerek's Temple (X " + RIFT_X + "). Its portal leads to the Forge. Go south (+Z) and the land breaks more and more."), false);
        }
    }

    static boolean in(ServerPlayerEntity p, double x1, double y1, double z1, double x2, double y2, double z2) {
        return p.getX() >= x1 && p.getX() <= x2 && p.getY() >= y1 && p.getY() <= y2 && p.getZ() >= z1 && p.getZ() <= z2;
    }

    static void underworldGates(ServerPlayerEntity p) {
        int hy = Landmarks.y("portal_hub");
        if (hy != Integer.MIN_VALUE && Math.abs(p.getZ() - Landmarks.HUB_Z) < 28) {
            for (int i = 0; i < HUB.length; i++) {
                int[] g = Landmarks.hubGate(i, 0, hy, Landmarks.HUB_Z);
                if (in(p, g[0] - 0.2, g[1] - 0.5, g[2] - 0.1, g[0] + 1.2, g[1] + 3, g[2] + 2.1)) { HUB[i].go().apply(p); return; }
            }
        }
        int ly = Landmarks.y("hall");
        if (ly != Integer.MIN_VALUE) {
            int pz = Landmarks.HALL_Z + 86 - 6;
            if (in(p, -1.6, ly - 2, pz - 1.6, 2.6, ly + 1, pz + 2.6)) { // the End portal at the end of the Hall: into the Wormhole
                send(p, UNDERWORLD, 0.5, ly - 6, Landmarks.FORGE_Z + 0.5, p.getYaw(), "The Wormhole");
                title(p, "THE WORMHOLE", "Falling through broken worlds...", Formatting.DARK_PURPLE);
            }
        }
    }

    static void farGates(ServerPlayerEntity p) {
        int ty = Landmarks.y("lakerek");
        if (ty == Integer.MIN_VALUE) return;
        int py = ty - 1 + 16;
        if (in(p, RIFT_X - 0.5, py, -1.2, RIFT_X + 1.5, py + 5, 1.2)) {
            MinecraftServer s = p.getEntityWorld().getServer();
            int hy = Landmarks.ensure(s, "hall");
            send(p, UNDERWORLD, 0.5, hy, Landmarks.HALL_Z - 3 + 0.5, 0, "The Forge sector");
            title(p, "THE UNDERWORLD", "The Forge sector. Walk past the ten statues.", Formatting.DARK_AQUA);
        } else if (Math.abs(p.getX() - RIFT_X) < 6 && Math.abs(p.getZ()) < 6) p.setPortalCooldown(20);
        if (p.getEntityWorld().getServer().getTicks() % 20 == 0 && p.squaredDistanceTo(RIFT_X, py, 0) < 64 * 64)
            p.getEntityWorld().spawnParticles(ParticleTypes.REVERSE_PORTAL, RIFT_X + 0.5, py + 2, 0, 20, 0.3, 1.2, 0.6, 0.05);
    }

    /** Standing next to the Ritual Castle's gold block makes the world stutter (it does not really lag the server). */
    static void goldBlock(ServerWorld w) {
        int cy = Landmarks.y("ritual_castle");
        if (cy == Integer.MIN_VALUE) return;
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.squaredDistanceTo(Landmarks.CASTLE_X + 0.5, cy + 1, 0.5) > 5 * 5) continue;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 3, true, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 120, 0, true, false));
            if (w.getServer().getTicks() % 100 == 0) Msg.bar(p, Text.literal("The gold block hums... the world stutters around you.").formatted(Formatting.GOLD));
        }
    }

    // ------------------------------------------------------------------ the Far Lands camp

    static BlockPos campAt;
    static BlockPos camp(ServerWorld w) {
        if (campAt != null) return campAt;
        BlockPos g = null;
        for (int r = 0; r <= 384 && g == null; r += 32)
            for (int k = 0; k < (r == 0 ? 1 : 12) && g == null; k++) {
                int tx = (int) (Math.cos(k * Math.PI / 6) * r), tz = (int) (Math.sin(k * Math.PI / 6) * r);
                w.getChunk(tx >> 4, tz >> 4);
                int ty = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx, tz);
                if (ty >= 64 && ty <= 110 && w.getFluidState(new BlockPos(tx, ty - 1, tz)).isEmpty()) g = new BlockPos(tx, ty, tz);
            }
        campAt = g != null ? g : farGround(w, 0, 0);
        final int X = campAt.getX(), Z = campAt.getZ(), y = campAt.getY();
        Draw d = new Draw(w);
        if (!d.get(X, y - 1, Z).isOf(Blocks.STONE_BRICKS)) buildCamp(w, d, X, y, Z);
        return campAt;
    }

    /** The Far Lands camp: a round stone square with a campfire and log benches, two tents, a lookout and a signpost. */
    static void buildCamp(ServerWorld w, Draw d, int X, int y, int Z) {
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double dd = Math.sqrt(dx * dx + dz * dz);
            if (dd > 7.4) continue;
            d.foundation(X + dx, y - 2, Z + dz, Blocks.COBBLESTONE.getDefaultState(), 6);
            d.set(X + dx, y - 1, Z + dz, dd < 1 ? Blocks.STONE_BRICKS : dd > 6.4 ? Blocks.MOSSY_COBBLESTONE : (dx + dz) % 3 == 0 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS);
            for (int h = 0; h < 7; h++) d.set(X + dx, y + h, Z + dz, Blocks.AIR);
        }
        // campfire with log benches (south of where you arrive)
        int fz = Z + 3;
        d.set(X, y, fz, Blocks.CAMPFIRE);
        d.set(X, y - 1, fz, Blocks.COBBLESTONE);
        for (int a = -1; a <= 1; a++) {
            d.set(X + a, y, fz + 2, Blocks.SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, net.minecraft.util.math.Direction.Axis.X));
            d.set(X - 2, y, fz + a, Blocks.SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, net.minecraft.util.math.Direction.Axis.Z));
            d.set(X + 2, y, fz + a, Blocks.SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, net.minecraft.util.math.Direction.Axis.Z));
        }
        // two tents (white and red wool A-frames)
        for (int[] t : new int[][]{{-5, -2, 0}, {5, -2, 1}}) {
            int tx = X + t[0], tz = Z + t[1];
            Block wool = t[2] == 0 ? Blocks.WHITE_WOOL : Blocks.RED_WOOL;
            for (int dz = 0; dz <= 3; dz++) for (int h = 0; h <= 2; h++) {
                d.set(tx - (2 - h), y + h, tz + dz, wool);
                d.set(tx + (2 - h), y + h, tz + dz, wool);
                if (dz == 0 && h < 2) for (int a = -(1 - h); a <= 1 - h; a++) if (a != 0 || h > 0) d.set(tx + a, y + h, tz, wool); // back wall
            }
            for (int dz = 0; dz <= 3; dz++) d.set(tx, y + 3, tz + dz, Blocks.SPRUCE_FENCE);
            d.set(tx, y, tz + 1, t[2] == 0 ? Blocks.WHITE_BED : Blocks.RED_BED);
            d.set(tx, y + 2, tz + 4, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
            d.set(tx, y + 3, tz + 4, Blocks.SPRUCE_FENCE);
        }
        // a little wooden lookout with a roof
        int lx = X - 4, lz = Z + 5;
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) for (int h = 0; h < 5; h++) d.set(lx + c[0], y + h, lz + c[1], Blocks.SPRUCE_LOG);
        d.box(lx - 1, y + 4, lz - 1, lx + 1, y + 4, lz + 1, Blocks.SPRUCE_PLANKS);
        for (int h = 0; h < 4; h++) d.set(lx, y + h, lz + 2, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, net.minecraft.util.math.Direction.SOUTH));
        d.set(lx, y + 4, lz + 1, Blocks.AIR);
        Arch.pyramid(d, lx - 1, lz - 1, lx + 1, lz + 1, y + 7, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS.getDefaultState());
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) for (int h = 5; h < 7; h++) d.set(lx + c[0], y + h, lz + c[1], Blocks.SPRUCE_FENCE);
        // lantern posts around the square and a signpost to the temple
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.3;
            int px = X + (int) Math.round(Math.cos(a) * 6.5), pz = Z + (int) Math.round(Math.sin(a) * 6.5);
            if (!d.air(px, y, pz)) continue;
            d.set(px, y, pz, Blocks.SPRUCE_FENCE); d.set(px, y + 1, pz, Blocks.SPRUCE_FENCE); d.set(px, y + 2, pz, Blocks.LANTERN);
        }
        d.set(X + 3, y, Z - 3, Blocks.SPRUCE_FENCE); d.set(X + 3, y + 1, Z - 3, Blocks.SPRUCE_FENCE);
        Landmarks.sign(w, d, X + 4, y + 1, Z - 3, net.minecraft.util.math.Direction.EAST, "Lakerek's Temple ->");
        d.set(X + 2, y, Z - 5, Blocks.BARREL); d.set(X + 3, y, Z - 5, Blocks.CRAFTING_TABLE); d.set(X + 1, y, Z - 5, Blocks.CHEST);
    }

    // ------------------------------------------------------------------ people

    static final String[] HALASTAIR_LINES = {
        "So. Another soul fell through the Wormhole.",
        "I am Halastair, the Mage of the Deep. The Soul Keepers answer to me.",
        "The Forge is whatever you need it to be. But it does not give. It trades.",
        "Prove yourself, apprentice, and one day the Forge Core will open for you.",
        "Few climb out of the Underworld. Most simply... fall further.",
    };

    /** A place where people stand: they are made when a player comes within 40 blocks. */
    record Post(String id, RegistryKey<World> world, String mark, String name, String tag, int dx, int dy, int dz, int count, BotMode mode, BotDifficulty diff, String skin) {}
    static final Post[] POSTS = {
        new Post("keep", UNDERWORLD, "keep", "Soul Keeper", SOUL, -6, 0, -3, 4, BotMode.GUARD, BotDifficulty.HARD, "auto"),
        new Post("hub", UNDERWORLD, "portal_hub", "Soul Keeper", SOUL, -4, 0, 18, 2, BotMode.GUARD, BotDifficulty.HARD, "auto"),
        new Post("respite", UNDERWORLD, "respite", "Soul Keeper", SOUL, -3, 0, 3, 3, BotMode.GUARD, BotDifficulty.HARD, "auto"),
        new Post("castle", UNDERWORLD, "ritual_castle", "Soul Keeper", SOUL, 14, 0, -3, 3, BotMode.GUARD, BotDifficulty.HARD, "auto"),
        new Post("forge", UNDERWORLD, "forge", "Halastair", HALA, 0, 0, 7, 1, BotMode.IDLE, BotDifficulty.INSANE, "auto"),
        new Post("oath", UNDERWORLD, "oathbinder", "OathBinder", PERSON, 0, 2, 13, 1, BotMode.IDLE, BotDifficulty.INSANE, "auto"),
        new Post("scholars", UNDERWORLD, "citadel", "Scholar", PERSON, -6, 0, 4, 3, BotMode.IDLE, BotDifficulty.EASY, "auto"),
        new Post("lakerek", FARLANDS, "lakerek", "Lakerek", PERSON, 2, 16, 0, 1, BotMode.IDLE, BotDifficulty.INSANE, "auto"),
        new Post("lguards", FARLANDS, "lakerek", "Far Lands Guard", PERSON, -18, 4, 0, 2, BotMode.GUARD, BotDifficulty.HARD, "auto"),
        new Post("zam", FARLANDS, "zam_echo", "Zam Echo", ECHO, -3, 0, -3, 4, BotMode.IDLE, BotDifficulty.EASY, "auto"),
        new Post("planet", FARLANDS, "planetlord", "PlanetLord", PERSON, 2, 0, 0, 1, BotMode.IDLE, BotDifficulty.HARD, "auto"),
    };
    static final Map<String, UUID[]> AT = new HashMap<>();

    static boolean alive(ServerWorld w, UUID id) { return id != null && w.getEntity(id) instanceof BotEntity b && b.isAlive(); }

    static void people(ServerWorld w) {
        for (Post post : POSTS) {
            if (post.world != w.getRegistryKey()) continue;
            int my = Landmarks.y(post.mark);
            if (my == Integer.MIN_VALUE) continue;
            Landmarks.Mark m = Landmarks.mark(post.mark);
            int y = post.mark.equals("forge") ? Landmarks.FORGE_FLOOR + 1 : my;
            int x = m.x() + post.dx, z = m.z() + post.dz;
            boolean near = false;
            for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(x, y + post.dy, z) < 40 * 40) { near = true; break; }
            if (!near) continue;
            UUID[] ids = AT.computeIfAbsent(post.id, k -> new UUID[post.count]);
            String key = "fracture_post_" + post.id;
            for (int i = 0; i < post.count; i++) {
                if (alive(w, ids[i])) continue;
                var old = w.getEntitiesByClass(BotEntity.class, new Box(x - 40, y - 40, z - 40, x + 40, y + 40, z + 40),
                        b -> b.getCommandTags().contains(key) && !Arrays.asList(ids).contains(b.getUuid()));
                if (!old.isEmpty()) { ids[i] = old.get(0).getUuid(); continue; }
                ids[i] = person(w, post.name, post.tag, x + i * 3, y + post.dy, z, post.mode, post.diff, post.skin);
                if (ids[i] != null && w.getEntity(ids[i]) instanceof BotEntity b) b.addCommandTag(key);
            }
        }
        // Halastair talks to players near him
        UUID[] h = AT.get("forge");
        if (h != null && h[0] != null && w.getEntity(h[0]) != null) {
            var hal = w.getEntity(h[0]);
            for (ServerPlayerEntity p : w.getPlayers()) {
                if (p.squaredDistanceTo(hal) > 9 * 9) continue;
                long now = System.currentTimeMillis();
                if (now - TALKED.getOrDefault(p.getUuid(), 0L) < 9000) continue;
                TALKED.put(p.getUuid(), now);
                int n = (int) ((now / 9000) % HALASTAIR_LINES.length);
                p.sendMessage(Text.literal("<Halastair> ").formatted(Formatting.DARK_PURPLE).append(Text.literal(HALASTAIR_LINES[n]).formatted(Formatting.LIGHT_PURPLE)), false);
            }
        }
    }

    /** Echoes in the Snow Forest: motionless copies of your friends who died, with their names and skins. */
    static void echoes(ServerWorld w) {
        Set<UUID> keep = new HashSet<>();
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (Zones.under(p.getX(), p.getZ()) != Zones.Under.SNOWY_FOREST) continue;
            var mine = w.getEntitiesByClass(BotEntity.class, p.getBoundingBox().expand(48, 300, 48), b -> b.getCommandTags().contains(ECHO + "_" + p.getUuidAsString()));
            mine.forEach(b -> keep.add(b.getUuid()));
            if (mine.size() >= 2) continue;
            List<String> friends = new ArrayList<>();
            for (Data.Stats st : Data.I.stats.values()) if (st.deaths > 0 && !st.name.isEmpty() && !st.name.equals(p.getName().getString())) friends.add(st.name);
            if (friends.isEmpty()) for (Data.Stats st : Data.I.stats.values()) if (!st.name.isEmpty() && !st.name.equals(p.getName().getString())) friends.add(st.name);
            if (friends.isEmpty()) friends.add("a lost friend");
            String who = friends.get(w.getRandom().nextInt(friends.size()));
            double a = w.getRandom().nextDouble() * Math.PI * 2;
            int ex = (int) (p.getX() + Math.cos(a) * 14), ez = (int) (p.getZ() + Math.sin(a) * 14);
            BlockPos f = floorAt(w, ex, ez);
            if (f == null) continue;
            UUID id = person(w, "Echo of " + who, ECHO, f.getX(), f.getY(), f.getZ(), BotMode.IDLE, BotDifficulty.EASY, who.contains(" ") ? "auto" : who);
            if (id != null && w.getEntity(id) instanceof BotEntity b) {
                b.addCommandTag(ECHO + "_" + p.getUuidAsString());
                b.setAiDisabled(true); // they never move
                b.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, -1, 0, true, false));
                keep.add(id);
            }
        }
        // echoes fade away when nobody is looking at them
        for (ServerPlayerEntity p : w.getPlayers())
            for (BotEntity b : w.getEntitiesByClass(BotEntity.class, p.getBoundingBox().expand(96, 300, 96), b -> b.getCommandTags().stream().anyMatch(t -> t.startsWith(ECHO + "_"))))
                if (!keep.contains(b.getUuid())) b.discard();
    }

    static UUID person(ServerWorld w, String name, String tag, int x, int y, int z, BotMode mode, BotDifficulty diff, String skin) {
        BotEntity bot = ModEntities.BOT.create(w, SpawnReason.STRUCTURE);
        if (bot == null) return null;
        bot.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 180, 0);
        bot.setBotName(tag.equals(ECHO) || BotManager.get(name) == null ? name : BotManager.uniqueName(name)); // echoes keep the full name
        bot.applyDifficulty(diff, true);
        bot.setSkin(skin);
        bot.setTeam(tag.equals(SOUL) ? "aqua" : tag.equals(ECHO) ? "white" : "purple");
        bot.mode = mode;
        bot.guardPos = new BlockPos(x, y, z);
        if (tag.equals(SOUL)) soulKeeperArmour(w, bot);
        for (EquipmentSlot s : EquipmentSlot.values()) bot.setEquipmentDropChance(s, 0f);
        bot.addCommandTag(tag);
        w.spawnEntity(bot);
        BotManager.onLoad(bot);
        return bot.getUuid();
    }

    /** Soul Keepers wear netherite armour with green (emerald) trims. */
    static void soulKeeperArmour(ServerWorld w, BotEntity bot) {
        try {
            var mats = w.getRegistryManager().getOrThrow(RegistryKeys.TRIM_MATERIAL);
            var pats = w.getRegistryManager().getOrThrow(RegistryKeys.TRIM_PATTERN);
            ArmorTrim trim = new ArmorTrim(mats.getOrThrow(ArmorTrimMaterials.EMERALD), pats.getOrThrow(ArmorTrimPatterns.WARD));
            Item[] items = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            for (int i = 0; i < 4; i++) { ItemStack it = new ItemStack(items[i]); it.set(DataComponentTypes.TRIM, trim); bot.equipStack(slots[i], it); }
        } catch (RuntimeException ignored) {}
    }

    // ------------------------------------------------------------------ the Citadel's records

    /** Books in the Citadel: title, then pages. Written for Fracture. */
    static String[][] records() {
        return new String[][]{
            {"The First Era", "In the beginning the server was quiet. Players built homes, farms and the first towns.", "Then came the first cannon that could hit anywhere: the Orbital Strike. Nothing was safe again."},
            {"The LAW", "The LAW was formed to keep order. Its soldiers built great bases and a prison in the capital.", "Many who broke the rules were locked away. Some escaped. The LAW never forgot them."},
            {"The Far Lands", "Past 12,550,821 blocks the world breaks. Walls of land reach the sky, and further out everything repeats.", "Some say the repeating lands copy anything built there, even cannons. Beyond the Grid there is only the void."},
            {"The Fall", "When NULL came, the City of Gods and the Far Lands Civilization were torn apart.", "Those who survived the fall found a way down, below the Nether: the Underworld."},
            {"The Soul Keepers", "The Soul Keepers guard the Underworld. Only they may change it, and those who carry a Bound Soul.", "They wear green on their armour, and they keep the twenty portals of the Hub."},
            {"The Forge", "Beyond the Hall of Ten Statues lies the Wormhole. Those who fall through it meet Halastair, the Mage of the Deep.", "The Forge is whatever you need it to be. Its Core has never been opened."},
            {"The Astral", "At the western edge the ground breaks into islands over the void. The Void Trials test all who cross.", "We, the Scholars, keep this Citadel so that nothing that happened is ever lost."},
            {"Echoes", "In the Snow Forest you may meet friends who are gone. They do not move. They only watch.", "Do not follow them into the cold."},
        };
    }
}
