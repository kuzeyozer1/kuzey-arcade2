package fun.kuzeyarcade.fracture.tools;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.argument.BlockStateArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Built-in World Edit for operators.
 * The wand (a wooden axe called "Fracture Wand"): left-click a block for corner 1, right-click for corner 2.
 * Commands start with two slashes, like the real thing: //set, //replace, //walls, //sphere, //copy, //cut, //paste, //undo, //redo.
 * Every edit can be undone (chests keep their items too). Big edits are capped so the server never freezes.
 */
public final class WorldEdit {
    private WorldEdit() {}

    /** Blocks are changed without updating their neighbours (no sand falling, no water flowing), like World Edit. */
    static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS | Block.SKIP_BLOCK_ENTITY_REPLACED_CALLBACK;
    static final int HISTORY = 15;

    /** One block before or after an edit. nbt = a chest's items and so on, or null. */
    record Snap(BlockPos pos, BlockState state, NbtCompound nbt) {}
    /** One edit that can be undone: what was there before and what was put. */
    record Edit(World world, List<Snap> before, List<Snap> after) {}
    /** Copied blocks, stored relative to where the player stood when copying. */
    record Clip(List<Snap> blocks, int sizeX, int sizeY, int sizeZ) {}

    static final class Session {
        BlockPos a, b;
        World world;
        Clip clip;
        final Deque<Edit> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    }

    static final Map<UUID, Session> SESSIONS = new HashMap<>();

    static Session s(ServerPlayerEntity p) { return SESSIONS.computeIfAbsent(p.getUuid(), k -> new Session()); }

    // ------------------------------------------------------------------ wand

