package dev.kuzey.freeplay.economy;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Coins. Every player has a coin balance (saved with the world). Coins can also be taken out as
 * real Coin items (to trade, drop or hide in a chest) and put back in.
 */
public final class Economy {
	private Economy() {}

	/** What the Town Merchant pays for each item (per 1). */
	public static final Map<Item, Integer> SELL = new LinkedHashMap<>();
	static {
		SELL.put(Items.WHEAT, 1);
		SELL.put(Items.CARROT, 1);
		SELL.put(Items.POTATO, 1);
		SELL.put(Items.ROTTEN_FLESH, 1);
		SELL.put(Items.BONE, 1);
		SELL.put(Items.STRING, 1);
		SELL.put(Items.GUNPOWDER, 2);
		SELL.put(Items.COAL, 2);
		SELL.put(Items.COPPER_INGOT, 2);
		SELL.put(Items.IRON_INGOT, 5);
		SELL.put(Items.GOLD_INGOT, 7);
		SELL.put(Items.REDSTONE, 2);
		SELL.put(Items.LAPIS_LAZULI, 3);
		SELL.put(Items.QUARTZ, 3);
		SELL.put(Items.EMERALD, 12);
		SELL.put(Items.DIAMOND, 25);
		SELL.put(Items.ENDER_PEARL, 8);
		SELL.put(Items.BLAZE_ROD, 10);
		SELL.put(Items.NETHERITE_SCRAP, 60);
		SELL.put(Items.NETHERITE_INGOT, 260);
	}

	public static int coins(ServerPlayer p) { return FactionManager.rec(p).coins; }

	public static void give(ServerPlayer p, int n, String why) {
		FPData.PlayerRec r = FactionManager.rec(p);
		r.coins += n;
		FreePlay.data().markDirty();
		if (why != null && n != 0) Txt.msg(p, (n > 0 ? "&6+" : "&c") + n + " coins &7(" + why + ")");
	}

	/** Takes coins if the player has them. Says why not if they don't. */
	public static boolean take(ServerPlayer p, int n) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (r.coins < n) { Txt.msg(p, "&cYou need &6" + n + " coins&c. You have &6" + r.coins + "&c."); Txt.sound(p, SoundEvents.VILLAGER_NO, 1f); return false; }
		r.coins -= n;
		FreePlay.data().markDirty();
		return true;
	}

	public static void pay(ServerPlayer from, ServerPlayer to, int n) {
		if (n <= 0) { Txt.msg(from, "&cPay at least 1 coin."); return; }
		if (from == to) { Txt.msg(from, "&cYou can't pay yourself."); return; }
		if (!take(from, n)) return;
		FactionManager.rec(to).coins += n;
		Txt.msg(from, "&aYou paid &6" + n + " coins &ato " + to.getGameProfile().name() + ".");
		Txt.msg(to, "&a" + from.getGameProfile().name() + " paid you &6" + n + " coins&a!");
		Txt.sound(to, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f);
	}

	/** How many of this item the player is carrying. */
	public static int count(ServerPlayer p, Item item) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (s.is(item) && !s.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) n += s.getCount();
		}
		return n;
	}

	/** Removes up to n of an item. Returns how many were removed. Renamed items are skipped, so nobody sells their favourite sword by mistake. */
	public static int remove(ServerPlayer p, Item item, int n) {
		int left = n;
		for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!s.is(item) || s.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) continue;
			int take = Math.min(left, s.getCount());
			s.shrink(take);
			left -= take;
		}
		return n - left;
	}

	/** Gives an item, dropping what doesn't fit. */
	public static void giveItem(ServerPlayer p, ItemStack stack) {
		if (!p.getInventory().add(stack)) p.drop(stack, false);
	}

	/** Sell all of one kind of item. Cindercrest players get +20% for metals: they're smiths. */
	public static void sellAll(ServerPlayer p, Item item) {
		Integer price = SELL.get(item);
		if (price == null) return;
		int have = count(p, item);
		if (have == 0) { Txt.msg(p, "&7You don't have any " + item.getName().getString() + "."); return; }
		int removed = remove(p, item, have);
		int total = removed * price;
		if (FactionManager.of(p) == Faction.CINDERCREST && isMetal(item)) total = total * 6 / 5;
		give(p, total, "sold " + removed + " " + item.getName().getString());
		Txt.sound(p, SoundEvents.VILLAGER_YES, 1f);
		FreePlay.quests().progress(p, "SELL", "any", total);
	}

	public static boolean isMetal(Item i) {
		return i == Items.IRON_INGOT || i == Items.GOLD_INGOT || i == Items.COPPER_INGOT || i == Items.NETHERITE_INGOT || i == Items.NETHERITE_SCRAP;
	}

	// ----- coin items -----
	public static void withdraw(ServerPlayer p, int n) {
		if (n <= 0 || n > 64 * 9) { Txt.msg(p, "&cWithdraw 1 to 576 coins at a time."); return; }
		if (!take(p, n)) return;
		while (n > 0) {
			int stack = Math.min(64, n);
			giveItem(p, new ItemStack(ModItems.COIN, stack));
			n -= stack;
		}
		Txt.msg(p, "&aYou took the coins out. Don't lose them: anyone can pick them up!");
	}

	/** Puts every coin item the player carries back into their balance. */
	public static void depositAll(ServerPlayer p) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (s.is(ModItems.COIN)) { n += s.getCount(); s.setCount(0); }
			else if (s.is(ModItems.COIN_BAG)) { n += s.getCount() * 100; s.setCount(0); }
		}
		if (n == 0) { Txt.msg(p, "&7You have no coin items."); return; }
		give(p, n, "deposited coin items");
	}

	// ----- faction bank -----
	public static void bankDeposit(ServerPlayer p, int n) {
		Faction f = FactionManager.of(p);
		if (!f.real()) { Txt.msg(p, "&cJoin a faction to use a faction bank."); return; }
		if (!take(p, n)) return;
		FreePlay.data().addBank(f, n);
		FactionManager.addPoints(p, Math.max(1, n / 20), "gave to the faction bank");
		FactionManager.factionSay(p, "&6I put " + n + " coins in the bank!");
	}

	public static void bankWithdraw(ServerPlayer p, int n) {
		Faction f = FactionManager.of(p);
		if (!f.real()) { Txt.msg(p, "&cJoin a faction first."); return; }
		if (!FactionManager.rank(FactionManager.rec(p)).canLead()) { Txt.msg(p, "&cOnly Captains and higher can take money out of the faction bank."); return; }
		if (FreePlay.data().bank(f) < n) { Txt.msg(p, "&cThe bank only has " + FreePlay.data().bank(f) + " coins."); return; }
		FreePlay.data().addBank(f, -n);
		give(p, n, "from the " + f.display + " bank");
		FactionManager.factionSay(p, "&6I took " + n + " coins from the bank.");
	}
}
