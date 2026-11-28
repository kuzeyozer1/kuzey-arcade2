package dev.kuzey.freeplay.law;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Wanted stars (0-5), the jail, bounties and bribes.
 * Crimes give stars. The LAW catches wanted players and sends them to jail. The Mafia takes bribes to wipe stars.
 */
public class WantedManager {
	public static final long STAR_DECAY_MS = 5 * 60 * 1000L;   // one star goes away every 5 minutes
	public static final int JAIL_SECONDS_PER_STAR = 45;
	public static final int BRIBE_PER_STAR = 60;
	public static final int BAIL_PER_SECOND = 2;

	private FPData.PlayerRec rec(ServerPlayer p) { return FactionManager.rec(p); }

	public boolean jailed(ServerPlayer p) { return rec(p).jailUntil > System.currentTimeMillis(); }

	public long jailLeftSeconds(ServerPlayer p) { return Math.max(0, (rec(p).jailUntil - System.currentTimeMillis()) / 1000); }

	/** Someone did something bad. */
	public void crime(ServerPlayer p, int stars, String what) {
		if (p.isCreative() || jailed(p)) return;
		FPData.PlayerRec r = rec(p);
		int before = r.wanted;
		r.wanted = Math.min(5, r.wanted + stars);
		r.wantedDecayAt = System.currentTimeMillis() + STAR_DECAY_MS;
		FreePlay.data().markDirty();
		if (r.wanted == before) return;
		Txt.title(p, "&c&lWANTED " + Txt.stars(r.wanted), "&7" + what);
		Txt.sound(p, SoundEvents.BELL_BLOCK, 0.6f);
		MinecraftServer server = p.level().getServer();
		for (ServerPlayer o : server.getPlayerList().getPlayers())
			if (FactionManager.of(o) == Faction.LAW && o != p)
				Txt.msg(o, "&9🚨 " + p.getGameProfile().name() + " &7is now wanted " + Txt.stars(r.wanted) + " &7for " + what + ". Catch them!");
		if (r.faction == Faction.LAW) {
			Txt.msg(p, "&cA LAW officer committing crimes! You were kicked out of The LAW.");
			r.lastFactionChange = 0;
			FactionManager.join(p, Faction.FREE);
		}
	}

	/** A player knocked out another player. Works out stars, arrests, bounties and war points. */
	public void onKnockout(ServerPlayer killer, ServerPlayer victim) {
		FPData.PlayerRec k = rec(killer), v = rec(victim);
		k.kills++; v.deaths++;
		// bounty: whoever knocks them out gets it
		if (v.bounty > 0 && killer != victim) {
			k.coins += v.bounty;
			Txt.all(killer.level().getServer(), "&6💰 " + killer.getGameProfile().name() + " claimed the &l" + v.bounty + " coin &6bounty on " + victim.getGameProfile().name() + "!");
			v.bounty = 0;
		}
		boolean war = FreePlay.claims().atWarBetween(k.faction, v.faction);
		boolean arena = FreePlay.spots().inArena(victim);
		if (war) { FreePlay.claims().warKill(killer, victim); return; }
		if (arena) return; // fights in the colosseum are allowed
		if (v.wanted > 0 && k.faction == Faction.LAW) { arrest(killer, victim); return; }
		if (v.wanted > 0) return; // knocking out a criminal isn't a crime
		crime(killer, 2, "knocking out " + victim.getGameProfile().name());
	}

	/** A LAW member caught a wanted player. */
	public void arrest(ServerPlayer officer, ServerPlayer criminal) {
		FPData.PlayerRec o = rec(officer), c = rec(criminal);
		int stars = Math.max(1, c.wanted);
		int reward = 30 * stars;
		o.coins += reward;
		o.arrests++;
		FreePlay.data().addBank(Faction.LAW, 10 * stars);
		FactionManager.addPoints(officer, 10 * stars, "arrest");
		FreePlay.quests().progress(officer, "ARREST", "player", 1);
		Txt.msg(officer, "&9You arrested " + criminal.getGameProfile().name() + "! &6+" + reward + " coins");
		jail(criminal, stars * JAIL_SECONDS_PER_STAR, "arrested by " + officer.getGameProfile().name());
		Txt.all(officer.level().getServer(), "&9🚔 " + officer.getGameProfile().name() + " arrested " + criminal.getGameProfile().name() + " " + Txt.stars(stars));
	}