    public static ItemStack wand() {
        ItemStack st = new ItemStack(Items.WOODEN_AXE);
        st.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Fracture Wand").formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD));
        NbtCompound tag = new NbtCompound();
        tag.putBoolean("fracture_wand", true);
        st.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));
        st.set(DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(List.of(
            Text.literal("Left-click: corner 1").formatted(Formatting.GRAY),
            Text.literal("Right-click: corner 2").formatted(Formatting.GRAY),
            Text.literal("Then //set stone, //copy, //paste...").formatted(Formatting.DARK_GRAY))));
        return st;
    }

    public static boolean isWand(ItemStack st) {
        if (!st.isOf(Items.WOODEN_AXE)) return false;
        NbtComponent c = st.get(DataComponentTypes.CUSTOM_DATA);
        return c != null && c.copyNbt().getBoolean("fracture_wand", false);
    }

    static boolean allowed(PlayerEntity p) { return Config.I.worldEditEnabled && p instanceof ServerPlayerEntity sp && Msg.isOp(sp); }

    /** Left-click with the wand: corner 1 (and the block is not broken). */
    public static ActionResult attackBlock(PlayerEntity player, World world, Hand hand, BlockPos pos) {
        if (world.isClient() || !isWand(player.getStackInHand(hand))) return ActionResult.PASS;
        if (!allowed(player)) return ActionResult.PASS;
        ServerPlayerEntity p = (ServerPlayerEntity) player;
        Session s = s(p);
        if (s.world != world) { s.b = null; s.world = world; }
        s.a = pos.toImmutable();
        Msg.bar(p, Msg.info("Corner 1: " + pos.toShortString() + sizeText(s)));
        Msg.sound(p, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.6f, 1.6f);
        return ActionResult.FAIL;
    }

    /** Right-click with the wand: corner 2 (and no log stripping). */
    public static ActionResult useBlock(PlayerEntity player, World world, Hand hand, BlockPos pos) {
        if (world.isClient() || hand != Hand.MAIN_HAND || !isWand(player.getStackInHand(hand))) return ActionResult.PASS;
        if (!allowed(player)) return ActionResult.PASS;
        ServerPlayerEntity p = (ServerPlayerEntity) player;
        Session s = s(p);
        if (s.world != world) { s.a = null; s.world = world; }
        s.b = pos.toImmutable();
        Msg.bar(p, Msg.info("Corner 2: " + pos.toShortString() + sizeText(s)));
        Msg.sound(p, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.6f, 1.2f);
        return ActionResult.FAIL;
    }

    static String sizeText(Session s) {
        BlockBox box = box(s);
        return box == null ? "" : " (" + box.getBlockCountX() + "×" + box.getBlockCountY() + "×" + box.getBlockCountZ() + " = " + volume(box) + " blocks)";
    }

    static BlockBox box(Session s) { return s.a == null || s.b == null ? null : BlockBox.create(s.a, s.b); }
    static long volume(BlockBox b) { return (long) b.getBlockCountX() * b.getBlockCountY() * b.getBlockCountZ(); }

    /** Show the selection's edges to the player holding the wand. */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 10 != 0 || SESSIONS.isEmpty()) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Session s = SESSIONS.get(p.getUuid());
            if (s == null || s.world != p.getEntityWorld() || !isWand(p.getMainHandStack())) continue;
            BlockBox b = box(s);
            if (b == null) continue;
            ServerWorld w = (ServerWorld) s.world;
            double x1 = b.getMinX(), y1 = b.getMinY(), z1 = b.getMinZ(), x2 = b.getMaxX() + 1, y2 = b.getMaxY() + 1, z2 = b.getMaxZ() + 1;
            DustParticleEffect dust = new DustParticleEffect(0xC060FF, 1.0f);
            double[][] edges = {
                {x1, y1, z1, x2, y1, z1}, {x1, y2, z1, x2, y2, z1}, {x1, y1, z2, x2, y1, z2}, {x1, y2, z2, x2, y2, z2},
                {x1, y1, z1, x1, y2, z1}, {x2, y1, z1, x2, y2, z1}, {x1, y1, z2, x1, y2, z2}, {x2, y1, z2, x2, y2, z2},
                {x1, y1, z1, x1, y1, z2}, {x2, y1, z1, x2, y1, z2}, {x1, y2, z1, x1, y2, z2}, {x2, y2, z1, x2, y2, z2}};
            int budget = 240;
            for (double[] e : edges) {
                double len = Math.sqrt(Math.pow(e[3] - e[0], 2) + Math.pow(e[4] - e[1], 2) + Math.pow(e[5] - e[2], 2));
                int n = (int) Math.max(2, Math.min(budget / 12, len * 2));
                for (int i = 0; i <= n; i++) {
                    double t = i / (double) n;
                    double x = e[0] + (e[3] - e[0]) * t, y = e[1] + (e[4] - e[1]) * t, z = e[2] + (e[5] - e[2]) * t;
                    if (p.squaredDistanceTo(x, y, z) > 96 * 96) continue;
                    w.spawnParticles(p, dust, true, false, x, y, z, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    public static void forget(ServerPlayerEntity p) { SESSIONS.remove(p.getUuid()); }

    // ------------------------------------------------------------------ commands

    public static void register(CommandDispatcher<ServerCommandSource> d, CommandRegistryAccess access) {
        d.register(literal("/wand").requires(Msg::isOp).executes(c -> {
            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
            if (!p.getInventory().insertStack(wand())) p.dropItem(wand(), false);
            Msg.good(c.getSource(), "Here is your wand. Left-click a block for corner 1, right-click for corner 2.");
            return 1;
        }));
        d.register(literal("/pos1").requires(Msg::isOp).executes(c -> pos(c, true)));
        d.register(literal("/pos2").requires(Msg::isOp).executes(c -> pos(c, false)));
        d.register(literal("/desel").requires(Msg::isOp).executes(c -> {
            Session s = s(c.getSource().getPlayerOrThrow()); s.a = null; s.b = null;
            Msg.ok(c.getSource(), "Selection cleared."); return 1;
        }));
        d.register(literal("/size").requires(Msg::isOp).executes(c -> {
            Session s = s(c.getSource().getPlayerOrThrow());
            BlockBox b = box(s);
            if (b == null) { Msg.bad(c.getSource(), "Pick two corners first (//wand)."); return 0; }
            Msg.ok(c.getSource(), "Selection: " + s.a.toShortString() + " to " + s.b.toShortString() + sizeText(s));
            return 1;
        }));
        d.register(literal("/set").requires(Msg::isOp).then(argument("block", BlockStateArgumentType.blockState(access)).executes(c ->
            fill(c, BlockStateArgumentType.getBlockState(c, "block").getBlockState(), null, Shape.CUBOID))));
        d.register(literal("/walls").requires(Msg::isOp).then(argument("block", BlockStateArgumentType.blockState(access)).executes(c ->
            fill(c, BlockStateArgumentType.getBlockState(c, "block").getBlockState(), null, Shape.WALLS))));
        d.register(literal("/outline").requires(Msg::isOp).then(argument("block", BlockStateArgumentType.blockState(access)).executes(c ->
            fill(c, BlockStateArgumentType.getBlockState(c, "block").getBlockState(), null, Shape.OUTLINE))));
        d.register(literal("/replace").requires(Msg::isOp).then(argument("from", BlockStateArgumentType.blockState(access))
            .then(argument("to", BlockStateArgumentType.blockState(access)).executes(c ->
                fill(c, BlockStateArgumentType.getBlockState(c, "to").getBlockState(), BlockStateArgumentType.getBlockState(c, "from").getBlockState().getBlock(), Shape.CUBOID)))));
        d.register(literal("/sphere").requires(Msg::isOp).then(argument("block", BlockStateArgumentType.blockState(access))
            .then(argument("radius", IntegerArgumentType.integer(1, 40)).executes(c -> sphere(c, false)))));
        d.register(literal("/hsphere").requires(Msg::isOp).then(argument("block", BlockStateArgumentType.blockState(access))
            .then(argument("radius", IntegerArgumentType.integer(1, 40)).executes(c -> sphere(c, true)))));
        d.register(literal("/copy").requires(Msg::isOp).executes(c -> copy(c, false)));
        d.register(literal("/cut").requires(Msg::isOp).executes(c -> copy(c, true)));
        d.register(literal("/paste").requires(Msg::isOp).executes(c -> paste(c, false))
            .then(literal("-a").executes(c -> paste(c, true))));
        d.register(literal("/rotate").requires(Msg::isOp).executes(c -> rotate(c)));
        d.register(literal("/undo").requires(Msg::isOp).executes(c -> undo(c, true)));
        d.register(literal("/redo").requires(Msg::isOp).executes(c -> undo(c, false)));
    }

    static int pos(CommandContext<ServerCommandSource> c, boolean first) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        if (s.world != p.getEntityWorld()) { s.a = null; s.b = null; s.world = p.getEntityWorld(); }
        BlockPos at = p.getBlockPos();
        if (first) s.a = at; else s.b = at;
        Msg.ok(c.getSource(), "Corner " + (first ? 1 : 2) + ": " + at.toShortString() + sizeText(s));
        return 1;
    }

    enum Shape { CUBOID, WALLS, OUTLINE }

    static BlockBox needBox(CommandContext<ServerCommandSource> c, Session s) {
        BlockBox b = box(s);
        if (b == null) { Msg.bad(c.getSource(), "Pick two corners first: //wand, then left-click and right-click two blocks."); return null; }
        if (s.world != c.getSource().getWorld()) { Msg.bad(c.getSource(), "Your selection is in another world."); return null; }
        if (volume(b) > Config.I.worldEditMaxBlocks) {
            Msg.bad(c.getSource(), "That's " + volume(b) + " blocks. The limit is " + Config.I.worldEditMaxBlocks + " so the server doesn't freeze (change worldEditMaxBlocks in the config).");
            return null;
        }
        return b;
    }

    static int fill(CommandContext<ServerCommandSource> c, BlockState to, Block onlyFrom, Shape shape) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        BlockBox b = needBox(c, s);
        if (b == null) return 0;
        List<BlockPos> list = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ())) {
            boolean edgeX = pos.getX() == b.getMinX() || pos.getX() == b.getMaxX();
            boolean edgeY = pos.getY() == b.getMinY() || pos.getY() == b.getMaxY();
            boolean edgeZ = pos.getZ() == b.getMinZ() || pos.getZ() == b.getMaxZ();
            if (shape == Shape.WALLS && !(edgeX || edgeZ)) continue;
            if (shape == Shape.OUTLINE && !(edgeX || edgeY || edgeZ)) continue;
            list.add(pos.toImmutable());
        }
        ServerWorld w = c.getSource().getWorld();
        int n = apply(p, w, list, pos -> onlyFrom != null && !w.getBlockState(pos).isOf(onlyFrom) ? null : to);
        Msg.good(c.getSource(), "Changed " + n + " blocks. //undo to take it back.");
        return n;
    }

    static int sphere(CommandContext<ServerCommandSource> c, boolean hollow) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        BlockState to = BlockStateArgumentType.getBlockState(c, "block").getBlockState();
        int r = IntegerArgumentType.getInteger(c, "radius");
        BlockPos center = p.getBlockPos();
        List<BlockPos> list = new ArrayList<>();
        double outer = (r + 0.5) * (r + 0.5), inner = (r - 0.5) * (r - 0.5);
        for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
            double d = x * x + y * y + z * z;
            if (d > outer || (hollow && d < inner)) continue;
            list.add(center.add(x, y, z));
        }
        ServerWorld w = c.getSource().getWorld();
        int n = apply(p, w, list, pos -> to);
        Msg.good(c.getSource(), "Made a " + (hollow ? "hollow " : "") + "sphere of " + n + " blocks. //undo to take it back.");
        return n;
    }

    interface Pick { BlockState at(BlockPos pos); }

    /** Change blocks and remember what was there, so it can be undone. Returns how many changed. */
    static int apply(ServerPlayerEntity p, ServerWorld w, List<BlockPos> list, Pick pick) {
        List<Snap> before = new ArrayList<>(), after = new ArrayList<>();
        for (BlockPos pos : list) {
            if (!w.isInBuildLimit(pos)) continue;
            BlockState to = pick.at(pos);
            if (to == null) continue;
            BlockState from = w.getBlockState(pos);
            if (from == to && w.getBlockEntity(pos) == null) continue;
            before.add(snap(w, pos));
            put(w, pos, to, null);
            after.add(new Snap(pos, to, null));
        }
        if (!before.isEmpty()) remember(p, new Edit(w, before, after));
        return before.size();
    }

    static Snap snap(World w, BlockPos pos) {
        BlockEntity be = w.getBlockEntity(pos);
        return new Snap(pos.toImmutable(), w.getBlockState(pos), be == null ? null : be.createNbtWithIdentifyingData(w.getRegistryManager()));
    }

    static void put(World w, BlockPos pos, BlockState st, NbtCompound nbt) {
        if (w.getBlockEntity(pos) instanceof net.minecraft.inventory.Inventory inv) inv.clear(); // no item drops when replaced
        w.setBlockState(pos, st, FLAGS);
        if (nbt != null) {
            BlockEntity be = BlockEntity.createFromNbt(pos, st, nbt, w.getRegistryManager());
            if (be != null) w.addBlockEntity(be);
        }
    }

    static void remember(ServerPlayerEntity p, Edit e) {
        Session s = s(p);
        s.undo.push(e);
        while (s.undo.size() > HISTORY) s.undo.removeLast();
        s.redo.clear();
    }

    static int undo(CommandContext<ServerCommandSource> c, boolean undo) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        Deque<Edit> from = undo ? s.undo : s.redo, to = undo ? s.redo : s.undo;
        Edit e = from.poll();
        if (e == null) { Msg.bad(c.getSource(), undo ? "Nothing to undo." : "Nothing to redo."); return 0; }
        List<Snap> put = undo ? e.before() : e.after();
        if (undo) { for (int i = put.size() - 1; i >= 0; i--) { Snap sn = put.get(i); put(e.world(), sn.pos(), sn.state(), sn.nbt()); } }
        else for (Snap sn : put) put(e.world(), sn.pos(), sn.state(), sn.nbt());
        to.push(e);
        Msg.good(c.getSource(), (undo ? "Undid " : "Redid ") + put.size() + " blocks." + (undo ? " (" + s.undo.size() + " more to undo)" : ""));
        return put.size();
    }

    static int copy(CommandContext<ServerCommandSource> c, boolean cut) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        BlockBox b = needBox(c, s);
        if (b == null) return 0;
        ServerWorld w = c.getSource().getWorld();
        BlockPos origin = p.getBlockPos();
        List<Snap> blocks = new ArrayList<>();
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ())) {
            Snap sn = snap(w, pos);
            blocks.add(new Snap(pos.subtract(origin), sn.state(), sn.nbt()));
            all.add(pos.toImmutable());
        }
        s.clip = new Clip(blocks, b.getBlockCountX(), b.getBlockCountY(), b.getBlockCountZ());
        if (cut) {
            BlockState air = Blocks.AIR.getDefaultState();
            int n = apply(p, w, all, pos -> air);
            Msg.good(c.getSource(), "Cut " + n + " blocks. //paste to put them where you stand.");
        } else Msg.good(c.getSource(), "Copied " + blocks.size() + " blocks. Stand somewhere and //paste.");
        return blocks.size();
    }

    static int paste(CommandContext<ServerCommandSource> c, boolean skipAir) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        if (s.clip == null) { Msg.bad(c.getSource(), "Copy something first with //copy."); return 0; }
        ServerWorld w = c.getSource().getWorld();
        BlockPos origin = p.getBlockPos();
        List<Snap> before = new ArrayList<>(), after = new ArrayList<>();
        for (Snap sn : s.clip.blocks()) {
            if (skipAir && sn.state().isAir()) continue;
            BlockPos pos = origin.add(sn.pos());
            if (!w.isInBuildLimit(pos)) continue;
            before.add(snap(w, pos));
            NbtCompound nbt = sn.nbt() == null ? null : sn.nbt().copy();
            put(w, pos, sn.state(), nbt);
            after.add(new Snap(pos, sn.state(), nbt == null ? null : nbt.copy()));
        }
        if (!before.isEmpty()) remember(p, new Edit(w, before, after));
        Msg.good(c.getSource(), "Pasted " + after.size() + " blocks. //undo to take it back.");
        return after.size();
    }

    /** Turn the copied blocks a quarter turn clockwise (seen from above). */
    static int rotate(CommandContext<ServerCommandSource> c) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        Session s = s(p);
        if (s.clip == null) { Msg.bad(c.getSource(), "Copy something first with //copy."); return 0; }
        List<Snap> out = new ArrayList<>();
        for (Snap sn : s.clip.blocks()) {
            BlockPos r = new BlockPos(-sn.pos().getZ(), sn.pos().getY(), sn.pos().getX());
            out.add(new Snap(r, sn.state().rotate(net.minecraft.util.BlockRotation.CLOCKWISE_90), sn.nbt()));
        }
        s.clip = new Clip(out, s.clip.sizeZ(), s.clip.sizeY(), s.clip.sizeX());
        Msg.good(c.getSource(), "Turned the copy 90° clockwise. //paste it.");
        return 1;
    }

    /** For the Staff tab in the menu. */
    public static Map<String, Object> info(ServerPlayerEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        Session s = SESSIONS.get(p.getUuid());
        m.put("enabled", Config.I.worldEditEnabled);
        m.put("max", Config.I.worldEditMaxBlocks);
        if (s != null) {
            if (s.a != null) m.put("a", s.a.toShortString());
            if (s.b != null) m.put("b", s.b.toShortString());
            BlockBox b = box(s);
            if (b != null) m.put("volume", volume(b));
            m.put("undo", s.undo.size());
            m.put("redo", s.redo.size());
            if (s.clip != null) m.put("clip", s.clip.blocks().size());
        }
        return m;
    }
}
