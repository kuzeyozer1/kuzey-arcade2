package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.smp.*;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.*;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Kits, coins, shop, daily, quests, bounties, modes, powers, trust, manhunt, cosmetics and settings. */
public final class PlayCommands {
    private PlayCommands() {}

    static Collection<String> kitIds() { List<String> l = new ArrayList<>(); for (Kits.Kit k : Kits.KITS) l.add(k.id); return l; }
    static Collection<String> modeIds() { List<String> l = new ArrayList<>(); for (Modes.Mode m : Modes.Mode.values()) l.add(m.name().toLowerCase()); return l; }
    static Collection<String> shopIds() { List<String> l = new ArrayList<>(); for (Economy.ShopItem s : Economy.SHOP) l.add(s.id()); for (Economy.Cosmetic c : Economy.COSMETICS) l.add(c.id()); return l; }
    static Collection<String> cosmeticIds() { List<String> l = new ArrayList<>(); for (Economy.Cosmetic c : Economy.COSMETICS) l.add(c.id()); l.addAll(List.of("none_trail", "none_kill", "none_title", "none_chat")); return l; }
    static Collection<String> elementIds() { List<String> l = new ArrayList<>(); for (Powers.Power p : Powers.ELEMENTS) l.add(p.id()); return l; }
    static Collection<String> gemIds() { List<String> l = new ArrayList<>(); for (Powers.Power p : Powers.GEMS) l.add(p.id()); return l; }
    static final List<String> SETTINGS = List.of("toasts", "trail", "killEffect", "bountyAlerts", "privateProfile");

    static int res(CommandContext<ServerCommandSource> c, String err, String ok) {
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        if (ok != null) Msg.good(c.getSource(), ok);
        return 1;
    }

