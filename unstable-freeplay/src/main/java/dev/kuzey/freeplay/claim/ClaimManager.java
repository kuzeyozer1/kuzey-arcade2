package dev.kuzey.freeplay.claim;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.faction.Rank;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.*;

/** Claiming chunks for your faction, protecting them, and wars between factions. */
public class ClaimManager {
	public static final long WAR_LENGTH_MS = 20 * 60 * 1000L;
	public static final int CLAIM_COST = 25; // coins per chunk
	private final Map<UUID, String> lastArea = new HashMap<>();

	private FPData d() { return FreePlay.data(); }

	public static String key(Level level, ChunkPos c) { return level.dimension().identifier() + "|" + c.x + "|" + c.z; }

	public static String key(Level level, BlockPos pos) { return key(level, new ChunkPos(pos)); }

	public Faction ownerAt(Level level, BlockPos pos) {
		FPData.Claim c = d().claims.get(key(level, pos));
		return c == null ? null : c.faction;
	}

	public int claimsBy(UUID id) {
		int n = 0;
		for (FPData.Claim c : d().claims.values()) if (id.toString().equals(c.by)) n++;
		return n;
	}

	public int claimsOf(Faction f) {
		int n = 0;
		for (FPData.Claim c : d().claims.values()) if (c.faction == f) n++;
		return n;
	}

	// ----- claiming -----
	public void claim(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (!r.faction.real()) { Txt.msg(p, "&cJoin a faction first: &e/faction join law|mafia|cindercrest"); return; }
		String k = key(p.level(), p.blockPosition());
		FPData.Claim c = d().claims.get(k);
		if (c != null) { Txt.msg(p, c.faction == r.faction ? "&7Your faction already owns this land." : "&cThis land belongs to " + c.faction.color + c.faction.display + "&c."); return; }
		if (FreePlay.spots().protectedSpotAt(p.level(), p.blockPosition()) != null) { Txt.msg(p, "&cYou can't claim land at a town or faction base."); return; }
		Rank rank = FactionManager.rank(r);
		if (claimsBy(p.getUUID()) >= rank.maxClaims) { Txt.msg(p, "&cAs a " + rank.display + " you can claim " + rank.maxClaims + " chunks. Rank up to claim more!"); return; }
		if (r.coins < CLAIM_COST) { Txt.msg(p, "&cClaiming costs &6" + CLAIM_COST + " coins&c. You have " + r.coins + "."); return; }
		r.coins -= CLAIM_COST;
		FPData.Claim n = new FPData.Claim();
		n.faction = r.faction; n.by = p.getUUID().toString(); n.at = System.currentTimeMillis();
		d().claims.put(k, n);
		d().markDirty();
		Txt.msg(p, "&aClaimed this chunk for " + r.faction.color + r.faction.display + "&a! &7(-" + CLAIM_COST + " coins, " + claimsBy(p.getUUID()) + "/" + rank.maxClaims + ")");
		Txt.sound(p, SoundEvents.ANVIL_PLACE, 1.4f);
		outline((ServerLevel) p.level(), new ChunkPos(p.blockPosition()), p.getBlockY());
		FreePlay.quests().progress(p, "CLAIM", "chunk", 1);
	}

	public void unclaim(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		String k = key(p.level(), p.blockPosition());
		FPData.Claim c = d().claims.get(k);
		if (c == null) { Txt.msg(p, "&7Nobody owns this chunk."); return; }
		boolean mine = p.getUUID().toString().equals(c.by);
		boolean leader = c.faction == r.faction && FactionManager.rank(r).canLead();
		if (!mine && !leader && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cOnly the player who claimed it (or a Captain) can unclaim it."); return; }
		d().claims.remove(k);
		d().markDirty();
		if (mine) r.coins += CLAIM_COST / 2;
		Txt.msg(p, "&eUnclaimed this chunk." + (mine ? " &7(+" + CLAIM_COST / 2 + " coins back)" : ""));
	}

	/** Shows the edges of a chunk with particles. */
	public void outline(ServerLevel level, ChunkPos c, int y) {
		for (int i = 0; i <= 16; i += 2) {
			for (int[] pt : new int[][]{{c.getMinBlockX() + i, c.getMinBlockZ()}, {c.getMinBlockX() + i, c.getMaxBlockZ() + 1}, {c.getMinBlockX(), c.getMinBlockZ() + i}, {c.getMaxBlockX() + 1, c.getMinBlockZ() + i}})
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pt[0], y + 1.2, pt[1], 2, 0.1, 0.4, 0.1, 0);
		}
	}

	// ----- protection -----
	/** May this player change blocks (or open chests) here? */
	public boolean canBuild(ServerPlayer p, Level level, BlockPos pos) {
		if (FreePlay.isAdmin(p) && p.isCreative()) return true;
		String spot = FreePlay.spots().protectedSpotAt(level, pos);
		if (spot != null) return false; // the towns and bases can't be broken
		Faction owner = ownerAt(level, pos);
		if (owner == null) return true;
		Faction mine = FactionManager.of(p);
		return owner == mine || atWarBetween(owner, mine);
	}

	public void denied(ServerPlayer p, Level level, BlockPos pos) {
		String spot = FreePlay.spots().protectedSpotAt(level, pos);
		Faction owner = ownerAt(level, pos);
		Txt.bar(p, spot != null ? "&cYou can't change the " + FreePlay.spots().niceName(spot) + "." : "&cThis is " + owner.color + owner.display + " &cland. Declare war to raid it!");
	}

