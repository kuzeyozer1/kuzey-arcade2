package fun.kuzeyarcade.fracture.tools;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Msg;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Grief log: remembers who broke and placed which block, where and when.
 * Staff can look at a block (/grief here), see what happened nearby (/grief near) or by a player (/grief player),
 * and roll back a griefer's changes (/grief rollback <player> <minutes>).
 * The newest changes stay in memory; every change is also written to config/fracture-smp/grief-log.txt.
 */
public final class GriefLog {
    private GriefLog() {}

    public record Entry(long time, UUID who, String name, RegistryKey<World> dim, BlockPos pos, boolean placed, BlockState state) {}

    static final ArrayDeque<Entry> LOG = new ArrayDeque<>();
    static final List<String> PENDING = new ArrayList<>();
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static void broke(PlayerEntity p, World w, BlockPos pos, BlockState old) { add(p, w, pos, false, old); }
    public static void placed(PlayerEntity p, World w, BlockPos pos, BlockState now) { add(p, w, pos, true, now); }

    static void add(PlayerEntity p, World w, BlockPos pos, boolean placed, BlockState st) {
        if (!Config.I.griefLogEnabled || w.isClient() || !(p instanceof ServerPlayerEntity) || st.isAir()) return;
        Entry e = new Entry(System.currentTimeMillis(), p.getUuid(), p.getName().getString(), w.getRegistryKey(), pos.toImmutable(), placed, st);
        LOG.addLast(e);
        while (LOG.size() > Math.max(1000, Config.I.griefLogMemory)) LOG.removeFirst();
        PENDING.add(LocalDateTime.now().format(FMT) + " " + e.name + (placed ? " placed " : " broke ") + Registries.BLOCK.getId(st.getBlock())
            + " at " + pos.toShortString() + " in " + w.getRegistryKey().getValue());
    }

