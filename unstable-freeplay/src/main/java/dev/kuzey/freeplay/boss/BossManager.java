package dev.kuzey.freeplay.boss;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Spawns the bosses, runs their powers, shows their boss bars and hands out rewards.
 * Bosses are normal mobs with a tag, so they survive a restart: on the next start the manager finds them again.
 */
public class BossManager {
	public static final String TAG = "usmp_boss";
	public static final String MINION = "usmp_minion";
	/** The world boss event: The Unstable wakes up by itself every so often when enough people are online. */
	public static final long WORLD_EVENT_EVERY_MS = 90 * 60 * 1000L;
	public static final int WORLD_EVENT_MIN_PLAYERS = 2;

	/** A boss that is alive right now. */
	public static final class Active {
		final BossType type;
		final Mob mob;
		final ServerBossEvent bar;
		final Map<UUID, Float> damage = new HashMap<>();
		int phase = 1;
		int ticks;
		int lonelyTicks;
		final Map<String, Integer> timers = new HashMap<>();

		Active(BossType type, Mob mob) {
			this.type = type;
			this.mob = mob;
			this.bar = new ServerBossEvent(Component.literal(Txt.c(type.title)), type.color, BossEvent.BossBarOverlay.NOTCHED_10);
			if (type == BossType.UNSTABLE) { bar.setDarkenScreen(true); bar.setCreateWorldFog(true); }
		}

		boolean ready(String power, int every) {
			int left = timers.getOrDefault(power, every / 2);
			if (left > 0) { timers.put(power, left - 1); return false; }
			timers.put(power, every);
			return true;
		}
	}

	private final Map<UUID, Active> active = new LinkedHashMap<>();
	private long nextWorldEvent = System.currentTimeMillis() + WORLD_EVENT_EVERY_MS;

	public Collection<Active> active() { return active.values(); }

	public boolean alive(BossType t) {
		for (Active a : active.values()) if (a.type == t) return true;
		return false;
	}

	public boolean isBoss(Entity e) { return e.getTags().contains(TAG); }

