package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.util.Fx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/** A quick drink: heals 6 hearts, puts out fire and protects from fire for 30 seconds. */
public class EmberFlaskItem extends PowerItem {
	public EmberFlaskItem(Properties p) {
		super(p, 200, null, "&cRight-click: &fDrink", "Heals 6 hearts and stops fire.");
	}

	@Override
	protected boolean usedUp() { return true; }

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		p.heal(12f);
		p.clearFire();
		p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
		p.level().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 2, p.getZ(), 6, 0.4, 0.2, 0.4, 0);
		Fx.sound(p.level(), p.position(), SoundEvents.GENERIC_DRINK.value(), 1f, 1f);
		return true;
	}
}
