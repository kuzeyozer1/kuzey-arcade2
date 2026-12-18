package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.smp.*;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.ChunkPos;

import java.util.*;

import static fun.kuzeyarcade.fracture.cmd.PlayCommands.me;
import static fun.kuzeyarcade.fracture.cmd.PlayCommands.res;
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Server plugin commands: /plugin, /claim, /clan, /ah, /crate, /forge, /legendary, /sit, /ec, /journal, /preset. */
public final class PluginCommands {
    private PluginCommands() {}

    static Collection<String> pluginIds() { List<String> l = new ArrayList<>(); for (Plugins.Plugin p : Plugins.Plugin.values()) l.add(p.name().toLowerCase()); return l; }
    static Collection<String> weaponIds() { List<String> l = new ArrayList<>(); for (Legendary.Weapon w : Legendary.Weapon.values()) l.add(w.id); return l; }
    static Collection<String> crateIds() { return List.of("common", "rare", "legendary"); }
    static Collection<String> clanIds() { return new ArrayList<>(Data.I.clans.keySet()); }
    static Collection<String> presetIds() { List<String> l = new ArrayList<>(); for (Modes.Preset p : Modes.PRESETS) l.add(p.id()); return l; }

    static int pluginToggle(CommandContext<ServerCommandSource> c, boolean on) {
        Plugins.Plugin p = Plugins.Plugin.parse(Cmd.str(c, "plugin"));
        if (p == null) return res(c, "Unknown plugin. Try /plugin list", null);
        return res(c, Plugins.toggle(c.getSource().getServer(), p, on), p.title + (on ? " is on." : " is off."));
    }

