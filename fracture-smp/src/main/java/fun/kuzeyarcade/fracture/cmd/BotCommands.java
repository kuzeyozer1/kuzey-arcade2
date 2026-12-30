package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.*;
import fun.kuzeyarcade.fracture.smp.Duels;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.stream.Collectors;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Everything under /bot. */
public final class BotCommands {
    private BotCommands() {}

    static Collection<String> botNames() { return BotManager.all().stream().map(b -> b.botName).collect(Collectors.toList()); }
    static Collection<String> difficulties() { return Arrays.stream(BotDifficulty.values()).map(d -> d.name().toLowerCase()).toList(); }
    static Collection<String> modes() { return List.of("fight", "follow", "guard", "idle", "freeze"); }
    static Collection<String> teams() { List<String> t = new ArrayList<>(BotEntity.TEAM_COLORS.keySet()); t.add("none"); return t; }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        var name = argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames));
        d.register(literal("bot")
            .then(literal("summon").then(argument("name", StringArgumentType.word())
                .executes(c -> summon(c, "normal"))
                .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties))
                    .executes(c -> summon(c, Cmd.str(c, "difficulty")))
                    .then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::kitIds))
                        .executes(c -> summon(c, Cmd.str(c, "difficulty"), Cmd.str(c, "kit")))))))
            .then(literal("squad").then(argument("count", IntegerArgumentType.integer(1, 20))
                .executes(c -> squad(c, "normal", "Bot"))
                .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties))
                    .executes(c -> squad(c, Cmd.str(c, "difficulty"), "Bot"))
                    .then(argument("prefix", StringArgumentType.word()).executes(c -> squad(c, Cmd.str(c, "difficulty"), Cmd.str(c, "prefix")))
                        .then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::kitIds))
                            .executes(c -> squad(c, Cmd.str(c, "difficulty"), Cmd.str(c, "prefix"), Cmd.str(c, "kit"))))))))
            .then(literal("remove").then(name.executes(BotCommands::remove)))
            .then(literal("battle").requires(Msg::isOp)
                .then(literal("stop").executes(c -> { int n = Battles.stop(c.getSource().getServer()); Msg.ok(c.getSource(), n > 0 ? "Battle over, " + n + " bots removed." : "No battle is going on."); return n; }))
                .then(argument("perSide", IntegerArgumentType.integer(1, 100))
                    .executes(c -> battle(c, "mixed", "mixed", "normal"))
                    .then(argument("red", StringArgumentType.word()).suggests(Cmd.suggest(() -> Battles.CLASSES))
                        .executes(c -> battle(c, Cmd.str(c, "red"), Cmd.str(c, "red"), "normal"))
                        .then(argument("blue", StringArgumentType.word()).suggests(Cmd.suggest(() -> Battles.CLASSES))
                            .executes(c -> battle(c, Cmd.str(c, "red"), Cmd.str(c, "blue"), "normal"))
                            .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties))
                                .executes(c -> battle(c, Cmd.str(c, "red"), Cmd.str(c, "blue"), Cmd.str(c, "difficulty"))))))))
            .then(literal("removeall").requires(Msg::isOp).executes(c -> { int n = BotManager.removeAll(); Msg.good(c.getSource(), "Removed " + n + " bots."); return n; }))
            .then(literal("list").executes(BotCommands::list))
            .then(literal("info").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(BotCommands::info)))
            .then(literal("set").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames))
                .then(setter("difficulty", BotCommands::difficulties))
                .then(setter("weapon", () -> BotManager.WEAPONS))
                .then(setter("armor", () -> BotManager.ARMORS))
                .then(setter("skin", () -> BotManager.SKINS))
                .then(setter("team", BotCommands::teams))
                .then(setter("mode", BotCommands::modes))
                .then(setter("kit", BotCommands::kitIds))
                .then(setter("style", fun.kuzeyarcade.fracture.bot.BotStyle::ids))))
            .then(literal("styles").executes(BotCommands::styles))
            .then(literal("debug").requires(Msg::isOp).then(argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                fun.kuzeyarcade.fracture.bot.BotTactics.debug = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on");
                Msg.good(c.getSource(), "Bot playstyle log " + (fun.kuzeyarcade.fracture.bot.BotTactics.debug ? "on (see the server log)" : "off"));
                return 1;
            })))
            .then(literal("follow").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames))
                .executes(c -> follow(c, null))
                .then(argument("player", EntityArgumentType.player()).executes(c -> follow(c, EntityArgumentType.getPlayer(c, "player"))))))
            .then(literal("guard").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(BotCommands::guard)))
            .then(literal("attack").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames))
                .then(argument("target", EntityArgumentType.entity()).executes(BotCommands::attack))))
            .then(literal("say").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames))
                .then(argument("message", StringArgumentType.greedyString()).executes(BotCommands::say))))
            .then(literal("freeze").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(c -> mode(c, BotMode.FREEZE))))
            .then(literal("unfreeze").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(c -> mode(c, BotMode.FIGHT))))
            .then(literal("tp").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(BotCommands::tpHere)))
            .then(literal("tpto").then(argument("name", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::botNames)).executes(BotCommands::tpTo)))
            .then(literal("duel")
                .executes(c -> duel(c, "normal", null))
                .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties))
                    .executes(c -> duel(c, Cmd.str(c, "difficulty"), null))
                    .then(argument("weapon", StringArgumentType.word()).suggests(Cmd.suggest(() -> BotManager.WEAPONS))
                        .executes(c -> duel(c, Cmd.str(c, "difficulty"), Cmd.str(c, "weapon"))))))
            .then(literal("build")
                .then(literal("stop").executes(c -> { int n = BuildTask.stopAll(); Msg.ok(c.getSource(), "Stopped " + n + " builds."); return 1; }))
                .then(argument("schematic", StringArgumentType.word()).suggests(Cmd.suggest(Schematic::available))
                    .executes(c -> build(c, 3))
                    .then(argument("bots", IntegerArgumentType.integer(1, 12)).executes(c -> build(c, IntegerArgumentType.getInteger(c, "bots"))))))
            .then(literal("team")
                .then(literal("join").then(argument("team", StringArgumentType.word()).suggests(Cmd.suggest(() -> BotEntity.TEAM_COLORS.keySet())).executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                    String t = Cmd.str(c, "team").toLowerCase();
                    if (!BotEntity.TEAM_COLORS.containsKey(t)) { Msg.bad(c.getSource(), "Teams: " + String.join(", ", BotEntity.TEAM_COLORS.keySet())); return 0; }
                    BotManager.setPlayerTeam(p.getUuid(), t);
                    Msg.good(c.getSource(), "You joined team " + t + ". Bots on that team won't attack you.");
                    return 1;
                })))
                .then(literal("leave").executes(c -> { BotManager.setPlayerTeam(c.getSource().getPlayerOrThrow().getUuid(), ""); Msg.ok(c.getSource(), "You left your team."); return 1; })))
        );
    }

    static com.mojang.brigadier.builder.LiteralArgumentBuilder<ServerCommandSource> setter(String key, java.util.function.Supplier<Collection<String>> values) {
        return literal(key).then(argument("value", StringArgumentType.word()).suggests(Cmd.suggest(values)).executes(c -> set(c, key, Cmd.str(c, "value"))));
    }

    /** The bot, if this source may control it (owner or op). */
    static BotEntity mine(CommandContext<ServerCommandSource> c) {
        String n = Cmd.str(c, "name");
        BotEntity b = BotManager.get(n);
        if (b == null) { Msg.bad(c.getSource(), "No bot called " + n); return null; }
        ServerPlayerEntity p = c.getSource().getPlayer();
        if (!Msg.isOp(c.getSource()) && (p == null || !p.getUuid().equals(b.owner))) { Msg.bad(c.getSource(), "That's not your bot."); return null; }
        return b;
    }

    static Vec3d inFront(ServerCommandSource src, double dist) {
        Entity e = src.getEntity();
        if (e == null) return src.getPosition();
        Vec3d look = e.getRotationVec(1f);
        return e.getEntityPos().add(look.x * dist, 0, look.z * dist);
    }

    static Collection<String> kitIds() { List<String> l = new ArrayList<>(fun.kuzeyarcade.fracture.smp.Kits.allIds()); l.add(0, "none"); return l; }

    static int battle(CommandContext<ServerCommandSource> c, String red, String blue, String diff) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        red = red.toLowerCase(); blue = blue.toLowerCase();
        if (!Battles.CLASSES.contains(red) || !Battles.CLASSES.contains(blue)) { Msg.bad(c.getSource(), "Armies: " + String.join(", ", Battles.CLASSES)); return 0; }
        BotDifficulty d = BotDifficulty.parse(diff);
        if (d == null) { Msg.bad(c.getSource(), "Difficulty: easy, normal, hard or insane"); return 0; }
        int n = IntegerArgumentType.getInteger(c, "perSide");
        if (n > fun.kuzeyarcade.fracture.Config.I.battleMaxPerSide) Msg.ok(c.getSource(), "The most per side is " + fun.kuzeyarcade.fracture.Config.I.battleMaxPerSide + " (battleMaxPerSide in the config).");
        Msg.ok(c.getSource(), Battles.start(p, n, red, blue, d));
        return 1;
    }

    static int summon(CommandContext<ServerCommandSource> c, String diff) { return summon(c, diff, ""); }
    static int squad(CommandContext<ServerCommandSource> c, String diff, String prefix) { return squad(c, diff, prefix, ""); }

    static boolean kitOk(ServerCommandSource src, String kit) {
        if (kit.isEmpty() || kit.equals("none") || fun.kuzeyarcade.fracture.smp.Kits.get(kit) != null) return true;
        Msg.bad(src, "No kit called " + kit + ". Try /kit list");
        return false;
    }

    static void putKit(BotEntity b, String kit) {
        b.kit = kit.equals("none") ? "" : kit.toLowerCase();
        b.equipGear();
    }

    static int summon(CommandContext<ServerCommandSource> c, String diff, String kit) {
        if (!kitOk(c.getSource(), kit)) return 0;
        BotDifficulty d = BotDifficulty.parse(diff);
        if (d == null) { Msg.bad(c.getSource(), "Difficulty: easy, normal, hard or insane"); return 0; }
        ServerCommandSource src = c.getSource();
        try {
            float yaw = src.getEntity() == null ? 0 : src.getEntity().getYaw() + 180;
            BotEntity b = BotManager.summon(src.getWorld(), inFront(src, 3), yaw, Cmd.str(c, "name"), d, src.getPlayer());
            if (!kit.isEmpty()) putKit(b, kit);
            Msg.good(src, "Summoned " + b.botName + " (" + d.name().toLowerCase() + ")");
            if (src.getPlayer() != null) Msg.toast(src.getPlayer(), "⚙ Bot summoned", b.botName + " · " + d.name().toLowerCase(), "fracture-smp:bot_spawn_egg");
            return 1;
        } catch (IllegalArgumentException e) { Msg.bad(src, e.getMessage()); return 0; }
    }

    static int squad(CommandContext<ServerCommandSource> c, String diff, String prefix, String kit) {
        if (!kitOk(c.getSource(), kit)) return 0;
        BotDifficulty d = BotDifficulty.parse(diff);
        if (d == null) { Msg.bad(c.getSource(), "Difficulty: easy, normal, hard or insane"); return 0; }
        int n = IntegerArgumentType.getInteger(c, "count"), made = 0;
        ServerCommandSource src = c.getSource();
        Vec3d at = inFront(src, 4);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            try {
                BotEntity b = BotManager.summon(src.getWorld(), at.add(Math.cos(a) * 2.5, 0, Math.sin(a) * 2.5), 0, BotManager.uniqueName(prefix), d, src.getPlayer());
                if (!kit.isEmpty()) putKit(b, kit);
                made++;
            } catch (IllegalArgumentException e) { Msg.bad(src, e.getMessage()); break; }
        }
        if (made > 0) Msg.good(src, "Summoned a squad of " + made + " " + d.name().toLowerCase() + " bots.");
        return made;
    }

    static int remove(CommandContext<ServerCommandSource> c) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        BotManager.remove(b.botName);
        Msg.ok(c.getSource(), "Removed " + b.botName + ".");
        return 1;
    }

    static int list(CommandContext<ServerCommandSource> c) {
        Collection<BotEntity> all = BotManager.all();
        if (all.isEmpty()) { Msg.ok(c.getSource(), "No bots right now. Try /bot summon <name> hard"); return 0; }
        c.getSource().sendFeedback(() -> Msg.info("Bots (" + all.size() + "):"), false);
        for (BotEntity b : all) {
            c.getSource().sendFeedback(() -> Text.literal(" • ").formatted(Formatting.DARK_GRAY)
                .append(Text.literal(b.botName).formatted(Formatting.WHITE))
                .append(Text.literal(" " + b.difficulty.name().toLowerCase() + " · " + b.mode.name().toLowerCase() + " · " + b.weapon + " · " + (int) b.getHealth() + "❤"
                    + (b.team().isEmpty() ? "" : " · team " + b.team())).formatted(Formatting.GRAY)), false);
        }
        return all.size();
    }

    static int info(CommandContext<ServerCommandSource> c) {
        BotEntity b = BotManager.get(Cmd.str(c, "name"));
        if (b == null) { Msg.bad(c.getSource(), "No bot called " + Cmd.str(c, "name")); return 0; }
        Msg.ok(c.getSource(), b.botName + ": " + b.difficulty.name().toLowerCase() + ", " + b.mode.name().toLowerCase() + ", " + b.weapon + ", " + b.armor + " armor, skin " + b.skin()
            + ", " + (int) b.getHealth() + "/" + (int) b.getMaxHealth() + "❤, gapples " + b.gapples + ", at " + b.getBlockPos().toShortString()
            + ", style " + b.style.id + " (" + b.bag().describe() + ")");
        return 1;
    }

    static int styles(CommandContext<ServerCommandSource> c) {
        Msg.ok(c.getSource(), "Bot playstyles (/bot set <bot> style <style>):");
        for (fun.kuzeyarcade.fracture.bot.BotStyle st : fun.kuzeyarcade.fracture.bot.BotStyle.values())
            Msg.ok(c.getSource(), " • " + st.id + ": " + st.about);
        return 1;
    }

    static int set(CommandContext<ServerCommandSource> c, String key, String v) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        v = v.toLowerCase();
        switch (key) {
            case "difficulty" -> { BotDifficulty d = BotDifficulty.parse(v); if (d == null) { Msg.bad(c.getSource(), "easy, normal, hard or insane"); return 0; } b.applyDifficulty(d, false); }
            case "weapon" -> { if (!BotManager.WEAPONS.contains(v)) { Msg.bad(c.getSource(), "Weapons: " + String.join(", ", BotManager.WEAPONS)); return 0; } b.kit = ""; b.weapon = v; b.equipGear(); }
            case "armor" -> { if (!BotManager.ARMORS.contains(v)) { Msg.bad(c.getSource(), "Armor: " + String.join(", ", BotManager.ARMORS)); return 0; } b.kit = ""; b.armor = v; b.equipGear(); }
            case "kit" -> { if (!kitOk(c.getSource(), v)) return 0; putKit(b, v); }
            case "style" -> {
                fun.kuzeyarcade.fracture.bot.BotStyle st = fun.kuzeyarcade.fracture.bot.BotStyle.parse(v);
                if (st == null) { Msg.bad(c.getSource(), "Styles: " + String.join(", ", fun.kuzeyarcade.fracture.bot.BotStyle.ids())); return 0; }
                b.style = st; b.equipGear();
                Msg.ok(c.getSource(), b.botName + " fights with: " + b.bag().describe());
            }
            case "skin" -> { if (!BotManager.SKINS.contains(v)) { Msg.bad(c.getSource(), "Skins: " + String.join(", ", BotManager.SKINS)); return 0; } b.setSkin(v); }
            case "team" -> { if (!v.equals("none") && !BotEntity.TEAM_COLORS.containsKey(v)) { Msg.bad(c.getSource(), "Teams: " + String.join(", ", teams())); return 0; } b.setTeam(v.equals("none") ? "" : v); }
            case "mode" -> {
                try { b.mode = BotMode.valueOf(v.toUpperCase()); } catch (Exception e) { Msg.bad(c.getSource(), "Modes: " + String.join(", ", modes())); return 0; }
                if (b.mode == BotMode.GUARD) b.guardPos = b.getBlockPos();
                if (b.mode == BotMode.FOLLOW && b.follow == null && c.getSource().getPlayer() != null) b.follow = c.getSource().getPlayer().getUuid();
                b.setTarget(null);
            }
            default -> { return 0; }
        }
        Msg.good(c.getSource(), b.botName + ": " + key + " = " + v);
        return 1;
    }

    static int follow(CommandContext<ServerCommandSource> c, ServerPlayerEntity who) throws CommandSyntaxException {
        BotEntity b = mine(c);
        if (b == null) return 0;
        if (who == null) who = c.getSource().getPlayerOrThrow();
        b.mode = BotMode.FOLLOW; b.follow = who.getUuid(); b.setTarget(null);
        Msg.good(c.getSource(), b.botName + " now follows and protects " + who.getName().getString() + ".");
        return 1;
    }

    static int guard(CommandContext<ServerCommandSource> c) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        BlockPos at = BlockPos.ofFloored(c.getSource().getPosition());
        b.mode = BotMode.GUARD; b.guardPos = at; b.setTarget(null);
        Msg.good(c.getSource(), b.botName + " is guarding " + at.toShortString() + ".");
        return 1;
    }

    static int attack(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        BotEntity b = mine(c);
        if (b == null) return 0;
        Entity t = EntityArgumentType.getEntity(c, "target");
        if (!(t instanceof net.minecraft.entity.LivingEntity le) || t == b) { Msg.bad(c.getSource(), "Pick a player or mob."); return 0; }
        b.mode = BotMode.ATTACK; b.attackTarget = t.getUuid(); b.setTarget(le);
        Msg.good(c.getSource(), b.botName + " is going after " + t.getName().getString() + "!");
        return 1;
    }

    static int say(CommandContext<ServerCommandSource> c) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        String msg = Cmd.str(c, "message");
        if (msg.length() > 200) msg = msg.substring(0, 200);
        Text line = Text.literal("<").append(b.getDisplayName()).append(Text.literal("> " + msg));
        c.getSource().getServer().getPlayerManager().broadcast(line, false);
        return 1;
    }

    static int mode(CommandContext<ServerCommandSource> c, BotMode m) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        b.mode = m; b.setTarget(null); b.getNavigation().stop();
        Msg.ok(c.getSource(), b.botName + (m == BotMode.FREEZE ? " is frozen." : " can move again."));
        return 1;
    }

    static int tpHere(CommandContext<ServerCommandSource> c) {
        BotEntity b = mine(c);
        if (b == null) return 0;
        Vec3d p = inFront(c.getSource(), 2);
        ServerWorld w = c.getSource().getWorld();
        b.teleport(w, p.x, p.y, p.z, Set.of(), b.getYaw(), 0, false);
        Msg.ok(c.getSource(), "Brought " + b.botName + " to you.");
        return 1;
    }

    static int tpTo(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        BotEntity b = BotManager.get(Cmd.str(c, "name"));
        if (b == null) { Msg.bad(c.getSource(), "No bot called " + Cmd.str(c, "name")); return 0; }
        if (!Msg.isOp(c.getSource())) { Msg.bad(c.getSource(), "Only operators can teleport to bots."); return 0; }
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        p.teleport((ServerWorld) b.getEntityWorld(), b.getX(), b.getY(), b.getZ(), Set.of(), p.getYaw(), p.getPitch(), false);
        return 1;
    }

    static int duel(CommandContext<ServerCommandSource> c, String diff, String weapon) throws CommandSyntaxException {
        BotDifficulty d = BotDifficulty.parse(diff);
        if (d == null) { Msg.bad(c.getSource(), "Difficulty: easy, normal, hard or insane"); return 0; }
        if (weapon != null && !BotManager.WEAPONS.contains(weapon.toLowerCase())) { Msg.bad(c.getSource(), "Weapons: " + String.join(", ", BotManager.WEAPONS)); return 0; }
        String err = Duels.start(c.getSource().getPlayerOrThrow(), d, weapon == null ? null : weapon.toLowerCase());
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        Msg.good(c.getSource(), "Duel vs a " + d.name().toLowerCase() + " bot. Get ready!");
        return 1;
    }

    static int build(CommandContext<ServerCommandSource> c, int count) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        String name = Cmd.str(c, "schematic");
        Schematic s = Schematic.load(name);
        if (s == null) { Msg.bad(c.getSource(), "No schematic called " + name + ". Put .nbt files in config/fracture-smp/structures/"); return 0; }
        if (s.blocks.size() > 20000 && !Msg.isOp(p)) { Msg.bad(c.getSource(), "That build is too big (op only)."); return 0; }
        // use your own idle bots first, then make builders
        List<BotEntity> crew = new ArrayList<>();
        for (BotEntity b : BotManager.all()) if (p.getUuid().equals(b.owner) && b.mode != BotMode.BUILD && crew.size() < count) crew.add(b);
        Vec3d front = inFront(c.getSource(), 3);
        while (crew.size() < count) {
            try {
                BotEntity b = BotManager.summon(p.getEntityWorld(), front, p.getYaw(), BotManager.uniqueName("Builder"), BotDifficulty.EASY, p);
                b.weapon = "none"; b.armor = "none"; b.setSkin("fracture_neon"); b.equipGear();
                crew.add(b);
            } catch (IllegalArgumentException e) { if (crew.isEmpty()) { Msg.bad(c.getSource(), e.getMessage()); return 0; } break; }
        }
        Vec3d look = p.getRotationVec(1f);
        BlockPos origin = BlockPos.ofFloored(p.getX() + look.x * 10, p.getY(), p.getZ() + look.z * 10);
        String err = BuildTask.start(p.getEntityWorld(), s, origin, crew, p);
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        Msg.good(c.getSource(), crew.size() + " bots are building " + name + " (" + s.blocks.size() + " blocks) at " + origin.toShortString());
        return 1;
    }
}