    static ServerPlayerEntity me(CommandContext<ServerCommandSource> c) throws CommandSyntaxException { return c.getSource().getPlayerOrThrow(); }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        // ---------------- kits
        d.register(literal("kit")
            .executes(c -> { MenuService.send(me(c), "kits", true); return 1; })
            .then(literal("browse").then(argument("group", StringArgumentType.word()).executes(c -> browse(c, 0))
                .then(argument("page", IntegerArgumentType.integer(0, 1000)).executes(c -> browse(c, IntegerArgumentType.getInteger(c, "page"))))))
            .then(literal("list").executes(c -> {
                StringBuilder b = new StringBuilder("Kits: ");
                for (Kits.Kit k : Kits.KITS) b.append(k.id).append(k.locked ? " (locked)" : "").append(", ");
                Msg.ok(c.getSource(), b.substring(0, b.length() - 2));
                return 1;
            }))
            .then(literal("create").requires(Msg::isOp).then(argument("name", StringArgumentType.word())
                .executes(c -> res(c, Kits.create(me(c), Cmd.str(c, "name"), 10), "Kit saved from your inventory (10 min cooldown)."))
                .then(argument("cooldownMinutes", IntegerArgumentType.integer(-1, 100000))
                    .executes(c -> res(c, Kits.create(me(c), Cmd.str(c, "name"), IntegerArgumentType.getInteger(c, "cooldownMinutes")), "Kit saved from your inventory.")))))
            .then(literal("delete").requires(Msg::isOp).then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds)).executes(c -> {
                Kits.Kit k = Kits.get(Cmd.str(c, "kit"));
                if (k == null) return res(c, "No such kit.", null);
                Kits.KITS.remove(k); Kits.save();
                return res(c, null, "Deleted kit " + k.name + ".");
            })))
            .then(literal("lock").requires(Msg::isOp).then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds)).executes(c -> lock(c, true))))
            .then(literal("unlock").requires(Msg::isOp).then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds)).executes(c -> lock(c, false))))
            .then(literal("cooldown").requires(Msg::isOp).then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds))
                .then(argument("minutes", IntegerArgumentType.integer(-1, 100000)).executes(c -> {
                    Kits.Kit k = Kits.get(Cmd.str(c, "kit"));
                    if (k == null) return res(c, "No such kit.", null);
                    k.cooldownMinutes = IntegerArgumentType.getInteger(c, "minutes"); Kits.save();
                    return res(c, null, k.name + " cooldown: " + (k.cooldownMinutes < 0 ? "once" : k.cooldownMinutes + " min"));
                }))))
            .then(literal("give").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds)).executes(c -> {
                Kits.Kit k = Kits.get(Cmd.str(c, "kit"));
                if (k == null) return res(c, "No such kit.", null);
                Kits.giveKit(EntityArgumentType.getPlayer(c, "player"), k);
                return res(c, null, "Gave kit " + k.name + ".");
            }))))
            .then(literal("reset").requires(Msg::isOp).executes(c -> { Kits.KITS.clear(); Kits.save(); try { java.nio.file.Files.deleteIfExists(java.nio.file.Path.of("config/fracture-smp/kits.json")); } catch (Exception ignored) {} Kits.load(c.getSource().getServer()); return res(c, null, "Kits reset to the built-in list."); }))
            .then(argument("kit", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::kitIds)).executes(c -> res(c, Kits.claim(me(c), Cmd.str(c, "kit")), null))));

        // ---------------- coins
        d.register(literal("coins")
            .executes(c -> res(c, null, "You have " + Data.I.profile(me(c)).coins + " " + Economy.COIN))
            .then(literal("give").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("amount", LongArgumentType.longArg(1)).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                Economy.add(t, LongArgumentType.getLong(c, "amount"), "from an operator");
                return res(c, null, "Done.");
            }))))
            .then(literal("take").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("amount", LongArgumentType.longArg(1)).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                Economy.add(t, -LongArgumentType.getLong(c, "amount"), "taken by an operator");
                return res(c, null, "Done.");
            }))))
            .then(argument("player", EntityArgumentType.player()).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                return res(c, null, t.getName().getString() + " has " + Data.I.profile(t).coins + " " + Economy.COIN);
            })));
        d.register(literal("pay").then(argument("player", EntityArgumentType.player()).then(argument("amount", LongArgumentType.longArg(1)).executes(c -> {
            ServerPlayerEntity p = me(c), t = EntityArgumentType.getPlayer(c, "player");
            long n = LongArgumentType.getLong(c, "amount");
            if (p == t) return res(c, "You can't pay yourself.", null);
            if (!Economy.spend(p, n)) return res(c, "You don't have " + n + " " + Economy.COIN + ".", null);
            Data.I.profile(t).coins += n;
            Msg.toast(t, "◆ +" + n + " coins", "From " + p.getName().getString(), "minecraft:gold_nugget");
            return res(c, null, "Paid " + n + " " + Economy.COIN + " to " + t.getName().getString() + ".");
        }))));
        d.register(literal("shop").executes(c -> { MenuService.send(me(c), "shop", true); return 1; })
            .then(literal("buy").then(argument("item", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::shopIds)).executes(c -> res(c, Economy.buy(me(c), Cmd.str(c, "item")), null)))));
        d.register(literal("daily").executes(c -> res(c, Economy.claimDaily(me(c)), null)));
        d.register(literal("quests").executes(c -> { MenuService.send(me(c), "quests", true); return 1; }));

        // ---------------- bounties
        d.register(literal("bounty")
            .executes(c -> { MenuService.send(me(c), "bounties", true); return 1; })
            .then(argument("player", EntityArgumentType.player()).then(argument("amount", LongArgumentType.longArg(50)).executes(c ->
                res(c, Economy.placeBounty(me(c), EntityArgumentType.getPlayer(c, "player"), LongArgumentType.getLong(c, "amount")), "Bounty placed.")))));

        // ---------------- modes
        d.register(literal("mode")
            .executes(c -> { MenuService.send(me(c), "modes", true); return 1; })
            .then(literal("list").executes(c -> {
                StringBuilder b = new StringBuilder("Modes: ");
                for (Modes.Mode m : Modes.Mode.values()) b.append(m.title).append(Modes.on(m) ? " [ON]" : "").append(", ");
                Msg.ok(c.getSource(), b.substring(0, b.length() - 2));
                return 1;
            }))
            .then(literal("on").requires(Msg::isOp).then(argument("mode", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::modeIds)).executes(c -> modeToggle(c, true))))
            .then(literal("off").requires(Msg::isOp).then(argument("mode", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::modeIds)).executes(c -> modeToggle(c, false)))));

        d.register(literal("hearts").executes(c -> res(c, null, "You have " + Data.I.profile(me(c)).hearts + " hearts."))
            .then(literal("set").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("hearts", IntegerArgumentType.integer(1, 100)).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                Data.I.profile(t).hearts = IntegerArgumentType.getInteger(c, "hearts");
                Modes.applyHealth(t);
                return res(c, null, "Set.");
            })))));
        d.register(literal("lives").executes(c -> res(c, null, "You have " + Data.I.profile(me(c)).lives + " lives."))
            .then(literal("set").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("lives", IntegerArgumentType.integer(0, 10)).executes(c -> {
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                Data.I.profile(t).lives = IntegerArgumentType.getInteger(c, "lives");
                Modes.setup(t);
                return res(c, null, "Set.");
            })))));
        d.register(literal("withdraw").executes(c -> res(c, Modes.withdraw(me(c), 1), "Withdrew 1 heart."))
            .then(argument("hearts", IntegerArgumentType.integer(1, 50)).executes(c -> res(c, Modes.withdraw(me(c), IntegerArgumentType.getInteger(c, "hearts")), "Withdrew hearts."))));
        d.register(literal("revive").then(argument("player", EntityArgumentType.player()).executes(c -> {
            ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
            ServerPlayerEntity by = c.getSource().getPlayer();
            return res(c, by == null ? reviveFree(t) : Modes.reviveCmd(by, t, Msg.isOp(by) && by.isCreative()), null);
        })));

        // ---------------- powers
        d.register(literal("ability")
            .then(argument("slot", IntegerArgumentType.integer(1, 2)).executes(c -> { Powers.use(me(c), IntegerArgumentType.getInteger(c, "slot")); return 1; })));
        d.register(literal("power").then(argument("source", StringArgumentType.word()).suggests(Cmd.suggest(() -> List.of("gem", "element", "glitch"))).executes(c -> {
            Data.I.profile(me(c)).powerSource = Cmd.str(c, "source");
            return res(c, null, "R and V now use your " + Cmd.str(c, "source") + " power.");
        })));
        d.register(literal("element").then(argument("element", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::elementIds)).executes(c -> {
            String e = Cmd.str(c, "element").toLowerCase();
            Powers.Power pw = Powers.find(Powers.ELEMENTS, e);
            if (pw == null) return res(c, "Elements: fire, water, earth, air, lightning, ice", null);
            Profile pr = Data.I.profile(me(c));
            pr.element = e;
            pr.powerSource = "element";
            return res(c, null, "You are now " + pw.name() + ". R: " + pw.r().name() + ", V: " + pw.v().name());
        })));
        d.register(literal("gem")
            .then(literal("give").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("gem", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::gemIds)).executes(c -> {
                Powers.Power pw = Powers.find(Powers.GEMS, Cmd.str(c, "gem"));
                if (pw == null) return res(c, "Unknown gem.", null);
                ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
                Economy.give(t, new net.minecraft.item.ItemStack(Powers.gemItem(pw.id())));
                Data.I.profile(t).gem = pw.id();
                return res(c, null, "Gave " + pw.name() + ".");
            }))))
            .then(literal("energy").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("energy", IntegerArgumentType.integer(0, 5)).executes(c -> {
                Data.I.profile(EntityArgumentType.getPlayer(c, "player")).gemEnergy = IntegerArgumentType.getInteger(c, "energy");
                return res(c, null, "Set.");
            })))));
        d.register(literal("glitch").then(literal("reroll").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> {
            Powers.rollGlitch(EntityArgumentType.getPlayer(c, "player"), true);
            return res(c, null, "Re-rolled.");
        }))));

        // ---------------- trust & manhunt
        d.register(literal("trust").then(argument("player", EntityArgumentType.player()).executes(c -> res(c, Modes.trust(me(c), EntityArgumentType.getPlayer(c, "player"), true), "You trust them now."))));
        d.register(literal("untrust").then(argument("player", EntityArgumentType.player()).executes(c -> res(c, Modes.trust(me(c), EntityArgumentType.getPlayer(c, "player"), false), "Trust removed."))));
        d.register(literal("manhunt")
            .then(literal("runner").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> res(c, Modes.manhunt(EntityArgumentType.getPlayer(c, "player"), true), "Runner added."))))
            .then(literal("remove").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).executes(c -> res(c, Modes.manhunt(EntityArgumentType.getPlayer(c, "player"), false), "Runner removed."))))
            .then(literal("bots").then(argument("count", IntegerArgumentType.integer(1, 8)).executes(c -> res(c, Modes.hunterBots(me(c), IntegerArgumentType.getInteger(c, "count"), BotDifficulty.NORMAL), "Hunter bots are coming. Run!"))
                .then(argument("difficulty", StringArgumentType.word()).suggests(Cmd.suggest(BotCommands::difficulties)).executes(c -> {
                    BotDifficulty bd = BotDifficulty.parse(Cmd.str(c, "difficulty"));
                    return res(c, Modes.hunterBots(me(c), IntegerArgumentType.getInteger(c, "count"), bd == null ? BotDifficulty.NORMAL : bd), "Hunter bots are coming. Run!");
                })))));

        // ---------------- cosmetics, settings, profile
        d.register(literal("cosmetic").executes(c -> { MenuService.send(me(c), "cosmetics", true); return 1; })
            .then(argument("id", StringArgumentType.word()).suggests(Cmd.suggest(PlayCommands::cosmeticIds)).executes(c -> res(c, Economy.equip(me(c), Cmd.str(c, "id")), "Equipped."))));
        d.register(literal("setting").then(argument("key", StringArgumentType.word()).suggests(Cmd.suggest(() -> SETTINGS))
            .then(argument("value", StringArgumentType.word()).suggests(Cmd.suggest(() -> List.of("on", "off"))).executes(c -> {
                String k = Cmd.str(c, "key");
                if (!SETTINGS.contains(k)) return res(c, "Settings: " + String.join(", ", SETTINGS), null);
                Data.I.profile(me(c)).settings.put(k, Cmd.str(c, "value").equalsIgnoreCase("on") || Cmd.str(c, "value").equalsIgnoreCase("true"));
                return 1;
            }))));
        d.register(literal("profile").executes(c -> { MenuService.send(me(c), "profiles", true); return 1; }));
    }

    static String reviveFree(ServerPlayerEntity t) {
        if (!Data.I.profile(t).eliminated) return t.getName().getString() + " isn't out.";
        Modes.revive(t, null);
        return null;
    }

    static int lock(CommandContext<ServerCommandSource> c, boolean lock) {
        Kits.Kit k = Kits.get(Cmd.str(c, "kit"));
        if (k == null) return res(c, "No such kit.", null);
        k.locked = lock; Kits.save();
        return res(c, null, k.name + (lock ? " locked." : " unlocked."));
    }

    static int modeToggle(CommandContext<ServerCommandSource> c, boolean on) {
        Modes.Mode m = Modes.Mode.parse(Cmd.str(c, "mode"));
        if (m == null) return res(c, "Unknown mode. Try /mode list", null);
        return res(c, Modes.toggle(c.getSource().getServer(), m, on), m.title + (on ? " is ON." : " is OFF."));
    }

    static int browse(CommandContext<ServerCommandSource> c, int page) throws CommandSyntaxException {
        var g = fun.kuzeyarcade.fracture.smp.UnstableKits.Cat.parse(Cmd.str(c, "group"));
        if (g == null) return res(c, "Groups: law, cindercrest, mafia, prison, pvp, other", null);
        fun.kuzeyarcade.fracture.smp.UnstableKits.browse(me(c), g, page);
        return 1;
    }
}
