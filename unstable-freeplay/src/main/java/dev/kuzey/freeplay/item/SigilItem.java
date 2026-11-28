package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.boss.BossType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Use it in the Colosseum (or anywhere, if your world has no Colosseum) to summon a boss. */
public class SigilItem extends PowerItem {
	private final BossType boss;

	public SigilItem(Properties p, BossType boss) {
		super(p, 100, null, "&5Right-click: &fSummon " + boss.title, "Use it in the Colosseum.", boss.hint);
		this.boss = boss;
	}

	@Override
	public boolean isFoil(ItemStack stack) { return true; }

	@Override
	protected boolean usedUp() { return true; }

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		return FreePlay.bosses().summonWithSigil(p, boss);
	}
}
