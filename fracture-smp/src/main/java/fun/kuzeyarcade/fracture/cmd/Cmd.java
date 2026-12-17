package fun.kuzeyarcade.fracture.cmd;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;

import java.util.Collection;
import java.util.function.Supplier;

/** Small helpers shared by the command classes. */
final class Cmd {
    private Cmd() {}

    static String str(CommandContext<ServerCommandSource> c, String name) { return StringArgumentType.getString(c, name); }

    static String opt(CommandContext<ServerCommandSource> c, String name, String fallback) {
        try { return StringArgumentType.getString(c, name); } catch (IllegalArgumentException e) { return fallback; }
    }

    static int optInt(CommandContext<ServerCommandSource> c, String name, int fallback) {
        try { return com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, name); } catch (IllegalArgumentException e) { return fallback; }
    }

    static SuggestionProvider<ServerCommandSource> suggest(Supplier<Collection<String>> s) {
        return (ctx, b) -> CommandSource.suggestMatching(s.get(), b);
    }
}
