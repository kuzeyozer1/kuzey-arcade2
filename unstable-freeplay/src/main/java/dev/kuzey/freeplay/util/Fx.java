package dev.kuzey.freeplay.util;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Effects shared by items and bosses: particle shapes, sounds, finding targets, knockback. */
public final class Fx {
	private Fx() {}

	public static void sound(ServerLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
	}

	public static void ring(ServerLevel level, Vec3 c, double radius, ParticleOptions p, int points) {
		for (int i = 0; i < points; i++) {
			double a = Math.PI * 2 * i / points;
			level.sendParticles(p, c.x + Math.cos(a) * radius, c.y, c.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	public static void sphere(ServerLevel level, Vec3 c, double radius, ParticleOptions p, int points) {
		for (int i = 0; i < points; i++) {
			double u = Math.random() * 2 - 1, a = Math.random() * Math.PI * 2, s = Math.sqrt(1 - u * u);
			level.sendParticles(p, c.x + Math.cos(a) * s * radius, c.y + u * radius, c.z + Math.sin(a) * s * radius, 1, 0, 0, 0, 0);
		}
	}

	public static void line(ServerLevel level, Vec3 from, Vec3 to, ParticleOptions p, double gap) {
		Vec3 d = to.subtract(from);
		double len = d.length();
		Vec3 step = d.normalize().scale(gap);
		Vec3 at = from;
		for (double t = 0; t < len; t += gap) { level.sendParticles(p, at.x, at.y, at.z, 1, 0, 0, 0, 0); at = at.add(step); }
	}

	/** Living things near a point, not counting the one to skip. */
	public static List<LivingEntity> near(ServerLevel level, Vec3 c, double r, Entity skip) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r)))
			if (e != skip && e.isAlive() && e.position().distanceTo(c) <= r && !dev.kuzey.freeplay.npc.Npcs.isNpc(e)) out.add(e);
		return out;
	}

	/** Living things in front of the player. dot = how wide the cone is (1 = a thin line, 0 = half the world). */
	public static List<LivingEntity> inCone(ServerPlayer p, double range, double dot) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : near(p.level(), eye, range, p)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			if (to.length() < 0.01 || to.normalize().dot(look) >= dot) out.add(e);
		}
		return out;
	}

	/** The living thing the player is looking at, within range. */
	public static LivingEntity looking(ServerPlayer p, double range) {
		LivingEntity best = null;
		double bd = 0.96;
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
		for (LivingEntity e : near(p.level(), eye, range, p)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye).normalize();
			double d = to.dot(look);
			if (d > bd && p.hasLineOfSight(e)) { bd = d; best = e; }
		}
		return best;
	}

	public static void push(Entity e, Vec3 dir, double strength) {
		Vec3 d = new Vec3(dir.x, 0, dir.z);
		if (d.lengthSqr() < 1e-4) return;
		d = d.normalize().scale(strength);
		e.push(d.x, 0.25 + strength * 0.2, d.z);
		e.hurtMarked = true;
	}

	public static void pushAway(Entity e, Vec3 from, double strength) { push(e, e.position().subtract(from), strength); }
}
