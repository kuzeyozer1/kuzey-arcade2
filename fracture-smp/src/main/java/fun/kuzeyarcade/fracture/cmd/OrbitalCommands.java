package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.item.OrbitalRodItem;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import fun.kuzeyarcade.fracture.smp.MenuService;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Everything under /orbital. */
public final class OrbitalCommands {
    private OrbitalCommands() {}

    static Collection<String> types() { return Arrays.stream(OrbitalType.values()).map(t -> t.name().toLowerCase()).toList(); }
    static final List<String> KEYS = List.of("selected", "shot", "stabdepth", "nukerings", "pattern", "radius", "mob", "mobcount", "expanded",
        "portals", "portaldamage", "breakportals", "guards", "guardcount");

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("orbital")
            .executes(c -> { MenuService.send(c.getSource().getPlayerOrThrow(), "orbital", true); return 1; })
            .then(literal("link")
                .executes(c -> link(c, null))
                .then(argument("type", StringArgumentType.word()).suggests(Cmd.suggest(OrbitalCommands::types)).executes(c -> link(c, Cmd.str(c, "type")))))
            .then(literal("set").then(argument("key", StringArgumentType.word()).suggests(Cmd.suggest(() -> KEYS))
                .then(argument("value", StringArgumentType.word()).executes(OrbitalCommands::set))))
            .then(literal("give").requires(Msg::isOp).then(argument("player", EntityArgumentType.player())
                .then(argument("type", StringArgumentType.word()).suggests(Cmd.suggest(OrbitalCommands::types))
                    .executes(c -> give(c, 1))
                    .then(argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> give(c, IntegerArgumentType.getInteger(c, "count")))))))
            .then(literal("strike").requires(Msg::isOp).then(argument("pos", BlockPosArgumentType.blockPos())
                .then(argument("type", StringArgumentType.word()).suggests(Cmd.suggest(OrbitalCommands::types)).executes(OrbitalCommands::strike)
                    .then(argument("shot", StringArgumentType.word()).suggests(Cmd.suggest(() -> List.of("stab", "nuke"))).executes(OrbitalCommands::strike)))))
            .then(literal("cooldown").requires(Msg::isOp).then(argument("seconds", IntegerArgumentType.integer(0, 3600)).executes(c -> {
                Config.I.orbitalCooldownSeconds = IntegerArgumentType.getInteger(c, "seconds"); Config.save();
                Msg.good(c.getSource(), "Orbital cooldown is now " + Config.I.orbitalCooldownSeconds + "s."); return 1; })))
            .then(literal("toggle").requires(Msg::isOp)
                .then(literal("on").executes(c -> { Config.I.orbitalsEnabled = true; Config.save(); Msg.good(c.getSource(), "Orbitals ON"); return 1; }))
                .then(literal("off").executes(c -> { Config.I.orbitalsEnabled = false; Config.save(); Msg.good(c.getSource(), "Orbitals OFF"); return 1; })))
        );
    }

    static int set(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        String err = Data.I.orbital(p.getUuid()).set(Cmd.str(c, "key"), Cmd.str(c, "value"));
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        Msg.ok(c.getSource(), "Saved: " + Cmd.str(c, "key") + " = " + Cmd.str(c, "value"));
        return 1;
    }

    /** Make a rod for your selected cannon. Ops get it free; others pay 1 fishing rod + 1 Orbital Core. */
    static int link(CommandContext<ServerCommandSource> c, String typeName) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        OrbitalSettings s = Data.I.orbital(p.getUuid());
        OrbitalType t = OrbitalType.parse(typeName == null ? s.selected : typeName);
        if (t == null) { Msg.bad(c.getSource(), "Unknown cannon"); return 0; }
        boolean free = Msg.isOp(p) || p.isCreative();
        if (!free) {
            if ((!Config.I.orbitalsForEveryone && !fun.kuzeyarcade.fracture.smp.Modes.on(fun.kuzeyarcade.fracture.smp.Modes.Mode.ORBITAL_WARS)) || !Config.I.orbitalsEnabled) { Msg.bad(c.getSource(), "Orbitals are op-only here."); return 0; }
            PlayerInventory inv = p.getInventory();
            int rod = find(inv, Items.FISHING_ROD), core = findItem(inv, ModItems.ORBITAL_CORE);
            if (rod < 0 || core < 0) { Msg.bad(c.getSource(), "Linking needs 1 Fishing Rod + 1 Orbital Core (found in Far Lands outposts or crafted)."); return 0; }
            inv.removeStack(rod, 1);
            inv.removeStack(core, 1);
        }
        ItemStack rodStack = t == OrbitalType.STASIS ? new ItemStack(ModItems.STASIS_HOOK) : OrbitalRodItem.create(ModItems.ORBITAL_ROD, t, s.copy());
        if (!p.getInventory().insertStack(rodStack)) p.dropItem(rodStack, false);
        Msg.toast(p, "☄ Rod linked", t.title + " is ready. Cast it at your target!", "fracture-smp:orbital_rod");
        return 1;
    }

    static int find(PlayerInventory inv, net.minecraft.item.Item item) {
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) return i;
        return -1;
    }
    static int findItem(PlayerInventory inv, net.minecraft.item.Item item) { return find(inv, item); }

    static int give(CommandContext<ServerCommandSource> c, int count) throws CommandSyntaxException {
        ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
        OrbitalType t = OrbitalType.parse(Cmd.str(c, "type"));
        if (t == null) { Msg.bad(c.getSource(), "Unknown cannon"); return 0; }
        for (int i = 0; i < count; i++) {
            ItemStack s = t == OrbitalType.STASIS ? new ItemStack(ModItems.STASIS_HOOK) : OrbitalRodItem.create(ModItems.ORBITAL_ROD, t, Data.I.orbital(p.getUuid()).copy());
            if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        }
        Msg.good(c.getSource(), "Gave " + count + "x " + t.title + " to " + p.getName().getString());
        return count;
    }

    static int strike(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayer();
        BlockPos pos = BlockPosArgumentType.getBlockPos(c, "pos");
        c.getSource().getWorld().getChunk(pos.getX() >> 4, pos.getZ() >> 4); // make sure it is loaded
        OrbitalType t = OrbitalType.parse(Cmd.str(c, "type"));
        if (t == null) { Msg.bad(c.getSource(), "Unknown cannon"); return 0; }
        OrbitalSettings set = p == null ? new OrbitalSettings() : Data.I.orbital(p.getUuid());
        try { // optional: /orbital strike <pos> orbital stab
            String shot = Cmd.str(c, "shot");
            set = set.copy();
            String err = set.set("shot", shot);
            if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        } catch (IllegalArgumentException noShot) { }
        String err = OrbitalManager.fire(c.getSource().getWorld(), p, t, set, Vec3d.ofCenter(pos), null, true);
        if (err != null) { Msg.bad(c.getSource(), err); return 0; }
        Msg.good(c.getSource(), t.title + " fired at " + pos.toShortString());
        return 1;
    }
}
