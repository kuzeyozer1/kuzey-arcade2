package dev.kuzey.freeplay.compat;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.build.SpotManager;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.kit.Kit;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Puts fighters into the world, wearing kits:
 *  - LAW bounty hunters that chase players with 4+ wanted stars,
 *  - guards at the faction bases (admins turn these on),
 *  - Mafia hitmen for The Don,
 *  - bot duels in the Colosseum.
 * With VexBot installed these are real VexBot PvP bots (they block, crit, pearl and use orbitals).
 * Without it, Free Play uses its own "kit champions": mobs dressed in the kit's gear.
 */
public class BotDirector {
	public static final int DUEL_COST = 40;
	public static final int DUEL_REWARD = 100;
	public static final long DUEL_TIME_MS = 3 * 60 * 1000L;
	public static final long HUNT_TIME_MS = 4 * 60 * 1000L;
	public static final int MAX_HUNTERS = 3;
	public static final String MOB_TAG = "usmp_kitmob";

	public enum Role { HUNTER, GUARD, HITMAN, DUELIST }

	/** A fighter we put in the world: a VexBot bot (by name) or a kit mob (by UUID). */
	public static final class Fighter {
		public final String name;
		public final Role role;
		public final Kit kit;
		public final Faction faction;
		public UUID target;          // who they're after
		public UUID owner;           // for duels: the player who asked for it
		public UUID mob;             // set for kit mobs (no VexBot)
		public BlockPos home;        // for guards
		public long until;
		public boolean done;

		Fighter(String name, Role role, Kit kit, Faction faction) { this.name = name; this.role = role; this.kit = kit; this.faction = faction; }

		public boolean isBot() { return mob == null; }
	}

	private final Map<String, Fighter> fighters = new LinkedHashMap<>();
	private final Set<String> botNames = new HashSet<>();
	private int counter;
	private final Random rnd = new Random();

	public Collection<Fighter> fighters() { return fighters.values(); }

	// ---------------------------------------------------------------- is this player a bot?
	/** True for VexBot bots (they are fake players), so the mod doesn't give them guide books, quests or stars. */
	public boolean isBot(ServerPlayer p) {
		String n = p.getGameProfile().name();
		if (fighters.containsKey(n) || botNames.contains(n)) return true;
		return VexBridge.present() && VexBridge.isBot(p.level().getServer(), n);
	}

