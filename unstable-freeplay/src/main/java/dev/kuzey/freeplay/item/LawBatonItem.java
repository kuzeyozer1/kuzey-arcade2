package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** The LAW's baton. Hits slow criminals down; right-click is a shockwave that stuns wanted players around you. */
public class LawBatonItem extends PowerItem {
	public LawBatonItem(Properties p) {
		super(p, 240, Faction.LAW, "Hits slow down wanted players.", "&9Right-click: &fStun Pulse", "Stuns every wanted player near you.", "Stunned players can be handcuffed.");
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		boolean officer = attacker instanceof ServerPlayer sp && FactionManager.of(sp) == Faction.LAW;
		boolean criminal = target instanceof ServerPlayer t && FactionManager.rec(t).wanted > 0;
		if (!officer) return;
		int lvl = criminal ? 2 : 0;
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, lvl));
		if (criminal) target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		ServerLevel level = p.level();
		Fx.ring(level, p.position().add(0, 0.2, 0), 6, ParticleTypes.ELECTRIC_SPARK, 48);
		Fx.ring(level, p.position().add(0, 0.8, 0), 4, ParticleTypes.ELECTRIC_SPARK, 32);
		Fx.sound(level, p.position(), SoundEvents.TRIDENT_THUNDER.value(), 0.6f, 1.6f);
		int n = 0;
		for (ServerPlayer o : level.players()) {
			if (o == p || o.distanceTo(p) > 7) continue;
			var r = FactionManager.rec(o);
			if (r.wanted == 0 && !FreePlay.claims().atWarBetween(Faction.LAW, r.faction)) continue;
			o.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 3));
			o.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 80, 1));
			Txt.title(o, "&9&lSTUNNED", "&7by " + p.getGameProfile().name());
			n++;
		}
		Txt.bar(p, n == 0 ? "&7No criminals near you." : "&9Stunned " + n + " player" + (n > 1 ? "s" : "") + "!");
		return true;
	}
}
