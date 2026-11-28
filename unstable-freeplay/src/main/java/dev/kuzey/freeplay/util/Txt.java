package dev.kuzey.freeplay.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Small helpers for chat messages, titles and sounds. */
public final class Txt {
	private Txt() {}

	public static final String PREFIX = "§6§lUSMP §8» §r";

	/** Turns &a style colour codes into section-sign codes. */
	public static String c(String s) { return s.replace('&', '§'); }

	public static Component lit(String s) { return Component.literal(c(s)); }

	public static void msg(ServerPlayer p, String s) { p.sendSystemMessage(lit(PREFIX + s)); }

	private static final java.util.Map<java.util.UUID, Long> LAST_BAR = new java.util.HashMap<>();

	/** Action bar message. The HUD waits a few seconds after one of these so it doesn't cover it up. */
	public static void bar(ServerPlayer p, String s) {
		p.displayClientMessage(lit(s), true);
		LAST_BAR.put(p.getUUID(), System.currentTimeMillis());
	}

	public static boolean barFree(ServerPlayer p) { return System.currentTimeMillis() - LAST_BAR.getOrDefault(p.getUUID(), 0L) > 3000; }

	public static void forget(ServerPlayer p) { LAST_BAR.remove(p.getUUID()); }

	public static void all(MinecraftServer server, String s) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(lit(PREFIX + s));
	}

	public static void title(ServerPlayer p, String title, String sub) {
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 50, 15));
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(lit(sub)));
		p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(lit(title)));
	}

	public static void sound(ServerPlayer p, SoundEvent s, float pitch) {
		p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 1f, pitch);
	}

	public static MutableComponent colored(String s, ChatFormatting f) { return Component.literal(s).withStyle(f); }

	/** 0..5 stars as ★★★☆☆ */
	public static String stars(int n) {
		StringBuilder b = new StringBuilder("§e");
		for (int i = 0; i < 5; i++) { if (i == n) b.append("§8"); b.append('★'); }
		return b.toString();
	}

	public static String time(long seconds) {
		long m = seconds / 60, s = seconds % 60;
		return m > 0 ? m + "m " + s + "s" : s + "s";
	}
}
