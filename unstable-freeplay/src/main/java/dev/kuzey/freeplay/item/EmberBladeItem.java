package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Fx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Cindercrest's sword. Hits set things on fire; right-click sends a wave of fire forward. */
public class EmberBladeItem extends PowerItem {
	public EmberBladeItem(Properties p) {
		super(p, 160, Faction.CINDERCREST, "Hits set enemies on fire.", "&6Right-click: &fEmber Wave", "A cone of fire in front of you.");
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		int secs = attacker instanceof ServerPlayer sp && FactionManager.of(sp) == Faction.CINDERCREST ? 5 : 3;
		target.igniteForSeconds(secs);
		if (target.level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1, target.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		ServerLevel level = p.level();
		Vec3 look = p.getLookAngle().normalize();
		Vec3 eye = p.getEyePosition();
		for (int step = 1; step <= 8; step++) {
			Vec3 at = eye.add(look.scale(step));
			level.sendParticles(ParticleTypes.FLAME, at.x, at.y - 0.4, at.z, 6 + step * 2, 0.15 * step, 0.2, 0.15 * step, 0.01);
			if (step % 2 == 0) level.sendParticles(ParticleTypes.LAVA, at.x, at.y - 0.4, at.z, 1, 0.2, 0.1, 0.2, 0);
		}
		int hit = 0;
		for (LivingEntity e : Fx.inCone(p, 8, 0.75)) {
			e.hurtServer(level, p.damageSources().playerAttack(p), 6f);
			e.igniteForSeconds(4);
			Fx.push(e, look, 0.6);
			hit++;
		}
		Fx.sound(level, p.position(), SoundEvents.BLAZE_SHOOT, 1f, 0.8f);
		if (hit > 0) Fx.sound(level, p.position(), SoundEvents.FIRECHARGE_USE, 1f, 0.7f);
		return true;
	}
}
