package dev.kuzey.freeplay.gui;

import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/** Builds the items you see in menus: a name, some lore lines and an optional shine. */
public final class Icon {
	private final ItemStack stack;
	private final List<Component> lore = new ArrayList<>();

	private Icon(ItemStack stack) { this.stack = stack; }

	/** Plain menu icons hide vanilla extras like "Attack Damage" so only our text shows. */
	public static Icon of(Item item) {
		ItemStack st = new ItemStack(item);
		java.util.LinkedHashSet<net.minecraft.core.component.DataComponentType<?>> hide = new java.util.LinkedHashSet<>();
		hide.add(DataComponents.ATTRIBUTE_MODIFIERS);
		hide.add(DataComponents.FIREWORKS);
		hide.add(DataComponents.JUKEBOX_PLAYABLE);
		st.set(DataComponents.TOOLTIP_DISPLAY, new net.minecraft.world.item.component.TooltipDisplay(false, hide));
		return new Icon(st);
	}

	public static Icon of(ItemStack stack) { return new Icon(stack.copy()); }

	public Icon name(String s) {
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(Txt.c("&r" + s)).withStyle(st -> st.withItalic(false)));
		return this;
	}

	public Icon lore(String... lines) {
		for (String l : lines) lore.add(Component.literal(Txt.c("&7" + l)).withStyle(st -> st.withItalic(false)));
		return this;
	}

	public Icon lore(List<String> lines) { return lore(lines.toArray(new String[0])); }

	public Icon glow(boolean g) { if (g) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true); return this; }

	public Icon count(int n) { stack.setCount(Math.max(1, Math.min(64, n))); return this; }

	public ItemStack build() {
		if (!lore.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	/** Grey glass used for the empty border. */
	public static ItemStack filler() { return of(Items.GRAY_STAINED_GLASS_PANE).name(" ").build(); }

	public static ItemStack back() { return of(Items.ARROW).name("&e« Back").build(); }

	public static ItemStack close() { return of(Items.BARRIER).name("&cClose").build(); }
}
