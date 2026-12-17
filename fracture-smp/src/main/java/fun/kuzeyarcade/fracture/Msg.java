package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.DefaultPermissions;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Chat, action bar and toast helpers so every message looks the same. */
public final class Msg {
    private Msg() {}

    public static MutableText prefix() {
        return Text.literal("⚡ ").formatted(Formatting.LIGHT_PURPLE)
            .append(Text.literal("Fracture").formatted(Formatting.DARK_PURPLE, Formatting.BOLD))
            .append(Text.literal(" » ").formatted(Formatting.DARK_GRAY));
    }

    public static Text ok(String s) { return prefix().append(Text.literal(s).formatted(Formatting.GRAY)); }
    public static Text good(String s) { return prefix().append(Text.literal(s).formatted(Formatting.GREEN)); }
    public static Text bad(String s) { return prefix().append(Text.literal(s).formatted(Formatting.RED)); }
    public static Text info(String s) { return prefix().append(Text.literal(s).formatted(Formatting.AQUA)); }

    public static void ok(ServerCommandSource src, String s) { src.sendFeedback(() -> ok(s), false); }
    public static void good(ServerCommandSource src, String s) { src.sendFeedback(() -> good(s), false); }
    public static void bad(ServerCommandSource src, String s) { src.sendError(bad(s)); }

    public static void bar(ServerPlayerEntity p, Text t) { p.sendMessage(t, true); }

    /** A toast in the corner of the screen (mod players) or a chat line (anyone else). icon = item id. */
    public static void toast(ServerPlayerEntity p, String title, String body, String icon) {
        if (ServerPlayNetworking.canSend(p, Net.ToastS2C.ID)) ServerPlayNetworking.send(p, new Net.ToastS2C(title, body, icon));
        else p.sendMessage(prefix().append(Text.literal(title + " ").formatted(Formatting.GOLD)).append(Text.literal(body).formatted(Formatting.GRAY)), false);
    }

    /** A sound only this player hears. */
    public static void sound(ServerPlayerEntity p, net.minecraft.sound.SoundEvent s, float vol, float pitch) {
        p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket(
            net.minecraft.registry.Registries.SOUND_EVENT.getEntry(s), net.minecraft.sound.SoundCategory.MASTER, p.getX(), p.getY(), p.getZ(), vol, pitch, p.getRandom().nextLong()));
    }

    public static boolean isOp(ServerCommandSource src) { return src.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS); }
    public static boolean isOp(ServerPlayerEntity p) { return p.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS); }
}
