package dev.kuzey.freeplay.faction;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.Map;
import java.util.UUID;

/** Joining and leaving factions, ranks, faction chat, the coloured name tags and faction perks. */
public final class FactionManager {
	private FactionManager() {}

	/** You can change faction once every 10 minutes, so nobody hops around during a war. */
	public static final long CHANGE_COOLDOWN_MS = 10 * 60 * 1000L;

	public static FPData.PlayerRec rec(ServerPlayer p) {
		FPData.PlayerRec r = FreePlay.data().player(p.getUUID());
		r.name = p.getGameProfile().name();
		return r;
	}

	public static Faction of(ServerPlayer p) { return rec(p).faction; }

	public static Rank rank(FPData.PlayerRec r) { return Rank.of(r.points); }

	/** Join a faction (or FREE to leave). Returns false if not allowed right now. */
	public static boolean join(ServerPlayer p, Faction f) {
		FPData.PlayerRec r = rec(p);
		if (r.faction == f) { Txt.msg(p, "&7You are already in " + f.color + f.display + "&7."); return false; }
		long now = System.currentTimeMillis();
		if (r.faction.real() && now - r.lastFactionChange < CHANGE_COOLDOWN_MS) {
			Txt.msg(p, "&cYou changed faction recently. Wait " + Txt.time((CHANGE_COOLDOWN_MS - (now - r.lastFactionChange)) / 1000) + ".");
			return false;
		}
		if (f == Faction.LAW && r.wanted > 0) { Txt.msg(p, "&9The LAW &cdoesn't take wanted criminals! Lose your stars first (or bribe the Mafia)."); return false; }
		if (r.jailUntil > now) { Txt.msg(p, "&cYou can't change faction from jail."); return false; }
		if (FreePlay.claims().atWar(r.faction)) { Txt.msg(p, "&cYour faction is at war. You can't leave now!"); return false; }
		Faction old = r.faction;
		r.faction = f;
		r.points = 0; // a fresh start in the new faction
		r.lastFactionChange = now;
		r.factionChat = false;
		updateTeam(p);
		MinecraftServer server = p.level().getServer();
		if (f.real()) {
			Txt.all(server, f.color + p.getGameProfile().name() + " &7joined " + f.color + "&l" + f.display + "&7!");
			Txt.title(p, f.color + "&l" + f.display.toUpperCase(), "&7" + f.motto);
			Txt.sound(p, SoundEvents.PLAYER_LEVELUP, 1f);
		} else {
			Txt.all(server, "&7" + p.getGameProfile().name() + " left " + old.color + old.display + "&7 and is free now.");
		}
		FreePlay.quests().onJoinFaction(p, f);
		return true;
	}

	/** Faction points: add (or remove) and tell the player when they rank up. */
	public static void addPoints(ServerPlayer p, int n, String why) {
		FPData.PlayerRec r = rec(p);
		if (!r.faction.real()) return;
		Rank before = rank(r);
		r.points = Math.max(0, r.points + n);
		Rank after = rank(r);
		if (n > 0) Txt.msg(p, "&b+" + n + " faction points &7(" + why + ")");
		if (after != before && after.ordinal() > before.ordinal()) {
			Txt.title(p, r.faction.color + "&lRANK UP!", "&fYou are now a " + r.faction.color + after.display);
			Txt.all(p.level().getServer(), r.faction.color + p.getGameProfile().name() + " &7is now a " + r.faction.color + "&l" + after.display + " &7of " + r.faction.display + "!");
			Txt.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
		}
		FreePlay.data().markDirty();
	}

	// ----- coloured names (scoreboard teams) -----
	private static String teamName(Faction f) { return "usmp_" + f.name().toLowerCase(); }

	private static PlayerTeam team(Scoreboard sb, Faction f) {
		PlayerTeam t = sb.getPlayerTeam(teamName(f));
		if (t == null) {
			t = sb.addPlayerTeam(teamName(f));
			t.setColor(f.format);
			t.setPlayerPrefix(Component.literal("[" + f.tag + "] ").withStyle(f.format, ChatFormatting.BOLD));
			t.setAllowFriendlyFire(false);
			t.setSeeFriendlyInvisibles(true);
		}
		return t;
	}

	public static void updateTeam(ServerPlayer p) {
		Scoreboard sb = p.level().getServer().getScoreboard();
		String name = p.getScoreboardName();
		PlayerTeam cur = sb.getPlayersTeam(name);
		Faction f = rec(p).faction;
		if (cur != null && cur.getName().startsWith("usmp_")) sb.removePlayerFromTeam(name, cur);
		else if (cur != null) return; // someone put them in another team (another mod, or an admin): leave it alone
		if (f.real()) sb.addPlayerToTeam(name, team(sb, f));
	}

	// ----- faction chat -----
	/** Returns true if the message was sent to the faction only (so the normal chat should be cancelled). */
	public static boolean handleChat(ServerPlayer p, String message) {
		FPData.PlayerRec r = rec(p);
		boolean forced = message.startsWith("!") && r.faction.real();
		if (!r.factionChat && !forced) return false;
		if (!r.faction.real()) { r.factionChat = false; return false; }
		String text = forced ? message.substring(1).trim() : message;
		factionSay(p, text);
		return true;
	}

	public static void factionSay(ServerPlayer p, String text) {
		FPData.PlayerRec r = rec(p);
		String line = r.faction.color + "[" + r.faction.tag + " chat] &f" + p.getGameProfile().name() + " &7(" + rank(r).display + ")&f: " + text;
		for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers())
			if (rec(o).faction == r.faction) o.sendSystemMessage(Txt.lit(line));
		FreePlay.LOG.info("[{} chat] {}: {}", r.faction.tag, p.getGameProfile().name(), text);
	}

	// ----- perks -----
	/** Every couple of seconds: a small bonus while standing in your own faction's land. */
	public static void perks(MinecraftServer server) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			FPData.PlayerRec r = rec(p);
			if (!r.faction.real()) continue;
			if (FreePlay.claims().ownerAt(p.level(), p.blockPosition()) != r.faction) continue;
			switch (r.faction) {
				case LAW -> p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, true, false, true));
				case MAFIA -> p.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false, true));
				case CINDERCREST -> p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false, true));
				default -> { }
			}
		}
	}

	public static int online(MinecraftServer server, Faction f) {
		int n = 0;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (rec(p).faction == f) n++;
		return n;
	}

	/** The faction leader: the member with the most points. */
	public static String leader(Faction f) {
		String best = "nobody yet";
		int bp = -1;
		for (Map.Entry<UUID, FPData.PlayerRec> e : FreePlay.data().members(f)) if (e.getValue().points > bp) { bp = e.getValue().points; best = e.getValue().name; }
		return best;
	}
}
