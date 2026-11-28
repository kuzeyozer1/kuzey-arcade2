package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Fx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Throw down a cloud of smoke: you vanish and run, everyone else nearby can't see. Gets used up. */
public class SmokeBombItem extends PowerItem {
	public SmokeBombItem(Properties p) {
		super(p, 100, null, "&8Right-click: &fVanish", "Blinds everyone near you and", "makes you invisible and fast.");
	}

	@Override
	protected boolean usedUp() { return true; }

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		ServerLevel level = p.level();
		for (int i = 0; i < 6; i++) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX(), p.getY() + 0.5 + i * 0.3, p.getZ(), 20, 1.8, 0.6, 1.8, 0.01);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 80, 2, 1, 2, 0.05);
		Fx.sound(level, p.position(), SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
		var mine = FactionManager.of(p);
		for (LivingEntity e : Fx.near(level, p.position(), 5, p)) {
			if (e instanceof ServerPlayer o && mine.real() && FactionManager.of(o) == mine) continue;
			e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0));
		}
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, false, false, true));
		p.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, false, false, true));
		return true;
	}
}
