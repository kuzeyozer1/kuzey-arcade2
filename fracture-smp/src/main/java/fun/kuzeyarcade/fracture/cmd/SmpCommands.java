package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.Schematic;
import fun.kuzeyarcade.fracture.smp.Events;
import fun.kuzeyarcade.fracture.smp.MenuService;
import fun.kuzeyarcade.fracture.smp.Teleports;
import fun.kuzeyarcade.fracture.world.OutpostLoot;
import net.minecraft.block.Block;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.lang.reflect.Field;
import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Homes, spawn, back, tpa, stats, leaderboards, events and the /smp admin tools. */
public final class SmpCommands {
    private SmpCommands() {}

    static Collection<String> homeNames(CommandContext<ServerCommandSource> c) {
        ServerPlayerEntity p = c.getSource().getPlayer();
        return p == null ? List.of() : Data.I.homes(p.getUuid()).keySet();
    }

    static Collection<String> configKeys() {
        List<String> out = new ArrayList<>();
        for (Field f : Config.class.getFields()) if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) out.add(f.getName());
        return out;
    }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        // ---- menu
        d.register(literal("menu").executes(c -> { MenuService.send(c.getSource().getPlayerOrThrow(), "home", true); return 1; }));
        d.register(literal("fracture").executes(c -> { MenuService.send(c.getSource().getPlayerOrThrow(), "home", true); return 1; })
            .then(literal("help").executes(SmpCommands::help)));

        // ---- homes
        d.register(literal("sethome").executes(c -> sethome(c, "home"))
            .then(argument("name", StringArgumentType.word()).executes(c -> sethome(c, Cmd.str(c, "name")))));
        d.register(literal("home").executes(c -> home(c, "home"))
            .then(argument("name", StringArgumentType.word()).suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(homeNames(c), b))
                .executes(c -> home(c, Cmd.str(c, "name")))));
        d.register(literal("delhome").then(argument("name", StringArgumentType.word()).suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(homeNames(c), b))
            .executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                if (Data.I.homes(p.getUuid()).remove(Cmd.str(c, "name").toLowerCase()) == null) { Msg.bad(c.getSource(), "No home called that."); return 0; }
                Msg.ok(c.getSource(), "Deleted home " + Cmd.str(c, "name")); return 1;
            })));
        d.register(literal("homes").executes(c -> {
            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
            var h = Data.I.homes(p.getUuid());
            if (h.isEmpty()) { Msg.ok(c.getSource(), "No homes yet. /sethome <name>"); return 0; }
            Msg.ok(c.getSource(), "Homes (" + h.size() + "/" + Config.I.maxHomes + "): " + String.join(", ", h.keySet()));
            return h.size();
        }));

        // ---- spawn & back
        d.register(literal("spawn").executes(c -> {
            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
            Data.Loc to = Data.I.spawn;
            if (to == null) {
                BlockPos sp = c.getSource().getServer().getOverworld().getSpawnPoint().getPos();
                to = new Data.Loc("minecraft:overworld", sp.getX() + 0.5, sp.getY(), sp.getZ() + 0.5, 0, 0);
            }
            return result(c, Teleports.go(p, to, "spawn"));
        }));
        d.register(literal("setspawn").requires(Msg::isOp).executes(c -> {
            Data.I.spawn = Data.Loc.of(c.getSource().getPlayerOrThrow());
            Msg.good(c.getSource(), "Spawn set here."); return 1;
        }));
        d.register(literal("back").executes(c -> {
            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
            Data.Loc to = Data.I.backs.get(p.getUuidAsString());
            if (to == null) { Msg.bad(c.getSource(), "Nowhere to go back to."); return 0; }
            return result(c, Teleports.go(p, to, "your last spot"));
        }));

        // ---- tpa
        d.register(literal("tpa").then(argument("player", EntityArgumentType.player()).executes(c ->
            result(c, Teleports.request(c.getSource().getPlayerOrThrow(), EntityArgumentType.getPlayer(c, "player"), false), "Request sent."))));
        d.register(literal("tpahere").then(argument("player", EntityArgumentType.player()).executes(c ->
            result(c, Teleports.request(c.getSource().getPlayerOrThrow(), EntityArgumentType.getPlayer(c, "player"), true), "Request sent."))));
        d.register(literal("tpaccept").executes(c -> result(c, Teleports.answer(c.getSource().getPlayerOrThrow(), true), "Accepted.")));
        d.register(literal("tpdeny").executes(c -> result(c, Teleports.answer(c.getSource().getPlayerOrThrow(), false), "Denied.")));

        // ---- stats
        d.register(literal("stats").executes(c -> stats(c, c.getSource().getPlayerOrThrow()))
            .then(argument("player", EntityArgumentType.player()).executes(c -> stats(c, EntityArgumentType.getPlayer(c, "player")))));
        d.register(literal("leaderboard").executes(c -> board(c, "kills"))
            .then(argument("board", StringArgumentType.word()).suggests(Cmd.suggest(() -> List.of("kills", "botkills", "deaths", "strikes", "events")))
                .executes(c -> board(c, Cmd.str(c, "board")))));

        // ---- events
        d.register(literal("event")
            .then(literal("ffa").requires(Msg::isOp).executes(c -> ev(c, Events.Type.FFA, 40)).then(argument("radius", IntegerArgumentType.integer(10, 120)).executes(c -> ev(c, Events.Type.FFA, IntegerArgumentType.getInteger(c, "radius")))))
            .then(literal("koth").requires(Msg::isOp).executes(c -> ev(c, Events.Type.KOTH, 30)))
            .then(literal("bossrush").requires(Msg::isOp).executes(c -> ev(c, Events.Type.BOSSRUSH, 30)))
            .then(literal("join").executes(c -> result(c, Events.join(c.getSource().getPlayerOrThrow()), "You joined the event!")))
            .then(literal("leave").executes(c -> result(c, Events.leave(c.getSource().getPlayerOrThrow()), "You left the event.")))
            .then(literal("start").executes(c -> {
                if (!Msg.isOp(c.getSource())) { Msg.bad(c.getSource(), "Only operators can start events."); return 0; }
                return result(c, Events.go(c.getSource().getPlayer()), "Starting in 10 seconds!");
            }))
            .then(literal("stop").requires(Msg::isOp).executes(c -> { Events.stop("The event was stopped."); return 1; }))
            .then(literal("addbots").requires(Msg::isOp).then(argument("count", IntegerArgumentType.integer(1, 16))
                .executes(c -> result(c, Events.addBots(IntegerArgumentType.getInteger(c, "count"), BotDifficulty.NORMAL), "Bots added."))
                .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties)).executes(c -> {
                    BotDifficulty bd = BotDifficulty.parse(Cmd.str(c, "difficulty"));
                    if (bd == null) { Msg.bad(c.getSource(), "easy, normal, hard or insane"); return 0; }
                    return result(c, Events.addBots(IntegerArgumentType.getInteger(c, "count"), bd), "Bots added.");
                }))))
        );

        // ---- admin: /smp
        d.register(literal("smp").requires(Msg::isOp)
            .then(literal("ban").then(argument("item", IdentifierArgumentType.identifier())
                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestIdentifiers(Registries.ITEM.getIds(), b)).executes(c -> {
                    Identifier id = IdentifierArgumentType.getIdentifier(c, "item");
                    if (!Registries.ITEM.containsId(id)) { Msg.bad(c.getSource(), "Unknown item " + id); return 0; }
                    Data.I.bannedItems.add(id.toString()); Msg.good(c.getSource(), "Banned " + id); return 1; })))
            .then(literal("unban").then(argument("item", IdentifierArgumentType.identifier())
                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(Data.I.bannedItems, b)).executes(c -> {
                    Identifier id = IdentifierArgumentType.getIdentifier(c, "item");
                    Msg.ok(c.getSource(), Data.I.bannedItems.remove(id.toString()) ? "Unbanned " + id : id + " was not banned"); return 1; })))
            .then(literal("bans").executes(c -> { Msg.ok(c.getSource(), Data.I.bannedItems.isEmpty() ? "No banned items." : "Banned: " + String.join(", ", Data.I.bannedItems)); return 1; }))
            .then(literal("enchantlimit").then(argument("enchant", IdentifierArgumentType.identifier())
                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestIdentifiers(c.getSource().getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getIds(), b))
                .then(argument("max", IntegerArgumentType.integer(0, 255)).executes(c -> {
                    Identifier id = IdentifierArgumentType.getIdentifier(c, "enchant");
                    int max = IntegerArgumentType.getInteger(c, "max");
                    if (!c.getSource().getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).containsId(id)) { Msg.bad(c.getSource(), "Unknown enchantment"); return 0; }
                    Data.I.enchantLimits.put(id.toString(), max);
                    Msg.good(c.getSource(), id + " is now limited to level " + max + (max == 0 ? " (removed)" : "")); return 1; }))))
            .then(literal("enchantclear").then(argument("enchant", IdentifierArgumentType.identifier())
                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(Data.I.enchantLimits.keySet(), b)).executes(c -> {
                    Data.I.enchantLimits.remove(IdentifierArgumentType.getIdentifier(c, "enchant").toString()); Msg.ok(c.getSource(), "Limit removed."); return 1; })))
            .then(literal("config")
                .executes(c -> { Msg.ok(c.getSource(), Config.gson().toJson(Config.I).replace("\n", " ")); return 1; })
                .then(argument("key", StringArgumentType.word()).suggests(Cmd.suggest(SmpCommands::configKeys))
                    .then(argument("value", StringArgumentType.word()).executes(SmpCommands::config))))
            .then(literal("structure")
                .then(literal("list").executes(c -> { Msg.ok(c.getSource(), "Structures: " + String.join(", ", Schematic.available()) + ". Add your own .nbt files to config/fracture-smp/structures/"); return 1; }))
                .then(literal("place").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(Schematic::available)).executes(SmpCommands::place))))
            .then(literal("reload").executes(c -> { Config.load(); Msg.good(c.getSource(), "Reloaded fracture-smp.json"); return 1; }))
            .then(literal("save").executes(c -> { Data.save(); Config.save(); Msg.good(c.getSource(), "Saved."); return 1; }))
        );
    }

    static int result(CommandContext<ServerCommandSource> c, String err) { return result(c, err, null); }
    static int result(CommandContext<ServerCommandSource> c, String err, String ok) {
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        if (ok != null) Msg.good(c.getSource(), ok);
        return 1;
    }

    static int sethome(CommandContext<ServerCommandSource> c, String name) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        if (!Config.I.homesEnabled) { Msg.bad(c.getSource(), "Homes are turned off."); return 0; }
        name = name.toLowerCase();
        if (!name.matches("[a-z0-9_]{1,16}")) { Msg.bad(c.getSource(), "Home names: 1-16 letters, numbers or _"); return 0; }
        var homes = Data.I.homes(p.getUuid());
        if (!homes.containsKey(name) && homes.size() >= Config.I.maxHomes && !Msg.isOp(p)) { Msg.bad(c.getSource(), "You have the max " + Config.I.maxHomes + " homes. /delhome one first."); return 0; }
        homes.put(name, Data.Loc.of(p));
        Msg.good(c.getSource(), "Home '" + name + "' set at " + p.getBlockPos().toShortString());
        return 1;
    }

    static int home(CommandContext<ServerCommandSource> c, String name) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        if (!Config.I.homesEnabled) { Msg.bad(c.getSource(), "Homes are turned off."); return 0; }
        Data.Loc to = Data.I.homes(p.getUuid()).get(name.toLowerCase());
        if (to == null) {
            var h = Data.I.homes(p.getUuid());
            if (h.size() == 1 && name.equals("home")) to = h.values().iterator().next();
            else { Msg.bad(c.getSource(), "No home called " + name + (h.isEmpty() ? ". /sethome first!" : ". Yours: " + String.join(", ", h.keySet()))); return 0; }
        }
        return result(c, Teleports.go(p, to, "home " + name));
    }

    static int stats(CommandContext<ServerCommandSource> c, ServerPlayerEntity p) {
        Data.Stats s = Data.I.stats(p.getUuid(), p.getName().getString());
        double kd = s.deaths == 0 ? s.kills : s.kills / (double) s.deaths;
        Msg.ok(c.getSource(), p.getName().getString() + " — kills " + s.kills + ", deaths " + s.deaths + String.format(" (K/D %.2f)", kd)
            + ", bot kills " + s.botKills + ", orbital strikes " + s.strikes + ", events won " + s.eventsWon + ", bots summoned " + s.botsSummoned);
        return 1;
    }

    static int board(CommandContext<ServerCommandSource> c, String which) {
        java.util.function.ToIntFunction<Data.Stats> f = switch (which.toLowerCase()) {
            case "botkills" -> s -> s.botKills;
            case "deaths" -> s -> s.deaths;
            case "strikes" -> s -> s.strikes;
            case "events" -> s -> s.eventsWon;
            default -> s -> s.kills;
        };
        List<Data.Stats> top = Data.I.stats.values().stream().filter(s -> f.applyAsInt(s) > 0)
            .sorted((a, b) -> Integer.compare(f.applyAsInt(b), f.applyAsInt(a))).limit(10).toList();
        c.getSource().sendFeedback(() -> Msg.info("♛ Top " + which), false);
        if (top.isEmpty()) c.getSource().sendFeedback(() -> Text.literal("  Nobody yet!").formatted(Formatting.GRAY), false);
        int i = 1;
        for (Data.Stats s : top) {
            int rank = i++;
            Formatting col = rank == 1 ? Formatting.GOLD : rank == 2 ? Formatting.WHITE : rank == 3 ? Formatting.RED : Formatting.GRAY;
            c.getSource().sendFeedback(() -> Text.literal("  #" + rank + " ").formatted(col).append(Text.literal(s.name + " — " + f.applyAsInt(s)).formatted(Formatting.GRAY)), false);
        }
        return top.size();
    }

    static int ev(CommandContext<ServerCommandSource> c, Events.Type t, int r) throws CommandSyntaxException {
        return result(c, Events.create(c.getSource().getWorld(), c.getSource().getPosition(), c.getSource().getPlayer(), t, r), "Event lobby opened. Players: /event join. Then /event start.");
    }

    static int config(CommandContext<ServerCommandSource> c) {
        String key = Cmd.str(c, "key"), v = Cmd.str(c, "value");
        try {
            Field f = Config.class.getField(key);
            Class<?> ty = f.getType();
            if (ty == boolean.class) f.setBoolean(Config.I, v.equalsIgnoreCase("true") || v.equalsIgnoreCase("on"));
            else if (ty == int.class) f.setInt(Config.I, Integer.parseInt(v));
            else if (ty == String.class) f.set(Config.I, v);
            else { Msg.bad(c.getSource(), "Can't set that here."); return 0; }
            Config.save();
            Msg.good(c.getSource(), key + " = " + f.get(Config.I));
            return 1;
        } catch (NoSuchFieldException e) { Msg.bad(c.getSource(), "Unknown setting. Try: " + String.join(", ", configKeys())); }
        catch (NumberFormatException e) { Msg.bad(c.getSource(), "That needs a number."); }
        catch (Exception e) { Msg.bad(c.getSource(), "Could not set it: " + e.getMessage()); }
        return 0;
    }

    static int place(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayer();
        Schematic s = Schematic.load(Cmd.str(c, "name"));
        if (s == null) { Msg.bad(c.getSource(), "No structure called that."); return 0; }
        var src = c.getSource();
        var look = p == null ? new net.minecraft.util.math.Vec3d(0, 0, 0) : p.getRotationVec(1f);
        BlockPos origin = BlockPos.ofFloored(src.getPosition().x + look.x * 8, src.getPosition().y, src.getPosition().z + look.z * 8);
        src.getWorld().getChunk(origin.getX() >> 4, origin.getZ() >> 4);
        if (p == null) origin = src.getWorld().getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, origin);
        for (var e : s.blocks.entrySet()) src.getWorld().setBlockState(origin.add(e.getKey()), e.getValue(), Block.NOTIFY_ALL);
        for (BlockPos rel : s.lootChests) OutpostLoot.fill(src.getWorld(), origin.add(rel));
        Msg.good(c.getSource(), "Placed " + s.name + " (" + s.blocks.size() + " blocks) at " + origin.toShortString());
        return 1;
    }

    static int help(CommandContext<ServerCommandSource> c) {
        String[] lines = {
            "Press M (or /menu) to open the control menu.",
            "/bot summon <name> [easy|normal|hard|insane] · squad · duel · build · follow · guard · attack · set · say",
            "/orbital link [cannon] · set <key> <value> — then cast the rod at your target",
            "/home /sethome /homes /spawn /back /tpa /tpaccept /stats /leaderboard",
            "/event join · ops: /event ffa|koth|bossrush, /event start, /smp ..."};
        for (String l : lines) c.getSource().sendFeedback(() -> Msg.info(l), false);
        return 1;
    }
}
