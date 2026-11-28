package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Right-click a wanted player with handcuffs to arrest them, without knocking them out.
 * They must be stunned (by a baton) or low on health (under 40%), so it isn't too easy.
 */
public class HandcuffsItem extends PowerItem {
	public HandcuffsItem(Properties p) {
		super(p, 200, Faction.LAW, "&9Right-click a wanted player: &fArrest", "They must be stunned or under 40% health.");
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		Txt.bar(p, "&7Right-click a wanted player with these.");
		return false;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p) || !(target instanceof ServerPlayer t)) return InteractionResult.PASS;
		if (FactionManager.of(p) != Faction.LAW) { Txt.bar(p, "&cOnly The LAW can arrest people."); return InteractionResult.FAIL; }
		if (p.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
		var r = FactionManager.rec(t);
		if (r.wanted == 0) { Txt.bar(p, "&c" + t.getGameProfile().name() + " isn't wanted. You can't arrest them."); return InteractionResult.FAIL; }
		boolean stunned = t.hasEffect(MobEffects.SLOWNESS);
		boolean weak = t.getHealth() <= t.getMaxHealth() * 0.4f;
		if (!stunned && !weak) { Txt.bar(p, "&eStun them with a baton first, or wear them down!"); return InteractionResult.FAIL; }
		FreePlay.wanted().arrest(p, t);
		p.getCooldowns().addCooldown(stack, cooldownTicks);
		Txt.sound(p, SoundEvents.CHAIN_PLACE, 1f);
		return InteractionResult.SUCCESS_SERVER;
	}
}
