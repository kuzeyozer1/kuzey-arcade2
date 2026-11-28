package dev.kuzey.freeplay.kit;

import dev.kuzey.freeplay.faction.Faction;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One kit: what goes in each inventory slot. Slots use the player inventory numbers:
 * 0-8 hotbar, 9-35 backpack, 36 boots, 37 leggings, 38 chestplate, 39 helmet, 40 offhand.
 */
public final class Kit {
	public enum Category {
		LAW("&9The LAW", Faction.LAW),
		CINDERCREST("&6Cindercrest", Faction.CINDERCREST),
		MAFIA("&4Mafia & Null", Faction.MAFIA),
		PRISON("&7Prison Break", null),
		PVP("&cPvP & SMP", null),
		OTHER("&fEveryone else", null);

		public final String display;
		public final Faction faction;

		Category(String display, Faction faction) { this.display = display; this.faction = faction; }
	}

	public final String id;          // used in commands: letters, numbers, _ and -
	public final String name;        // the file name, as the kit maker wrote it
	public final Category category;
	public final Map<Integer, ItemStack> slots;
	public final List<ItemStack> ender;
	public ItemStack icon;
	public final int price;
	public final String source;      // "built-in", "config" or "vexbot_kits"

	public Kit(String id, String name, Category category, Map<Integer, ItemStack> slots, List<ItemStack> ender, ItemStack icon, int price, String source) {
		this.id = id; this.name = name; this.category = category; this.slots = slots; this.ender = ender;
		this.icon = icon; this.price = price; this.source = source;
	}

	public ItemStack armor(int slot) { return slots.getOrDefault(slot, ItemStack.EMPTY); }

	public int itemCount() { return slots.size() + ender.size(); }

	/** All the items, in slot order, copied (so nothing changes the kit itself). */
	public List<ItemStack> allItems() {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack s : slots.values()) out.add(s.copy());
		for (ItemStack s : ender) out.add(s.copy());
		return out;
	}
}