    /** Every 10 seconds, write new lines to the log file. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (server.getTicks() % 200 == 0) flush();
    }

    public static void flush() {
        if (PENDING.isEmpty()) return;
        Path f = FabricLoader.getInstance().getConfigDir().resolve("fracture-smp").resolve("grief-log.txt");
        try {
            Files.createDirectories(f.getParent());
            try (BufferedWriter out = Files.newBufferedWriter(f, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                for (String l : PENDING) { out.write(l); out.newLine(); }
            }
        } catch (IOException ex) { fun.kuzeyarcade.fracture.FractureSMP.LOG.warn("Could not write the grief log", ex); }
        PENDING.clear();
    }

    // ------------------------------------------------------------------ commands

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("grief").requires(Msg::isOp)
            .executes(c -> { help(c.getSource()); return 1; })
            .then(literal("here").executes(GriefLog::here))
            .then(literal("near").executes(c -> near(c, 8)).then(argument("radius", IntegerArgumentType.integer(1, 64)).executes(c -> near(c, IntegerArgumentType.getInteger(c, "radius")))))
            .then(literal("player").then(argument("name", StringArgumentType.word()).suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(names(), b))
                .executes(c -> player(c, StringArgumentType.getString(c, "name")))))
            .then(literal("rollback").then(argument("name", StringArgumentType.word()).suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(names(), b))
                .then(argument("minutes", IntegerArgumentType.integer(1, 10080))
                    .executes(c -> rollback(c, 100))
                    .then(argument("radius", IntegerArgumentType.integer(1, 1000)).executes(c -> rollback(c, IntegerArgumentType.getInteger(c, "radius"))))))));
    }

    static void help(ServerCommandSource src) {
        Msg.ok(src, "Grief log: /grief here (look at a block) · /grief near [radius] · /grief player <name> · /grief rollback <name> <minutes> [radius]");
    }

    static Set<String> names() { Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER); for (Entry e : LOG) s.add(e.name); return s; }

    static Text line(Entry e) {
        long ago = (System.currentTimeMillis() - e.time) / 1000;
        String when = ago < 60 ? ago + "s ago" : ago < 3600 ? (ago / 60) + "m ago" : ago < 86400 ? (ago / 3600) + "h ago" : (ago / 86400) + "d ago";
        return Text.literal(" " + when + " ").formatted(Formatting.DARK_GRAY)
            .append(Text.literal(e.name).formatted(Formatting.GOLD))
            .append(Text.literal(e.placed ? " placed " : " broke ").formatted(e.placed ? Formatting.GREEN : Formatting.RED))
            .append(Text.literal(Registries.BLOCK.getId(e.state.getBlock()).getPath()).formatted(Formatting.WHITE))
            .append(Text.literal(" at " + e.pos.toShortString()).formatted(Formatting.GRAY));
    }

    static void show(ServerCommandSource src, String title, List<Entry> list) {
        Msg.ok(src, title + (list.isEmpty() ? ": nothing logged." : " (newest first):"));
        for (int i = 0; i < Math.min(10, list.size()); i++) { Entry e = list.get(i); src.sendFeedback(() -> line(e), false); }
        if (list.size() > 10) Msg.ok(src, "...and " + (list.size() - 10) + " more.");
    }

    static List<Entry> newest(java.util.function.Predicate<Entry> f) {
        List<Entry> out = new ArrayList<>();
        for (Iterator<Entry> it = LOG.descendingIterator(); it.hasNext(); ) { Entry e = it.next(); if (f.test(e)) out.add(e); }
        return out;
    }

    static int here(CommandContext<ServerCommandSource> c) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (p == null) return 0;
        HitResult hit = p.raycast(8, 1f, false);
        BlockPos pos = hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK ? bh.getBlockPos() : p.getBlockPos();
        var dim = p.getEntityWorld().getRegistryKey();
        // also count the air block in front of the face we look at, where a broken block used to be
        BlockPos front = hit instanceof BlockHitResult bh2 && hit.getType() == HitResult.Type.BLOCK ? bh2.getBlockPos().offset(bh2.getSide()) : pos;
        show(c.getSource(), "Block " + pos.toShortString(), newest(e -> e.dim == dim && (e.pos.equals(pos) || e.pos.equals(front))));
        return 1;
    }

    static int near(CommandContext<ServerCommandSource> c, int r) {
        BlockPos at = BlockPos.ofFloored(c.getSource().getPosition());
        var dim = c.getSource().getWorld().getRegistryKey();
        show(c.getSource(), "Within " + r + " blocks", newest(e -> e.dim == dim && e.pos.isWithinDistance(at, r)));
        return 1;
    }

    static int player(CommandContext<ServerCommandSource> c, String name) {
        List<Entry> l = newest(e -> e.name.equalsIgnoreCase(name));
        long broke = l.stream().filter(e -> !e.placed).count();
        show(c.getSource(), name + ": " + broke + " broken, " + (l.size() - broke) + " placed", l);
        return 1;
    }

    /** Put back what <name> broke and remove what they placed, in the last N minutes within the radius. */
    static int rollback(CommandContext<ServerCommandSource> c, int radius) {
        String name = StringArgumentType.getString(c, "name");
        int minutes = IntegerArgumentType.getInteger(c, "minutes");
        long since = System.currentTimeMillis() - minutes * 60_000L;
        ServerWorld w = c.getSource().getWorld();
        BlockPos at = BlockPos.ofFloored(c.getSource().getPosition());
        List<Entry> l = newest(e -> e.name.equalsIgnoreCase(name) && e.time >= since && e.dim == w.getRegistryKey() && e.pos.isWithinDistance(at, radius));
        int fixed = 0, skipped = 0;
        for (Entry e : l) { // newest first, so the oldest state wins
            BlockState cur = w.getBlockState(e.pos);
            if (e.placed) {
                if (cur.getBlock() == e.state.getBlock()) { w.setBlockState(e.pos, Blocks.AIR.getDefaultState(), WorldEdit.FLAGS); fixed++; } else skipped++;
            } else {
                if (cur.isAir() || cur.isReplaceable()) { w.setBlockState(e.pos, e.state, WorldEdit.FLAGS); fixed++; } else skipped++;
            }
        }
        Msg.good(c.getSource(), "Rolled back " + fixed + " changes by " + name + " in the last " + minutes + " min" + (skipped > 0 ? " (" + skipped + " were changed again since, so I left them)." : "."));
        return fixed;
    }
}
