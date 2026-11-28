package dev.kuzey.freeplay.compat;

import dev.kuzey.freeplay.FreePlay;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/**
 * Talks to VexBot (a separate PvP bot mod) through its public API, vexbot.api.VexBotApi.
 * VexBot is NOT included in this mod: install it yourself. If it isn't installed, everything here
 * quietly says "no" and Free Play uses its own kit mobs instead.
 * <p>
 * Reflection is used so this mod still loads and works without VexBot.
 */
public final class VexBridge {
	private VexBridge() {}

	private static boolean tried, ok;
	private static Method spawnBot, despawnBot, hunt, lookAt, clearLookAt, listBots, isBot, resolveBot;

	public static boolean present() {
		if (tried) return ok;
		tried = true;
		if (!FabricLoader.getInstance().isModLoaded("vexbot")) return ok = false;
		try {
			Class<?> api = Class.forName("vexbot.api.VexBotApi");
			for (Method m : api.getMethods()) {
				switch (m.getName()) {
					case "spawnBot" -> { if (m.getParameterCount() == 5) spawnBot = m; }
					case "despawnBot" -> despawnBot = m;
					case "hunt" -> hunt = m;
					case "lookAt" -> lookAt = m;
					case "clearLookAt" -> clearLookAt = m;
					case "listBots" -> listBots = m;
					case "isBot" -> isBot = m;
					case "resolveBot" -> resolveBot = m;
					default -> { }
				}
			}
			ok = spawnBot != null && despawnBot != null && hunt != null && resolveBot != null;
			FreePlay.LOG.info(ok ? "VexBot found: Free Play will use VexBot bots for hunters, guards, hitmen and duels."
				: "VexBot is installed but its API looks different than expected; bot features are off.");
		} catch (Throwable t) {
			FreePlay.LOG.warn("VexBot is installed but its API could not be used: {}", t.toString());
			ok = false;
		}
		return ok;
	}

	public static String version() {
		return FabricLoader.getInstance().getModContainer("vexbot").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("not installed");
	}

	private static Object call(Method m, Object... args) {
		if (m == null || !present()) return null;
		try { return m.invoke(null, args); }
		catch (Throwable t) { FreePlay.LOG.warn("VexBot call {} failed: {}", m.getName(), t.toString()); return null; }
	}

	public static boolean spawn(MinecraftServer server, String name, ServerLevel level, Vec3 pos, float yaw) {
		Object r = call(spawnBot, server, name, pos, yaw, level.dimension().identifier().toString());
		return r instanceof Boolean b && b;
	}

	public static boolean despawn(MinecraftServer server, String name) {
		Object r = call(despawnBot, server, name);
		return r instanceof Boolean b && b;
	}

	public static boolean hunt(String bot, String target) {
		Object r = call(hunt, bot, target);
		return r instanceof Boolean b && b;
	}

	public static void lookAt(String bot, String target) { call(lookAt, bot, target); }

	public static void clearLookAt(String bot) { call(clearLookAt, bot); }

	@SuppressWarnings("unchecked")
	public static List<String> list() {
		Object r = call(listBots);
		return r instanceof List<?> l ? (List<String>) l : Collections.emptyList();
	}

	public static boolean isBot(MinecraftServer server, String name) {
		if (!present()) return false;
		Object r = call(isBot, server, name);
		return r instanceof Boolean b && b;
	}

	public static ServerPlayer resolve(MinecraftServer server, String name) {
		Object r = call(resolveBot, server, name);
		return r instanceof ServerPlayer sp ? sp : null;
	}
}
