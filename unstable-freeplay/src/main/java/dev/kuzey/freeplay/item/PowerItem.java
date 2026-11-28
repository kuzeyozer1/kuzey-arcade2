package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * An item with a right-click power. Handles the tooltip, the cooldown and
 * "only members of this faction can use the power" so each item only has to say what its power does.
 */
public abstract class PowerItem extends Item {
	protected final String[] about;
	protected final int cooldownTicks;
	protected final Faction faction; // null = anyone

	protected PowerItem(Properties props, int cooldownTicks, Faction faction, String... about) {
		super(props);
		this.about = about;
		this.cooldownTicks = cooldownTicks;
		this.faction = faction;
	}

	/** Do the power. Return true if it worked (then the cooldown starts). Only runs on the server. */
	protected abstract boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand);

	/** Items that get used up (smoke bombs, sigils...) say so here. */
	protected boolean usedUp() { return false; }

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		if (p.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
		if (faction != null && FactionManager.of(p) != faction && !p.isCreative()) {
			Txt.bar(p, "&cOnly " + faction.color + faction.display + " &ccan use this power.");
			Txt.sound(p, SoundEvents.VILLAGER_NO, 1f);
			return InteractionResult.FAIL;
		}
		if (dev.kuzey.freeplay.FreePlay.wanted().jailed(p) && !p.isCreative()) { Txt.bar(p, "&cNo powers in jail."); return InteractionResult.FAIL; }
		if (!power(p, stack, hand)) return InteractionResult.FAIL;
		if (cooldownTicks > 0) p.getCooldowns().addCooldown(stack, cooldownTicks);
		if (usedUp() && !p.isCreative()) stack.shrink(1);
		dev.kuzey.freeplay.FreePlay.quests().progress(p, "POWER", "any", 1);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		for (String line : about) out.accept(Component.literal(Txt.c("&7" + line)));
		if (cooldownTicks > 0) out.accept(Component.literal(Txt.c("&8Cooldown: " + (cooldownTicks / 20) + "s")));
		if (faction != null) out.accept(Component.literal(Txt.c(faction.color + "Power only for " + faction.display)));
	}
}
