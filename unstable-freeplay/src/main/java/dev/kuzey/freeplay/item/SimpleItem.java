package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.util.Txt;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/** An item with a few tooltip lines and nothing else (coins, cinder shards). */
public class SimpleItem extends Item {
	private final String[] about;
	private final boolean shiny;

	public SimpleItem(Properties p, boolean shiny, String... about) { super(p); this.about = about; this.shiny = shiny; }

	@Override
	public boolean isFoil(ItemStack stack) { return shiny || super.isFoil(stack); }

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		for (String line : about) out.accept(Component.literal(Txt.c("&7" + line)));
	}
}
