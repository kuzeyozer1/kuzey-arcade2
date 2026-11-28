package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The heart of The Unstable. While you carry it you are a bit faster at mining.
 * Right-click for an Unstable Surge: a blast that throws enemies back and gives you a random strong power.
 */
public class UnstableCoreItem extends PowerItem {
	private static final List<Holder<MobEffect>> SURGES = List.of(MobEffects.STRENGTH, MobEffects.SPEED, MobEffects.RESISTANCE, MobEffects.REGENERATION, MobEffects.JUMP_BOOST, MobEffects.ABSORPTION);
	private static final String[] NAMES = {"Strength", "Speed", "Resistance", "Regeneration", "Jump Boost", "Absorption"};

	public UnstableCoreItem(Properties p) {
		super(p, 600, null, "&5Dropped by The Unstable.", "Carrying it gives Haste.", "&dRight-click: &fUnstable Surge", "Blasts enemies away and gives", "you a random power.");
	}

	@Override
	public boolean isFoil(ItemStack stack) { return true; }

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
		if (owner instanceof ServerPlayer p && level.getGameTime() % 40 == 0) p.addEffect(new MobEffectInstance(MobEffects.HASTE, 60, 0, true, false, true));
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		ServerLevel level = p.level();
		Fx.sphere(level, p.position().add(0, 1, 0), 4, ParticleTypes.REVERSE_PORTAL, 120);
		Fx.ring(level, p.position().add(0, 0.2, 0), 5, ParticleTypes.WITCH, 40);
		level.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 1, 0, 0, 0, 0);
		Fx.sound(level, p.position(), SoundEvents.GENERIC_EXPLODE.value(), 0.8f, 1.4f);
		for (LivingEntity e : Fx.near(level, p.position(), 6, p)) {
			Fx.pushAway(e, p.position(), 1.6);
			e.hurtServer(level, p.damageSources().indirectMagic(p, p), 4f);
		}
		int i = level.getRandom().nextInt(SURGES.size());
		p.addEffect(new MobEffectInstance(SURGES.get(i), 300, 1));
		Txt.title(p, "&5&lUNSTABLE SURGE", "&d" + NAMES[i] + " II");
		return true;
	}
}