    static int claimHere(CommandContext<ServerCommandSource> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ChunkPos cp = me(c).getChunkPos();
        return res(c, Claims.claim(me(c), cp.x, cp.z), null);
    }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        // ---------------- plugins
        d.register(literal("plugin")
            .executes(c -> { MenuService.send(me(c), "plugins", true); return 1; })
            .then(literal("list").executes(c -> {
                StringBuilder b = new StringBuilder("Plugins: ");
                for (Plugins.Plugin p : Plugins.Plugin.values()) b.append(p.title).append(Plugins.on(p) ? " [ON]" : " [off]").append(", ");
                Msg.ok(c.getSource(), b.substring(0, b.length() - 2));
                return 1;
            }))
            .then(literal("on").requires(Msg::isOp).then(argument("plugin", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::pluginIds)).executes(c -> pluginToggle(c, true))))
            .then(literal("off").requires(Msg::isOp).then(argument("plugin", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::pluginIds)).executes(c -> pluginToggle(c, false)))));

        d.register(literal("preset").requires(Msg::isOp)
            .then(argument("preset", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::presetIds))
                .executes(c -> res(c, Modes.preset(c.getSource().getServer(), Cmd.str(c, "preset")), "Preset applied."))));

        // ---------------- land claims
        d.register(literal("claim")
            .executes(PluginCommands::claimHere)
            .then(literal("chunk").then(argument("cx", IntegerArgumentType.integer()).then(argument("cz", IntegerArgumentType.integer())
                .executes(c -> res(c, Claims.claim(me(c), IntegerArgumentType.getInteger(c, "cx"), IntegerArgumentType.getInteger(c, "cz")), null)))))
            .then(literal("show").executes(c -> { Claims.show(me(c)); return res(c, null, "Showing claim borders for 10 seconds."); }))
            .then(literal("buy").executes(c -> res(c, Claims.buy(me(c)), null)))
            .then(literal("map").executes(c -> { MenuService.send(me(c), "plugins:claims", true); return 1; }))
            .then(literal("list").executes(c -> {
                @SuppressWarnings("unchecked") List<String> mine = (List<String>) Claims.describe(me(c)).get("mine");
                return res(c, null, mine.isEmpty() ? "You don't own any land. Stand in a chunk and type /claim." : "Your land (" + mine.size() + "/" + Claims.limit(me(c)) + "): " + String.join("; ", mine));
            })));
        d.register(literal("unclaim")
            .executes(c -> { ChunkPos cp = me(c).getChunkPos(); return res(c, Claims.unclaim(me(c), cp.x, cp.z), "Chunk unclaimed."); })
            .then(literal("all").executes(c -> res(c, Claims.unclaimAll(me(c)), "All your land is unclaimed.")))
            .then(literal("chunk").then(argument("cx", IntegerArgumentType.integer()).then(argument("cz", IntegerArgumentType.integer())
                .executes(c -> res(c, Claims.unclaim(me(c), IntegerArgumentType.getInteger(c, "cx"), IntegerArgumentType.getInteger(c, "cz")), "Chunk unclaimed."))))));

        // ---------------- clans
        d.register(literal("clan")
            .executes(c -> { MenuService.send(me(c), "plugins:clans", true); return 1; })
            .then(literal("create").then(argument("name", StringArgumentType.word()).then(argument("tag", StringArgumentType.word())
                .executes(c -> res(c, Clans.create(me(c), Cmd.str(c, "name"), Cmd.str(c, "tag")), null)))))
            .then(literal("invite").then(argument("player", EntityArgumentType.player())
                .executes(c -> res(c, Clans.invite(me(c), EntityArgumentType.getPlayer(c, "player")), "Invite sent."))))
            .then(literal("join").then(argument("clan", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::clanIds))
                .executes(c -> res(c, Clans.join(me(c), Cmd.str(c, "clan")), null))))
            .then(literal("leave").executes(c -> res(c, Clans.leave(me(c)), "You left your clan.")))
            .then(literal("kick").then(argument("name", StringArgumentType.word()).executes(c -> res(c, Clans.kick(me(c), Cmd.str(c, "name")), "Kicked."))))
            .then(literal("disband").executes(c -> res(c, Clans.disband(me(c)), "Clan disbanded.")))
            .then(literal("color").then(argument("color", StringArgumentType.word()).suggests(Cmd.suggest(() -> Clans.COLORS))
                .executes(c -> res(c, Clans.color(me(c), Cmd.str(c, "color")), "Clan colour changed."))))
            .then(literal("deposit").then(argument("amount", LongArgumentType.longArg(1)).executes(c -> res(c, Clans.deposit(me(c), LongArgumentType.getLong(c, "amount")), null))))
            .then(literal("withdraw").then(argument("amount", LongArgumentType.longArg(1)).executes(c -> res(c, Clans.withdraw(me(c), LongArgumentType.getLong(c, "amount")), null))))
            .then(literal("info").executes(c -> {
                Clans.Clan cl = Clans.of(me(c).getUuidAsString());
                if (cl == null) return res(c, "You are not in a clan. /clan create <name> <TAG>", null);
                Map<String, Object> m = Clans.describe(cl, true);
                return res(c, null, "[" + cl.tag + "] " + cl.name + " · leader " + m.get("leader") + " · members: " + String.join(", ", (List<String>) m.get("members")) + " · bank " + cl.bank);
            }))
            .then(literal("list").executes(c -> {
                if (Data.I.clans.isEmpty()) return res(c, null, "No clans yet.");
                StringBuilder b = new StringBuilder("Clans: ");
                for (Clans.Clan cl : Data.I.clans.values()) b.append("[").append(cl.tag).append("] ").append(cl.name).append(" (").append(cl.members.size()).append("), ");
                return res(c, null, b.substring(0, b.length() - 2));
            })));

        // ---------------- auction house
        d.register(literal("ah")
            .executes(c -> { MenuService.send(me(c), "plugins:auction", true); return 1; })
            .then(literal("sell").then(argument("price", LongArgumentType.longArg(1)).executes(c -> res(c, Auction.sell(me(c), LongArgumentType.getLong(c, "price")), null))))
            .then(literal("buy").then(argument("id", LongArgumentType.longArg(1)).executes(c -> res(c, Auction.buy(me(c), LongArgumentType.getLong(c, "id")), null))))
            .then(literal("cancel").then(argument("id", LongArgumentType.longArg(1)).executes(c -> res(c, Auction.cancel(me(c), LongArgumentType.getLong(c, "id")), "Listing cancelled. The item is back.")))));

        // ---------------- crates
        d.register(literal("crate")
            .executes(c -> { MenuService.send(me(c), "plugins:crates", true); return 1; })
            .then(literal("open").then(argument("crate", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::crateIds)).executes(c -> res(c, Crates.open(me(c), Cmd.str(c, "crate")), null))))
            .then(literal("buy").then(argument("crate", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::crateIds)).executes(c -> res(c, Crates.buyKey(me(c), Cmd.str(c, "crate")), "Key bought."))))
            .then(literal("free").executes(c -> res(c, Crates.free(me(c)), null)))
            .then(literal("give").requires(Msg::isOp).then(argument("player", EntityArgumentType.player()).then(argument("crate", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::crateIds))
                .executes(c -> res(c, Crates.give(EntityArgumentType.getPlayer(c, "player"), Cmd.str(c, "crate"), 1), "Key given."))
                .then(argument("count", IntegerArgumentType.integer(1, 64))
                    .executes(c -> res(c, Crates.give(EntityArgumentType.getPlayer(c, "player"), Cmd.str(c, "crate"), IntegerArgumentType.getInteger(c, "count")), "Keys given.")))))));

        // ---------------- legendary weapons
        d.register(literal("forge")
            .executes(c -> { MenuService.send(me(c), "recipes:forge", true); return 1; })
            .then(argument("weapon", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::weaponIds)).executes(c -> res(c, Legendary.forge(me(c), Cmd.str(c, "weapon")), null))));
        d.register(literal("legendary")
            .executes(c -> {
                StringBuilder b = new StringBuilder("Legendaries: ");
                for (Legendary.Weapon w : Legendary.Weapon.values()) {
                    Legendary.Record r = Data.I.legendary.get(w.id);
                    b.append(w.title).append(r == null ? " (not forged)" : " (held by " + (r.holderName.isEmpty() ? "?" : r.holderName) + ")").append(", ");
                }
                return res(c, null, b.substring(0, b.length() - 2));
            })
            .then(literal("reset").requires(Msg::isOp).then(argument("weapon", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::weaponIds))
                .executes(c -> res(c, Legendary.reset(Cmd.str(c, "weapon")), "It can be forged again."))))
            .then(literal("give").requires(Msg::isOp).then(argument("weapon", StringArgumentType.word()).suggests(Cmd.suggest(PluginCommands::weaponIds)).executes(c -> {
                Legendary.Weapon w = Legendary.Weapon.of(Cmd.str(c, "weapon"));
                if (w == null) return res(c, "No legendary called that.", null);
                Economy.give(me(c), new net.minecraft.item.ItemStack(w.item()));
                return res(c, null, "Gave " + w.title + ".");
            }))));

        // ---------------- small plugins
        d.register(literal("sit").executes(c -> res(c, Gameplay.sit(me(c)), null)));
        d.register(literal("ec").executes(c -> res(c, Gameplay.enderChest(me(c)), null)));
        d.register(literal("enderchest").executes(c -> res(c, Gameplay.enderChest(me(c)), null)));
        d.register(literal("journal").executes(c -> { MenuService.send(me(c), "recipes", true); return 1; }));
        d.register(literal("recipes").executes(c -> { MenuService.send(me(c), "recipes", true); return 1; }));
    }
}
