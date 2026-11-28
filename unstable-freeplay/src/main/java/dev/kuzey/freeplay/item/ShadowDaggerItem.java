package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** The Mafia's dagger: right-click blinks you behind whoever you're looking at. Hits from behind do extra damage. */
public class ShadowDaggerItem extends PowerItem {
	public ShadowDaggerItem(Properties p) {
		super(p, 200, Faction.MAFIA, "Hits from behind do +4 damage.", "&4Right-click: &fShadow Step", "Blink behind the target you look at.");
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		Vec3 facing = Vec3.directionFromRotation(0, target.getYRot());
		Vec3 toAttacker = attacker.position().subtract(target.position()).normalize();
		if (facing.dot(toAttacker) < -0.3 && target.level() instanceof ServerLevel sl) {
			target.hurtServer(sl, attacker.damageSources().magic(), 4f);
			sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.2, target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
			if (attacker instanceof ServerPlayer sp) Txt.bar(sp, "&4Backstab!");
		}
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		LivingEntity t = Fx.looking(p, 14);
		if (t == null) { Txt.bar(p, "&7Look at someone to step behind them."); return false; }
		ServerLevel level = p.level();
		Vec3 behind = t.position().subtract(Vec3.directionFromRotation(0, t.getYRot()).scale(1.4));
		BlockPos b = BlockPos.containing(behind);
		if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty() || !level.getBlockState(b.above()).getCollisionShape(level, b.above()).isEmpty()) {
			Txt.bar(p, "&7No room behind them.");
			return false;
		}
		level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 25, 0.3, 0.6, 0.3, 0.02);
		p.teleportTo(level, behind.x, behind.y, behind.z, EnumSet.noneOf(Relative.class), t.getYRot(), p.getXRot(), true);
		level.sendParticles(ParticleTypes.PORTAL, behind.x, behind.y + 1, behind.z, 30, 0.3, 0.6, 0.3, 0.3);
		p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false, true));
		Fx.sound(level, behind, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.5f);
		return true;
	}
}