	/** Online players that are real people. */
	public List<ServerPlayer> real(MinecraftServer server) {
		List<ServerPlayer> out = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!isBot(p)) out.add(p);
		return out;
	}

	private String newName(String prefix) {
		counter = (counter + 1) % 1000;
		String n = prefix + counter;
		return n.length() > 16 ? n.substring(0, 16) : n;
	}

	// ---------------------------------------------------------------- spawning
	/** Puts one fighter in the world. Returns it, or null if it couldn't. */
	public Fighter spawn(ServerLevel level, Vec3 at, float yaw, Role role, Kit kit, Faction faction, String prefix, ServerPlayer target) {
		if (kit == null) return null;
		MinecraftServer server = level.getServer();
		BlockPos stand = SpotManager.safeStand(level, BlockPos.containing(at));
		Vec3 pos = Vec3.atBottomCenterOf(stand);
		String name = newName(prefix);
		Fighter f = new Fighter(name, role, kit, faction);
		if (target != null) f.target = target.getUUID();
		level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 1, pos.z, 40, 0.4, 0.8, 0.4, 0.4);
		Fx.sound(level, pos, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.8f);
		if (VexBridge.present()) {
			botNames.add(name);
			fighters.put(name, f);
			if (!VexBridge.spawn(server, name, level, pos, yaw)) { fighters.remove(name); botNames.remove(name); return null; }
			// give it a moment to join, then dress it and point it at its target
			Later.run(5, () -> {
				ServerPlayer bot = VexBridge.resolve(server, name);
				if (bot == null) { FreePlay.LOG.warn("VexBot bot {} did not appear", name); return; }
				FreePlay.kits().give(bot, kit, true);
				FreePlay.LOG.info("VexBot bot {} is at {} wearing the {} kit ({} items)", name, bot.blockPosition().toShortString(), kit.name, kit.slots.size());
				bot.setCustomName(Component.literal(name));
				if (target != null) VexBridge.hunt(name, target.getGameProfile().name());
			});
			return f;
		}
		// no VexBot: a mob wearing the kit
		Mob m = EntityType.HUSK.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (m == null) return null;
		m.snapTo(pos.x, pos.y, pos.z, yaw, 0);
		FreePlay.kits().dress(m, kit);
		var hp = m.getAttribute(Attributes.MAX_HEALTH);
		if (hp != null) hp.setBaseValue(40);
		var sp = m.getAttribute(Attributes.MOVEMENT_SPEED);
		if (sp != null) sp.setBaseValue(0.3);
		var fr = m.getAttribute(Attributes.FOLLOW_RANGE);
		if (fr != null) fr.setBaseValue(48);
		m.setHealth(40);
		m.setPersistenceRequired();
		m.setCustomName(Component.literal(Txt.c(roleColor(role) + kit.name)));
		m.setCustomNameVisible(true);
		m.addTag(MOB_TAG);
		level.addFreshEntity(m);
		if (target != null) m.setTarget(target);
		f.mob = m.getUUID();
		fighters.put(name, f);
		return f;
	}

	private static String roleColor(Role r) {
		return switch (r) { case HUNTER -> "&9"; case GUARD -> "&e"; case HITMAN -> "&4"; case DUELIST -> "&5"; };
	}

	public void remove(MinecraftServer server, Fighter f) {
		f.done = true;
		fighters.remove(f.name);
		if (f.isBot()) {
			VexBridge.despawn(server, f.name);
			Later.run(40, () -> botNames.remove(f.name));
		} else {
			for (ServerLevel l : server.getAllLevels()) { Entity e = l.getEntity(f.mob); if (e != null) { e.discard(); break; } }
		}
	}

	public int removeAll(MinecraftServer server) {
		int n = fighters.size();
		for (Fighter f : new ArrayList<>(fighters.values())) remove(server, f);
		// kit mobs from an earlier run
		for (ServerLevel l : server.getAllLevels()) for (Entity e : l.getAllEntities()) if (e != null && e.getTags().contains(MOB_TAG)) { e.discard(); n++; }
		return n;
	}

	private Fighter byEntity(Entity e) {
		if (e instanceof ServerPlayer p) return fighters.get(p.getGameProfile().name());
		for (Fighter f : fighters.values()) if (e.getUUID().equals(f.mob)) return f;
		return null;
	}

	private LivingEntity body(MinecraftServer server, Fighter f) {
		if (f.isBot()) return VexBridge.resolve(server, f.name);
		for (ServerLevel l : server.getAllLevels()) { Entity e = l.getEntity(f.mob); if (e instanceof LivingEntity le) return le; }
		return null;
	}

	// ---------------------------------------------------------------- the jobs
	/** LAW bounty hunters for players with 4 or 5 stars. */
	private void hunters(MinecraftServer server) {
		if (!FreePlay.data().botHunters || FreePlay.kits().all().isEmpty()) return;
		int hunting = 0;
		for (Fighter f : fighters.values()) if (f.role == Role.HUNTER) hunting++;
		if (hunting >= MAX_HUNTERS) return;
		for (ServerPlayer p : real(server)) {
			FPData.PlayerRec r = FactionManager.rec(p);
			if (r.wanted < 4 || FreePlay.wanted().jailed(p) || p.isCreative() || p.isSpectator()) continue;
			if (FreePlay.spots().safeAt(p.level(), p.blockPosition())) continue;
			boolean already = false;
			for (Fighter f : fighters.values()) if (f.role == Role.HUNTER && p.getUUID().equals(f.target)) already = true;
			if (already || rnd.nextInt(4) != 0) continue; // not every second: give them a head start
			double a = rnd.nextDouble() * Math.PI * 2;
			Vec3 at = p.position().add(Math.cos(a) * 18, 0, Math.sin(a) * 18);
			Kit kit = FreePlay.kits().random(Kit.Category.LAW, rnd);
			Fighter f = spawn(p.level(), at, 0, Role.HUNTER, kit, Faction.LAW, "LAWHunter", p);
			if (f == null) continue;
			f.until = System.currentTimeMillis() + HUNT_TIME_MS;
			Txt.title(p, "&9&lBOUNTY HUNTER", "&7The LAW sent someone after you!");
			Txt.sound(p, SoundEvents.RAID_HORN.value(), 1.4f);
			for (ServerPlayer o : real(server)) if (FactionManager.of(o) == Faction.LAW) Txt.msg(o, "&9A LAW hunter is chasing " + p.getGameProfile().name() + " " + Txt.stars(r.wanted));
			if (++hunting >= MAX_HUNTERS) return;
		}
	}

	/** Guards at the faction bases. Only spawned when an admin asks (/freeplay bots guards). */
	public int spawnGuards(MinecraftServer server, int each) {
		int n = 0;
		for (Faction f : new Faction[]{Faction.LAW, Faction.MAFIA, Faction.CINDERCREST}) {
			FPData.Spot s = FreePlay.spots().get(FreePlay.spots().homeSpot(f));
			if (s == null) continue;
			ServerLevel level = FreePlay.spots().level(server, s);
			Kit.Category cat = f == Faction.LAW ? Kit.Category.LAW : f == Faction.MAFIA ? Kit.Category.MAFIA : Kit.Category.CINDERCREST;
			for (int i = 0; i < each; i++) {
				double a = Math.PI * 2 * i / each;
				Vec3 at = new Vec3(s.x + Math.cos(a) * 6, s.y, s.z + Math.sin(a) * 6);
				Fighter g = spawn(level, at, 0, Role.GUARD, FreePlay.kits().random(cat, rnd), f, f.tag + "Guard", null);
				if (g != null) { g.home = new BlockPos(s.x, s.y, s.z); n++; }
			}
		}
		return n;
	}

	private void guards(MinecraftServer server) {
		for (Fighter g : fighters.values()) {
			if (g.role != Role.GUARD || g.home == null) continue;
			ServerPlayer best = null;
			double bd = 24;
			for (ServerPlayer p : real(server)) {
				if (p.isCreative() || p.distanceToSqr(Vec3.atCenterOf(g.home)) > bd * bd) continue;
				FPData.PlayerRec r = FactionManager.rec(p);
				boolean enemy = FreePlay.claims().atWarBetween(g.faction, r.faction) || (g.faction == Faction.LAW && r.wanted > 0);
				if (!enemy) continue;
				double d = Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(g.home)));
				if (d < bd) { bd = d; best = p; }
			}
			UUID want = best == null ? null : best.getUUID();
			if (Objects.equals(want, g.target)) continue;
			g.target = want;
			if (g.isBot()) {
				if (best != null) VexBridge.hunt(g.name, best.getGameProfile().name());
				else VexBridge.clearLookAt(g.name);
			} else if (body(server, g) instanceof Mob m) m.setTarget(best);
		}
	}

	/** The Don calls real hitmen when VexBot is installed. Returns how many came. */
	public int hitmen(ServerLevel level, Vec3 near, ServerPlayer target, int n) {
		if (!VexBridge.present() || FreePlay.kits().all().isEmpty()) return 0;
		int have = 0;
		for (Fighter f : fighters.values()) if (f.role == Role.HITMAN) have++;
		int made = 0;
		for (int i = 0; i < n && have + made < 4; i++) {
			double a = rnd.nextDouble() * Math.PI * 2;
			Fighter f = spawn(level, near.add(Math.cos(a) * 3, 0, Math.sin(a) * 3), 0, Role.HITMAN, FreePlay.kits().random(Kit.Category.MAFIA, rnd), Faction.MAFIA, "Hitman", target);
			if (f != null) { f.until = System.currentTimeMillis() + 3 * 60 * 1000L; made++; }
		}
		return made;
	}

	public void endHitmen(MinecraftServer server) {
		for (Fighter f : new ArrayList<>(fighters.values())) if (f.role == Role.HITMAN) remove(server, f);
	}

	/** A paid practice fight in the Colosseum against a fighter wearing the chosen kit. */
	public void startDuel(ServerPlayer p, Kit kit) {
		if (kit == null) { Txt.msg(p, "&cNo kit like that."); return; }
		if (FreePlay.wanted().jailed(p)) { Txt.msg(p, "&cNot from jail."); return; }
		for (Fighter f : fighters.values()) if (f.role == Role.DUELIST && p.getUUID().equals(f.owner)) { Txt.msg(p, "&cYou are already in a duel!"); return; }
		if (!Economy.take(p, DUEL_COST)) return;
		FPData.Spot arena = FreePlay.spots().get("arena");
		ServerLevel level = p.level();
		Vec3 botAt;
		if (arena != null) {
			level = FreePlay.spots().level(p.level().getServer(), arena);
			FreePlay.spots().teleport(p, level, new BlockPos(arena.x, arena.y, arena.z + 8));
			botAt = new Vec3(arena.x + 0.5, arena.y, arena.z - 8 + 0.5);
		} else {
			botAt = p.position().add(p.getLookAngle().multiply(10, 0, 10));
		}
		ServerLevel lv = level;
		Txt.title(p, "&5&lBOT DUEL", "&7vs &f" + kit.name);
		Later.run(30, () -> {
			Fighter f = spawn(lv, botAt, 180, Role.DUELIST, kit, null, "Duelist", p);
			if (f == null) { Economy.give(p, DUEL_COST, "duel refund"); Txt.msg(p, "&cThe duelist couldn't come. Refunded."); return; }
			f.owner = p.getUUID();
			f.until = System.currentTimeMillis() + DUEL_TIME_MS;
			Txt.msg(p, "&5Fight! &7Beat &f" + kit.name + " &7within " + Txt.time(DUEL_TIME_MS / 1000) + " to win &6" + DUEL_REWARD + " coins&7." + (VexBridge.present() ? " &8(a VexBot bot)" : ""));
		});
	}

	// ---------------------------------------------------------------- deaths
	/** Called for every death. Returns true if a fighter was involved and the normal rules shouldn't run. */
	public boolean onDeath(LivingEntity dead, Entity killer) {
		MinecraftServer server = FreePlay.server();
		if (server == null) return false;
		Fighter f = byEntity(dead);
		if (f != null) { fighterDied(server, f, killer); return true; }
		Fighter k = killer == null ? null : byEntity(killer);
		if (k != null && dead instanceof ServerPlayer victim && !isBot(victim)) { fighterWon(server, k, victim); return true; }
		return false;
	}

	private void fighterDied(MinecraftServer server, Fighter f, Entity killer) {
		ServerPlayer p = killer instanceof ServerPlayer sp && !isBot(sp) ? sp : null;
		switch (f.role) {
			case DUELIST -> {
				ServerPlayer owner = f.owner == null ? null : server.getPlayerList().getPlayer(f.owner);
				if (owner != null && owner == p) {
					Economy.give(owner, DUEL_REWARD, "won a bot duel");
					FactionManager.addPoints(owner, 10, "bot duel");
					Txt.title(owner, "&a&lYOU WIN!", "&7vs " + f.kit.name);
					Txt.all(server, "&5⚔ " + owner.getGameProfile().name() + " beat the &f" + f.kit.name + " &5kit in a bot duel!");
				}
			}
			case HUNTER -> {
				if (p != null) {
					Txt.msg(p, "&7You knocked out a LAW hunter... the LAW won't like that.");
					FreePlay.wanted().crime(p, 1, "beating a LAW hunter");
					Economy.give(p, 25, "hunter's pocket money");
				}
			}
			case HITMAN, GUARD -> { if (p != null) Economy.give(p, 20, "beat a " + f.role.name().toLowerCase(Locale.ROOT)); }
		}
		if (p != null) FreePlay.quests().progress(p, "BOT", "any", 1);
		Later.run(20, () -> remove(server, f));
	}

	private void fighterWon(MinecraftServer server, Fighter f, ServerPlayer victim) {
		switch (f.role) {
			case HUNTER -> {
				FreePlay.wanted().jail(victim, Math.max(1, FactionManager.rec(victim).wanted) * dev.kuzey.freeplay.law.WantedManager.JAIL_SECONDS_PER_STAR, "caught by a LAW hunter");
				FreePlay.data().addBank(Faction.LAW, 50);
				Txt.all(server, "&9🚔 A LAW hunter caught " + victim.getGameProfile().name() + "!");
				Later.run(20, () -> remove(server, f));
			}
			case DUELIST -> {
				if (victim.getUUID().equals(f.owner)) {
					Txt.msg(victim, "&cThe &f" + f.kit.name + " &ckit beat you. Try again with &e/duel&c!");
					Later.run(20, () -> remove(server, f));
				}
			}
			default -> { }
		}
	}

	// ---------------------------------------------------------------- every second
	public void tick(MinecraftServer server) {
		if (VexBridge.present()) { botNames.clear(); botNames.addAll(VexBridge.list()); botNames.addAll(fighters.keySet()); }
		long now = System.currentTimeMillis();
		for (Fighter f : new ArrayList<>(fighters.values())) {
			if (f.done) continue;
			LivingEntity b = body(server, f);
			if (b == null && !f.isBot()) { fighters.remove(f.name); continue; } // a kit mob that's gone
			if (f.until > 0 && now > f.until) {
				if (f.role == Role.DUELIST) {
					ServerPlayer o = f.owner == null ? null : server.getPlayerList().getPlayer(f.owner);
					if (o != null) Txt.msg(o, "&7Time's up! The duel is a draw.");
				}
				remove(server, f);
				continue;
			}
			if (f.target == null) continue;
			ServerPlayer t = server.getPlayerList().getPlayer(f.target);
			boolean stop = t == null || !t.isAlive() && f.role != Role.GUARD;
			if (f.role == Role.HUNTER && t != null) stop = FactionManager.rec(t).wanted == 0 || FreePlay.wanted().jailed(t);
			if (f.role == Role.DUELIST && t != null && !FreePlay.spots().inArena(t) && FreePlay.spots().get("arena") != null) {
				Txt.msg(t, "&7You left the arena. The duel is over.");
				stop = true;
			}
			if (stop && f.role != Role.GUARD) { remove(server, f); continue; }
			// keep them pointed at their target (VexBot may have picked someone else)
			if (t != null && server.getTickCount() % 100 == 0) {
				if (f.isBot()) VexBridge.hunt(f.name, t.getGameProfile().name());
				else if (b instanceof Mob m && m.getTarget() != t) m.setTarget(t);
			}
		}
		hunters(server);
		guards(server);
	}

	public void shutdown(MinecraftServer server) { removeAll(server); }
}