	// ---------------- spawning ----------------
	public Mob spawn(BossType type, ServerLevel level, BlockPos pos) {
		Mob mob = type.entity.create(level, EntitySpawnReason.COMMAND);
		if (mob == null) return null;
		mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		setup(type, mob);
		level.addFreshEntity(mob);
		adopt(type, mob);
		mob.setHealth(mob.getMaxHealth());

		Vec3 at = mob.position();
		Fx.sphere(level, at.add(0, 2, 0), 4, ParticleTypes.SOUL_FIRE_FLAME, 150);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 1, at.z, 1, 0, 0, 0, 0);
		Fx.sound(level, at, type == BossType.UNSTABLE ? SoundEvents.WITHER_SPAWN : SoundEvents.ENDER_DRAGON_GROWL, 3f, 0.8f);
		for (ServerPlayer p : level.players()) if (p.distanceTo(mob) < 80) Txt.title(p, type.title, "&7has appeared!");
		Txt.all(level.getServer(), "&c☠ " + type.title + " &chas appeared" + near(level, pos) + "!");
		return mob;
	}

	private String near(ServerLevel level, BlockPos pos) {
		String s = FreePlay.spots().spotAt(level, pos);
		return s != null ? " at the " + FreePlay.spots().niceName(s) : " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void attr(Mob m, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
		AttributeInstance i = m.getAttribute(a);
		if (i != null) i.setBaseValue(v);
	}

	private void setup(BossType type, Mob mob) {
		attr(mob, Attributes.MAX_HEALTH, type.health);
		attr(mob, Attributes.SCALE, type.scale);
		attr(mob, Attributes.ATTACK_DAMAGE, type.damage);
		attr(mob, Attributes.ARMOR, type.armor);
		attr(mob, Attributes.MOVEMENT_SPEED, type.speed);
		attr(mob, Attributes.KNOCKBACK_RESISTANCE, 0.9);
		attr(mob, Attributes.FOLLOW_RANGE, 48);
		attr(mob, Attributes.STEP_HEIGHT, 1.5);
		mob.setPersistenceRequired();
		mob.setCustomName(Component.literal(Txt.c(type.title)));
		mob.setCustomNameVisible(true);
		mob.addTag(TAG);
		mob.addTag(type.tag());
		switch (type) {
			case EMBER_TYRANT -> {
				equip(mob, EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
				equip(mob, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
			}
			case ENFORCER -> {
				equip(mob, EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
				equip(mob, EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				equip(mob, EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			}
			case DON -> {
				equip(mob, EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_AXE));
				equip(mob, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				equip(mob, EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
				if (mob instanceof AbstractPiglin pig) pig.setImmuneToZombification(true);
			}
			case UNSTABLE -> {
				equip(mob, EquipmentSlot.HEAD, new ItemStack(Items.CRYING_OBSIDIAN));
				equip(mob, EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_AXE));
				mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
			}
		}
	}

	private static void equip(Mob m, EquipmentSlot slot, ItemStack s) {
		m.setItemSlot(slot, s);
		m.setDropChance(slot, 0f);
	}

	private void adopt(BossType type, Mob mob) {
		Active a = new Active(type, mob);
		active.put(mob.getUUID(), a);
	}

	/** Use a sigil. Checks the place first. */
	public boolean summonWithSigil(ServerPlayer p, BossType type) {
		if (alive(type)) { Txt.msg(p, type.title + " &cis already awake somewhere!"); return false; }
		ServerLevel level = p.level();
		FPData.Spot arena = FreePlay.spots().get("arena");
		if (arena != null && !FreePlay.spots().inArena(p) && !p.isCreative()) {
			Txt.msg(p, "&cSigils only work in the &5Boss Colosseum&c. &7(/freeplay warp arena)");
			return false;
		}
		if (FreePlay.spots().safeAt(level, p.blockPosition())) { Txt.msg(p, "&cNot in a safe zone!"); return false; }
		BlockPos at = arena != null && FreePlay.spots().inArena(p) ? FreePlay.spots().pos(arena) : p.blockPosition().relative(p.getDirection(), 6);
		countdown(level, at, type, p.getGameProfile().name());
		return true;
	}

	/** Three seconds of rumbling and particles, then the boss. */
	public void countdown(ServerLevel level, BlockPos at, BossType type, String who) {
		Vec3 c = Vec3.atBottomCenterOf(at);
		Txt.all(level.getServer(), "&5✦ " + (who == null ? "The ground shakes..." : who + " used a sigil...") + " " + type.title + " &5is coming!");
		for (int i = 0; i < 3; i++) {
			int n = 3 - i;
			Later.run(i * 20 + 1, () -> {
				Fx.ring(level, c.add(0, 0.2, 0), 2 + n, ParticleTypes.WITCH, 40);
				Fx.sound(level, c, SoundEvents.BEACON_ACTIVATE, 2f, 0.5f + n * 0.2f);
				for (ServerPlayer p : level.players()) if (p.position().distanceTo(c) < 48) Txt.title(p, "&5" + n, "");
			});
		}
		Later.run(62, () -> spawn(type, level, at));
	}

	// ---------------- ticking ----------------
	public void tick(MinecraftServer server) {
		if (server.getTickCount() % 100 == 0) findLost(server);
		Iterator<Map.Entry<UUID, Active>> it = active.entrySet().iterator();
		while (it.hasNext()) {
			Active a = it.next().getValue();
			if (!a.mob.isAlive() || a.mob.isRemoved()) {
				a.bar.removeAllPlayers();
				it.remove();
				continue;
			}
			a.ticks++;
			tickBar(a);
			if (!(a.mob.level() instanceof ServerLevel level)) continue;
			ServerPlayer target = target(a, level);
			if (target == null) {
				if (++a.lonelyTicks > 20 * 120) { // nobody came for 2 minutes: it goes back to sleep
					Txt.all(server, a.type.title + " &7got bored and left.");
					a.bar.removeAllPlayers();
					a.mob.discard();
					it.remove();
				}
				continue;
			}
			a.lonelyTicks = 0;
			if (a.mob.getTarget() != target) a.mob.setTarget(target);
			checkPhase(a, level);
			try { powers(a, level, target); } catch (Exception e) { FreePlay.LOG.error("Boss power failed", e); }
		}
		if (System.currentTimeMillis() > nextWorldEvent) worldEvent(server);
	}

	private void tickBar(Active a) {
		a.bar.setProgress(Math.max(0f, a.mob.getHealth() / a.mob.getMaxHealth()));
		Set<ServerPlayer> want = new HashSet<>();
		if (a.mob.level() instanceof ServerLevel l) for (ServerPlayer p : l.players()) if (p.distanceTo(a.mob) < 64) want.add(p);
		for (ServerPlayer p : new ArrayList<>(a.bar.getPlayers())) if (!want.contains(p)) a.bar.removePlayer(p);
		for (ServerPlayer p : want) if (!a.bar.getPlayers().contains(p)) a.bar.addPlayer(p);
	}

	private ServerPlayer target(Active a, ServerLevel level) {
		ServerPlayer best = null;
		double bd = 40;
		for (ServerPlayer p : level.players()) {
			if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
			double d = p.distanceTo(a.mob);
			if (d < bd) { bd = d; best = p; }
		}
		return best;
	}

	private void checkPhase(Active a, ServerLevel level) {
		float hp = a.mob.getHealth() / a.mob.getMaxHealth();
		int want = hp < 0.2f && a.type == BossType.UNSTABLE ? 3 : hp < 0.5f ? 2 : 1;
		if (want <= a.phase) return;
		a.phase = want;
		Vec3 c = a.mob.position();
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 1, 0, 0, 0, 0);
		Fx.sound(level, c, SoundEvents.ENDER_DRAGON_GROWL, 3f, 1.2f);
		String msg = switch (a.type) {
			case EMBER_TYRANT -> "&6The Tyrant's armour melts away. It burns brighter!";
			case ENFORCER -> "&9\"Backup! I need backup!\"";
			case DON -> "&4\"You think you can rob ME?\"";
			case UNSTABLE -> a.phase == 2 ? "&5THE UNSTABLE IS ANGRY." : "&d&lTHE UNSTABLE IS BREAKING APART!";
		};
		for (ServerPlayer p : level.players()) if (p.distanceTo(a.mob) < 64) Txt.title(p, a.type.title, msg);
		a.bar.setOverlay(BossEvent.BossBarOverlay.NOTCHED_20);
		if (a.phase >= 2) {
			attr(a.mob, Attributes.MOVEMENT_SPEED, a.type.speed * 1.25);
			attr(a.mob, Attributes.ATTACK_DAMAGE, a.type.damage * 1.3);
			if (a.type == BossType.UNSTABLE) attr(a.mob, Attributes.SCALE, a.type.scale * 1.15);
		}
	}

	// ---------------- powers ----------------
	private void powers(Active a, ServerLevel level, ServerPlayer target) {
		switch (a.type) {
			case EMBER_TYRANT -> {
				if (a.ready("ring", 140)) fireRing(a, level);
				if (a.ready("meteor", a.phase == 2 ? 120 : 200)) meteors(a, level, 3 + a.phase * 2);
				if (a.phase == 2 && a.ready("guards", 500)) minions(a, level, EntityType.BLAZE, 2, "&6Ember Guard");
				if (a.ticks % 10 == 0) level.sendParticles(ParticleTypes.FLAME, a.mob.getX(), a.mob.getY() + 2, a.mob.getZ(), 6, 0.6, 1.2, 0.6, 0.02);
			}
			case ENFORCER -> {
				if (a.ready("charge", 120)) charge(a, level, target);
				if (a.ready("lockdown", 260)) lockdown(a, level);
				if (a.phase == 2 && a.ready("deputies", 460)) minions(a, level, EntityType.PILLAGER, 3, "&9Deputy");
			}
			case DON -> {
				if (a.ready("hitmen", a.phase == 2 ? 360 : 500) && FreePlay.bots().hitmen(level, a.mob.position(), target, 2) == 0) minions(a, level, EntityType.VINDICATOR, 2, "&4Hitman");
				if (a.ready("gold", 180)) goldRain(a, level);
				if (a.ready("vanish", 240)) vanish(a, level, target);
				if (a.ticks % 12 == 0) level.sendParticles(ParticleTypes.WAX_ON, a.mob.getX(), a.mob.getY() + 2, a.mob.getZ(), 3, 0.5, 1, 0.5, 0);
			}
			case UNSTABLE -> {
				if (a.ready("shock", a.phase >= 2 ? 120 : 180)) shockwave(a, level);
				if (a.ready("pull", 300)) voidPull(a, level);
				if (a.ready("storm", a.phase >= 2 ? 140 : 220)) storm(a, level, 2 + a.phase * 2);
				if (a.ready("minions", 420)) minions(a, level, EntityType.VEX, 2 + a.phase, "&5Shard");
				if (a.phase == 3 && a.ready("blink", 100)) blink(a, level, target);
				if (a.ticks % 5 == 0) level.sendParticles(ParticleTypes.REVERSE_PORTAL, a.mob.getX(), a.mob.getY() + 4, a.mob.getZ(), 10, 1.5, 3, 1.5, 0.05);
			}
		}
	}

	private List<ServerPlayer> playersNear(Active a, ServerLevel level, double r) {
		List<ServerPlayer> out = new ArrayList<>();
		for (ServerPlayer p : level.players()) if (!p.isCreative() && !p.isSpectator() && p.distanceTo(a.mob) <= r) out.add(p);
		return out;
	}

	private void hurt(Active a, ServerLevel level, LivingEntity e, float dmg) {
		e.hurtServer(level, a.mob.damageSources().mobAttack(a.mob), dmg);
		if (a.type == BossType.DON && a.phase == 2 && e instanceof ServerPlayer p) {
			FPData.PlayerRec r = FactionManager.rec(p);
			int steal = Math.min(r.coins, 5);
			if (steal > 0) { r.coins -= steal; Txt.bar(p, "&4The Don took " + steal + " of your coins!"); }
		}
	}

	private void fireRing(Active a, ServerLevel level) {
		Vec3 c = a.mob.position();
		for (double r = 1; r <= 7; r += 1.5) Fx.ring(level, c.add(0, 0.3, 0), r, ParticleTypes.FLAME, (int) (r * 10));
		Fx.sound(level, c, SoundEvents.BLAZE_SHOOT, 2f, 0.6f);
		for (ServerPlayer p : playersNear(a, level, 7)) { hurt(a, level, p, 6); p.igniteForSeconds(4); Fx.pushAway(p, c, 0.9); }
	}

	/** Warning circles first, then they land 1.5 seconds later. Move! */
	private void meteors(Active a, ServerLevel level, int n) {
		List<ServerPlayer> ps = playersNear(a, level, 32);
		if (ps.isEmpty()) return;
		for (int i = 0; i < n; i++) {
			ServerPlayer p = ps.get(level.getRandom().nextInt(ps.size()));
			Vec3 at = p.position().add(level.getRandom().nextGaussian() * 2.5, 0, level.getRandom().nextGaussian() * 2.5);
			Fx.ring(level, at.add(0, 0.15, 0), 2, ParticleTypes.SMALL_FLAME, 24);
			Later.run(30 + i * 4, () -> {
				Fx.line(level, at.add(0, 14, 0), at, ParticleTypes.LAVA, 1.2);
				level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 2, 0.5, 0.2, 0.5, 0);
				Fx.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.2f);
				for (ServerPlayer o : level.players()) if (o.position().distanceTo(at) < 2.5 && !o.isCreative()) { hurt(a, level, o, 8); o.igniteForSeconds(3); }
			});
		}
	}

	private void minions(Active a, ServerLevel level, EntityType<? extends Mob> type, int n, String name) {
		int have = 0;
		for (Entity e : level.getEntities((Entity) null, a.mob.getBoundingBox().inflate(40), e -> e.getTags().contains(MINION))) have++;
		if (have >= 6) return;
		for (int i = 0; i < n; i++) {
			Mob m = type.create(level, EntitySpawnReason.MOB_SUMMONED);
			if (m == null) continue;
			double ang = level.getRandom().nextDouble() * Math.PI * 2;
			m.snapTo(a.mob.getX() + Math.cos(ang) * 3, a.mob.getY() + (type == EntityType.VEX || type == EntityType.BLAZE ? 2 : 0), a.mob.getZ() + Math.sin(ang) * 3, 0, 0);
			m.setCustomName(Component.literal(Txt.c(name)));
			m.addTag(MINION);
			if (type == EntityType.PILLAGER) equip(m, EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
			if (type == EntityType.VINDICATOR) equip(m, EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
			level.addFreshEntity(m);
			ServerPlayer t = target(a, level);
			if (t != null) m.setTarget(t);
			level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 1, m.getZ(), 15, 0.3, 0.5, 0.3, 0.05);
		}
		Fx.sound(level, a.mob.position(), SoundEvents.EVOKER_PREPARE_SUMMON, 2f, 1f);
	}

	private void charge(Active a, ServerLevel level, ServerPlayer target) {
		Vec3 dir = target.position().subtract(a.mob.position());
		if (dir.length() > 20 || dir.length() < 3) return;
		Fx.sound(level, a.mob.position(), SoundEvents.RAVAGER_ROAR, 2f, 1.2f);
		Vec3 d = dir.normalize();
		a.mob.setDeltaMovement(d.x * 2.2, 0.35, d.z * 2.2);
		a.mob.hurtMarked = true;
		Later.run(12, () -> {
			if (!a.mob.isAlive()) return;
			level.sendParticles(ParticleTypes.CLOUD, a.mob.getX(), a.mob.getY() + 0.5, a.mob.getZ(), 20, 1, 0.3, 1, 0.05);
			for (ServerPlayer p : playersNear(a, level, 3.5)) { hurt(a, level, p, 9); Fx.push(p, d, 1.8); }
		});
	}

	private void lockdown(Active a, ServerLevel level) {
		Vec3 c = a.mob.position();
		Fx.ring(level, c.add(0, 0.5, 0), 10, ParticleTypes.ELECTRIC_SPARK, 80);
		Fx.sound(level, c, SoundEvents.IRON_DOOR_CLOSE, 2f, 0.5f);
		for (ServerPlayer p : playersNear(a, level, 10)) {
			p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2));
			p.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 80, 1));
			Txt.bar(p, "&9&lLOCKDOWN! &7You're slowed.");
		}
	}

	private void goldRain(Active a, ServerLevel level) {
		Fx.sound(level, a.mob.position(), SoundEvents.PIGLIN_BRUTE_ANGRY, 2f, 0.8f);
		for (ServerPlayer p : playersNear(a, level, 24)) {
			Vec3 at = p.position();
			level.sendParticles(ParticleTypes.WAX_OFF, at.x, at.y + 0.1, at.z, 30, 1.2, 0, 1.2, 0);
			Later.run(25, () -> {
				level.sendParticles(ParticleTypes.FALLING_NECTAR, at.x, at.y + 6, at.z, 60, 1.2, 1, 1.2, 0);
				Fx.sound(level, at, SoundEvents.ANVIL_LAND, 0.8f, 1.6f);
				for (ServerPlayer o : level.players()) if (o.position().distanceTo(at) < 2.2 && !o.isCreative()) hurt(a, level, o, 7);
			});
		}
	}

	private void vanish(Active a, ServerLevel level, ServerPlayer target) {
		Vec3 from = a.mob.position();
		level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 1, from.z, 50, 0.8, 1, 0.8, 0.03);
		a.mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false));
		Vec3 behind = target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(2));
		Later.run(30, () -> {
			if (!a.mob.isAlive()) return;
			a.mob.teleportTo(level, behind.x, behind.y, behind.z, EnumSet.noneOf(Relative.class), target.getYRot(), 0, true);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, behind.x, behind.y + 1, behind.z, 30, 0.5, 1, 0.5, 0.03);
			Fx.sound(level, behind, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.6f);
		});
	}

	private void shockwave(Active a, ServerLevel level) {
		Vec3 c = a.mob.position();
		Fx.sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 3f, 0.7f);
		for (int i = 0; i < 6; i++) {
			int r = 2 + i * 2;
			Later.run(i * 2 + 1, () -> Fx.ring(level, c.add(0, 0.3, 0), r, ParticleTypes.SONIC_BOOM, r * 3));
		}
		for (ServerPlayer p : playersNear(a, level, 12)) { hurt(a, level, p, 10); Fx.pushAway(p, c, 2.2); }
	}

	private void voidPull(Active a, ServerLevel level) {
		Vec3 c = a.mob.position();
		Fx.sphere(level, c.add(0, 3, 0), 6, ParticleTypes.PORTAL, 200);
		Fx.sound(level, c, SoundEvents.PORTAL_TRIGGER, 2f, 0.5f);
		for (ServerPlayer p : playersNear(a, level, 22)) {
			Vec3 d = c.subtract(p.position()).normalize();
			p.push(d.x * 1.6, 0.4, d.z * 1.6);
			p.hurtMarked = true;
			p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0));
			Txt.bar(p, "&5You're being pulled in!");
		}
	}

	private void storm(Active a, ServerLevel level, int n) {
		List<ServerPlayer> ps = playersNear(a, level, 30);
		if (ps.isEmpty()) return;
		for (int i = 0; i < n; i++) {
			ServerPlayer p = ps.get(level.getRandom().nextInt(ps.size()));
			Vec3 at = p.position().add(level.getRandom().nextGaussian() * 2, 0, level.getRandom().nextGaussian() * 2);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.2, at.z, 30, 1, 0, 1, 0);
			Later.run(20 + i * 5, () -> {
				LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
				if (bolt != null) { bolt.snapTo(at.x, at.y, at.z, 0, 0); bolt.setVisualOnly(true); level.addFreshEntity(bolt); }
				for (ServerPlayer o : level.players()) if (o.position().distanceTo(at) < 2.5 && !o.isCreative()) hurt(a, level, o, 9);
			});
		}
	}

	private void blink(Active a, ServerLevel level, ServerPlayer target) {
		Vec3 to = target.position().add(level.getRandom().nextGaussian() * 6, 0, level.getRandom().nextGaussian() * 6);
		BlockPos stand = dev.kuzey.freeplay.build.SpotManager.safeStand(level, BlockPos.containing(to));
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, a.mob.getX(), a.mob.getY() + 3, a.mob.getZ(), 80, 1, 3, 1, 0.2);
		a.mob.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, EnumSet.noneOf(Relative.class), a.mob.getYRot(), 0, true);
		Fx.sound(level, a.mob.position(), SoundEvents.SHULKER_TELEPORT, 2f, 0.5f);
	}

	// ---------------- damage, death and rewards ----------------
	/** Remember who hit the boss, so everyone who helped gets a reward. */
	public void onDamaged(LivingEntity e, net.minecraft.world.damagesource.DamageSource src, float amount) {
		Active a = active.get(e.getUUID());
		if (a == null) return;
		if (src.getEntity() instanceof ServerPlayer p) a.damage.merge(p.getUUID(), amount, Float::sum);
	}

	public void onDeath(LivingEntity e) {
		Active a = active.remove(e.getUUID());
		if (a == null) return;
		a.bar.removeAllPlayers();
		if (!(e.level() instanceof ServerLevel level)) return;
		MinecraftServer server = level.getServer();
		Vec3 c = e.position();
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 2, 1, 1, 1, 0);
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y + 2, c.z, 200, 1.5, 2, 1.5, 0.4);
		Fx.sound(level, c, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 3f, 1f);

		float total = 0;
		for (float f : a.damage.values()) total += f;
		List<String> names = new ArrayList<>();
		for (Map.Entry<UUID, Float> d : a.damage.entrySet()) {
			ServerPlayer p = server.getPlayerList().getPlayer(d.getKey());
			if (p == null) continue;
			double share = total > 0 ? d.getValue() / total : 1;
			int coins = (int) Math.round(a.type.coins * (0.4 + 0.6 * share)); // everyone who helped gets at least 40%
			Economy.give(p, coins, "beating " + Txt.c(a.type.title).replaceAll("§.", ""));
			FactionManager.addPoints(p, a.type.points, "boss");
			FPData.PlayerRec r = FactionManager.rec(p);
			r.bossKills++;
			FreePlay.quests().progress(p, "BOSS", a.type.id(), 1);
			FreePlay.quests().progress(p, "BOSS", "any", 1);
			Txt.title(p, "&a&lVICTORY!", a.type.title + " &7is beaten");
			names.add(p.getGameProfile().name());
		}
		drops(a.type, level, c);
		if (a.type == BossType.DON) FreePlay.bots().endHitmen(server);
		for (Entity m : level.getEntities((Entity) null, e.getBoundingBox().inflate(48), x -> x.getTags().contains(MINION))) m.discard();
		Txt.all(server, "&a⚔ " + a.type.title + " &awas beaten" + (names.isEmpty() ? "" : " by &f" + String.join(", ", names)) + "&a!");
		FreePlay.data().markDirty();
	}

	private void drops(BossType t, ServerLevel level, Vec3 c) {
		var rnd = level.getRandom();
		List<ItemStack> out = new ArrayList<>();
		switch (t) {
			case EMBER_TYRANT -> {
				out.add(new ItemStack(ModItems.CINDER_SHARD, 2 + rnd.nextInt(2)));
				if (rnd.nextFloat() < 0.3f) out.add(new ItemStack(ModItems.EMBER_BLADE));
				out.add(new ItemStack(ModItems.EMBER_FLASK, 2));
			}
			case ENFORCER -> {
				out.add(new ItemStack(rnd.nextBoolean() ? ModItems.LAW_BATON : ModItems.HANDCUFFS));
				if (rnd.nextFloat() < 0.25f) out.add(new ItemStack(ModItems.RALLY_HORN));
				out.add(new ItemStack(Items.IRON_BLOCK, 3));
			}
			case DON -> {
				out.add(new ItemStack(ModItems.COIN_BAG, 2 + rnd.nextInt(2)));
				if (rnd.nextFloat() < 0.3f) out.add(new ItemStack(ModItems.SHADOW_DAGGER));
				out.add(new ItemStack(ModItems.SMOKE_BOMB, 4));
			}
			case UNSTABLE -> {
				out.add(new ItemStack(ModItems.UNSTABLE_CORE));
				out.add(new ItemStack(ModItems.COIN_BAG, 5));
				out.add(new ItemStack(Items.NETHERITE_INGOT));
				out.add(new ItemStack(Items.DIAMOND, 8));
			}
		}
		for (ItemStack s : out) {
			var item = new net.minecraft.world.entity.item.ItemEntity(level, c.x, c.y + 1, c.z, s);
			item.setDeltaMovement(rnd.nextGaussian() * 0.15, 0.4, rnd.nextGaussian() * 0.15);
			item.setGlowingTag(true);
			level.addFreshEntity(item);
		}
	}

	/** After a restart (or a chunk reload) a boss exists without a boss bar: pick it up again. */
	private void findLost(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels())
			for (Entity e : level.getAllEntities()) {
				if (e == null || !isBoss(e) || active.containsKey(e.getUUID()) || !(e instanceof Mob m) || !m.isAlive()) continue;
				for (BossType t : BossType.values()) if (e.getTags().contains(t.tag())) { adopt(t, m); break; }
			}
	}

	public int killAll(MinecraftServer server) {
		int n = 0;
		for (Active a : active.values()) { a.bar.removeAllPlayers(); a.mob.discard(); n++; }
		active.clear();
		return n;
	}

	public void shutdown() {
		for (Active a : active.values()) a.bar.removeAllPlayers();
		active.clear();
	}

	// ---------------- world boss event ----------------
	private void worldEvent(MinecraftServer server) {
		nextWorldEvent = System.currentTimeMillis() + WORLD_EVENT_EVERY_MS;
		if (!FreePlay.data().worldBossEvents) return;
		if (server.getPlayerList().getPlayerCount() < WORLD_EVENT_MIN_PLAYERS || alive(BossType.UNSTABLE)) return;
		FPData.Spot arena = FreePlay.spots().get("arena");
		ServerLevel level = arena != null ? FreePlay.spots().level(server, arena) : server.overworld();
		BlockPos at = arena != null ? FreePlay.spots().pos(arena) : level.getRespawnData().pos().offset(40, 0, 40);
		at = dev.kuzey.freeplay.build.SpotManager.safeStand(level, at);
		Txt.all(server, "&5&l⚠ WORLD BOSS! &dThe Unstable is waking up" + near(level, at) + ". Everyone, get ready!");
		countdown(level, at, BossType.UNSTABLE, null);
	}

	public long nextWorldEventIn() { return Math.max(0, (nextWorldEvent - System.currentTimeMillis()) / 1000); }

	public void forceWorldEventSoon() { nextWorldEvent = System.currentTimeMillis() + 5000; }

	// ---------------- menu ----------------
	public void openMenu(ServerPlayer p) {
		Menu.open(p, "&5&lBosses", 4, b -> {
			int[] at = {10, 12, 14, 16};
			BossType[] ts = BossType.values();
			for (int i = 0; i < ts.length; i++) {
				BossType t = ts[i];
				List<String> lore = new ArrayList<>();
				lore.add("Health: &c" + (int) t.health + " &7· Size: &f" + t.scale + "x");
				lore.add("");
				for (String pw : t.powers) lore.add("&e• &7" + pw);
				lore.add("");
				lore.add("&6Reward: " + t.coins + " coins + " + t.points + " points");
				lore.add(t.hint);
				lore.add("");
				lore.add(alive(t) ? "&c&lAWAKE RIGHT NOW!" : "&8Sleeping. Use its sigil to wake it.");
				b.set(at[i], Icon.of(icon(t)).name(t.title).lore(lore).glow(alive(t)).build());
			}
			b.set(22, Icon.of(Items.CLOCK).name("&dWorld boss").lore("The Unstable wakes up by itself", "every 90 minutes when " + WORLD_EVENT_MIN_PLAYERS + "+ players", "are online.", "Next try in: &f" + Txt.time(nextWorldEventIn())).build());
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}

	private static net.minecraft.world.item.Item icon(BossType t) {
		return switch (t) {
			case EMBER_TYRANT -> ModItems.TYRANT_SIGIL;
			case ENFORCER -> ModItems.ENFORCER_SIGIL;
			case DON -> ModItems.DON_SIGIL;
			case UNSTABLE -> ModItems.UNSTABLE_SIGIL;
		};
	}
}
