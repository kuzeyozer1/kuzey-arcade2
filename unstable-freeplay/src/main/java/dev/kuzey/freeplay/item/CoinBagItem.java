package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.economy.Economy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** 100 coins in one item. Right-click to open it and add the coins to your balance. */
public class CoinBagItem extends PowerItem {
	public CoinBagItem(Properties p) { super(p, 0, null, "&6100 coins.", "Right-click to open it."); }

	@Override
	protected boolean usedUp() { return true; }

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		Economy.give(p, 100, "opened a coin bag");
		dev.kuzey.freeplay.util.Txt.sound(p, SoundEvents.BUNDLE_DROP_CONTENTS, 1f);
		return true;
	}
}