	public void jail(ServerPlayer p, int seconds, String why) {
		FPData.PlayerRec r = rec(p);
		r.jailUntil = System.currentTimeMillis() + seconds * 1000L;
		r.jailReason = why;
		r.wanted = 0;
		FreePlay.data().markDirty();
		sendToJail(p);
		Txt.title(p, "&c&lJAILED", "&7" + Txt.time(seconds) + " · " + why);
		Txt.msg(p, "&7You are in jail for &c" + Txt.time(seconds) + "&7. Pay bail with &e/bail &7(" + BAIL_PER_SECOND + " coins a second) or wait it out.");
	}

	public void sendToJail(ServerPlayer p) {
		BlockPos j = FreePlay.spots().jailPos(p.level().getServer());
		FreePlay.spots().teleport(p, j);
	}

	public void release(ServerPlayer p, String why) {
		FPData.PlayerRec r = rec(p);
		r.jailUntil = 0;
		r.jailReason = "";
		FreePlay.data().markDirty();
		FreePlay.spots().teleportHome(p);
		Txt.title(p, "&a&lFREE!", "&7" + why);
		Txt.sound(p, SoundEvents.IRON_DOOR_OPEN, 1f);
	}

	public void bail(ServerPlayer p) {
		if (!jailed(p)) { Txt.msg(p, "&7You are not in jail."); return; }
		FPData.PlayerRec r = rec(p);
		long cost = jailLeftSeconds(p) * BAIL_PER_SECOND;
		if (r.coins < cost) { Txt.msg(p, "&cBail costs &6" + cost + " coins &cright now. You have " + r.coins + "."); return; }
		r.coins -= (int) cost;
		FreePlay.data().addBank(Faction.LAW, (int) cost / 2);
		release(p, "you paid " + cost + " coins bail");
	}

	/** The Mafia wipes your stars for a price. Mafia members get a family discount. */
	public void bribe(ServerPlayer p, int stars) {
		FPData.PlayerRec r = rec(p);
		if (r.wanted == 0) { Txt.msg(p, "&7You aren't wanted. The Fixer says: \"Come back when you're in trouble.\""); return; }
		stars = Math.max(1, Math.min(stars, r.wanted));
		int price = (r.faction == Faction.MAFIA ? BRIBE_PER_STAR * 2 / 3 : BRIBE_PER_STAR) * stars;
		if (r.coins < price) { Txt.msg(p, "&cThat costs &6" + price + " coins&c. You have " + r.coins + "."); return; }
		r.coins -= price;
		r.wanted -= stars;
		FreePlay.data().addBank(Faction.MAFIA, price / 2);
		FreePlay.data().markDirty();
		Txt.msg(p, "&4The Fixer &7makes " + stars + " star" + (stars > 1 ? "s" : "") + " disappear. &8(-" + price + " coins) &7Now: " + Txt.stars(r.wanted));
		Txt.sound(p, SoundEvents.VILLAGER_YES, 0.8f);
	}

	public void bounty(ServerPlayer p, ServerPlayer target, int amount) {
		FPData.PlayerRec r = rec(p), t = rec(target);
		if (target == p) { Txt.msg(p, "&cYou can't put a bounty on yourself!"); return; }
		if (amount < 10) { Txt.msg(p, "&cA bounty has to be at least 10 coins."); return; }
		if (r.coins < amount) { Txt.msg(p, "&cYou only have " + r.coins + " coins."); return; }
		r.coins -= amount;
		t.bounty += amount;
		FreePlay.data().markDirty();
		Txt.all(p.level().getServer(), "&6💰 There is now a &l" + t.bounty + " coin &6bounty on " + target.getGameProfile().name() + "!");
	}

	/** Every second: stars fade, wanted players glow, jail keeps prisoners inside. */
	public void tick(MinecraftServer server) {
		long now = System.currentTimeMillis();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			FPData.PlayerRec r = rec(p);
			if (r.wanted > 0 && now > r.wantedDecayAt) {
				r.wanted--;
				r.wantedDecayAt = now + STAR_DECAY_MS;
				Txt.msg(p, r.wanted == 0 ? "&aThe LAW has stopped looking for you." : "&7Things are calming down: " + Txt.stars(r.wanted));
				FreePlay.data().markDirty();
			}
			if (r.wanted >= 3) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false, false));
			if (r.jailUntil > 0) {
				if (now >= r.jailUntil) release(p, "you served your time");
				else {
					BlockPos j = FreePlay.spots().jailPos(server);
					if (p.level() != server.overworld() || p.blockPosition().distSqr(j) > 7 * 7) { sendToJail(p); Txt.msg(p, "&cNo escaping! &7" + Txt.time(jailLeftSeconds(p)) + " left."); }
					else Txt.bar(p, "&c⛓ Jail: " + Txt.time(jailLeftSeconds(p)) + " left &7· &e/bail &7costs " + jailLeftSeconds(p) * BAIL_PER_SECOND + " coins");
				}
			}
		}
	}
}
