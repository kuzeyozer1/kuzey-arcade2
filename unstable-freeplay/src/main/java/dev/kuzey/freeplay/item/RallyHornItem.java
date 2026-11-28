package dev.kuzey.freeplay.item;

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
import net.minecraft.world.item.ItemStack;

/** Blow the horn: everyone in your faction near you gets Strength and Speed. Anyone can blow it for their own faction. */
public class RallyHornItem extends PowerItem {
	public RallyHornItem(Properties p) {
		super(p, 1200, null, "&bRight-click: &fRally", "Strength and Speed for 15s for", "everyone in your faction near you.");
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		Faction f = FactionManager.of(p);
		if (!f.real()) { Txt.bar(p, "&cYou need a faction to rally."); return false; }
		ServerLevel level = p.level();
		Fx.sound(level, p.position(), SoundEvents.RAID_HORN.value(), 2f, 1.1f);
		Fx.ring(level, p.position().add(0, 0.3, 0), 3, ParticleTypes.NOTE, 24);
		int n = 0;
		for (ServerPlayer o : level.players()) {
			if (FactionManager.of(o) != f || o.distanceTo(p) > 20) continue;
			o.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 300, 0));
			o.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 0));
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, o.getX(), o.getY() + 2, o.getZ(), 8, 0.4, 0.3, 0.4, 0);
			if (o != p) Txt.bar(o, f.color + p.getGameProfile().name() + " rallied you!");
			n++;
		}
		Txt.bar(p, f.color + "You rallied " + n + " member" + (n == 1 ? "" : "s") + "!");
		return true;
	}
}