	/** Tell players when they walk into someone's land. */
	public void areaMessages(MinecraftServer server) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			String spot = FreePlay.spots().spotAt(p.level(), p.blockPosition());
			Faction owner = ownerAt(p.level(), p.blockPosition());
			String area = spot != null ? "spot:" + spot : owner != null ? "claim:" + owner : "wild";
			String before = lastArea.put(p.getUUID(), area);
			if (area.equals(before)) continue;
			if (spot != null) {
				Txt.bar(p, "&e⚑ " + FreePlay.spots().niceName(spot) + (FreePlay.spots().isSafe(spot) ? " &a(safe zone)" : ""));
				FreePlay.quests().onVisit(p, spot);
			} else if (owner != null) {
				Txt.bar(p, owner.color + "⚑ " + owner.display + " land" + (atWarBetween(owner, FactionManager.of(p)) ? " &c&l(AT WAR!)" : ""));
			} else if (before != null) Txt.bar(p, "&2⚑ The Wild");
		}
	}

	// ----- wars -----
	public FPData.War war(Faction a, Faction b) {
		for (FPData.War w : d().wars) if ((w.a == a && w.b == b) || (w.a == b && w.b == a)) return w;
		return null;
	}

	public boolean atWarBetween(Faction a, Faction b) { return a != null && b != null && a.real() && b.real() && a != b && war(a, b) != null; }

	public boolean atWar(Faction f) {
		if (!f.real()) return false;
		for (FPData.War w : d().wars) if (w.a == f || w.b == f) return true;
		return false;
	}

	public void declareWar(ServerPlayer p, Faction target) {
		FPData.PlayerRec r = FactionManager.rec(p);
		MinecraftServer server = p.level().getServer();
		if (!r.faction.real()) { Txt.msg(p, "&cJoin a faction first."); return; }
		if (!FactionManager.rank(r).canLead()) { Txt.msg(p, "&cOnly a Captain or higher can declare war."); return; }
		if (target == null || !target.real() || target == r.faction) { Txt.msg(p, "&cPick another faction: law, mafia or cindercrest."); return; }
		if (war(r.faction, target) != null) { Txt.msg(p, "&cYou are already at war with " + target.display + "!"); return; }
		if (FactionManager.online(server, target) == 0) { Txt.msg(p, "&cNobody from " + target.display + " is online. That wouldn't be a fair war!"); return; }
		FPData.War w = new FPData.War();
		w.a = r.faction; w.b = target; w.endsAt = System.currentTimeMillis() + WAR_LENGTH_MS;
		d().wars.add(w);
		d().markDirty();
		Txt.all(server, "&4&l⚔ WAR! " + r.faction.color + r.faction.display + " &4&ldeclared war on " + target.color + target.display + "&4&l!");
		Txt.all(server, "&7For 20 minutes their land can be raided and knock-outs between them count for the war.");
		for (ServerPlayer o : server.getPlayerList().getPlayers()) {
			Faction f = FactionManager.of(o);
			if (f == r.faction || f == target) { Txt.title(o, "&4&lWAR!", r.faction.color + r.faction.display + " &7vs " + target.color + target.display); Txt.sound(o, SoundEvents.RAID_HORN.value(), 1f); }
		}
	}

	/** A Captain can end a war early by offering peace (it ends with the current score). */
	public void peace(ServerPlayer p, Faction target) {
		FPData.PlayerRec r = FactionManager.rec(p);
		FPData.War w = target == null ? null : war(r.faction, target);
		if (w == null) { Txt.msg(p, "&7You are not at war with them."); return; }
		if (!FactionManager.rank(r).canLead()) { Txt.msg(p, "&cOnly a Captain or higher can make peace."); return; }
		endWar(p.level().getServer(), w);
	}

	/** A player knocked out an enemy during a war. */
	public void warKill(ServerPlayer killer, ServerPlayer victim) {
		Faction a = FactionManager.of(killer), b = FactionManager.of(victim);
		FPData.War w = war(a, b);
		if (w == null) return;
		if (w.a == a) w.scoreA++; else w.scoreB++;
		d().markDirty();
		FactionManager.addPoints(killer, 15, "war knock-out");
		FreePlay.quests().progress(killer, "WAR_KILL", "player", 1);
		Txt.all(killer.level().getServer(), "&4⚔ " + a.color + killer.getGameProfile().name() + " &7knocked out " + b.color + victim.getGameProfile().name() + " &7(" + w.a.color + w.a.tag + " " + w.scoreA + " &7- " + w.b.color + w.scoreB + " " + w.b.tag + "&7)");
	}

	public void tick(MinecraftServer server) {
		long now = System.currentTimeMillis();
		for (FPData.War w : new ArrayList<>(d().wars)) {
			long left = w.endsAt - now;
			if (left <= 0) endWar(server, w);
			else if (left / 1000 == 60) Txt.all(server, "&4⚔ The war between " + w.a.display + " and " + w.b.display + " ends in 1 minute!");
		}
	}

	private void endWar(MinecraftServer server, FPData.War w) {
		d().wars.remove(w);
		d().markDirty();
		Faction winner = w.scoreA > w.scoreB ? w.a : w.scoreB > w.scoreA ? w.b : null;
		if (winner == null) { Txt.all(server, "&e⚔ The war between " + w.a.display + " and " + w.b.display + " ended in a draw (" + w.scoreA + "-" + w.scoreB + ")."); return; }
		Txt.all(server, "&6&l⚔ " + winner.color + "&l" + winner.display + " &6&lWON THE WAR! &7(" + Math.max(w.scoreA, w.scoreB) + "-" + Math.min(w.scoreA, w.scoreB) + ")");
		d().addBank(winner, 500);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (FactionManager.of(p) == winner) {
			FactionManager.addPoints(p, 40, "won the war");
			FactionManager.rec(p).coins += 100;
			Txt.title(p, "&6&lVICTORY!", winner.color + winner.display + " won the war");
			Txt.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
		}
	}
}
