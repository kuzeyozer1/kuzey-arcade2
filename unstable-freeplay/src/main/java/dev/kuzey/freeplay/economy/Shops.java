package dev.kuzey.freeplay.economy;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.faction.Rank;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The shops in each base. Some things are only sold to members, or to members with a high enough rank. */
public final class Shops {
	private Shops() {}

	/** One thing for sale. faction = null means anyone can buy it; rank = the lowest rank allowed. */
	public record Offer(Supplier<ItemStack> item, int price, Faction faction, Rank rank, String about) {
		static Offer any(Item i, int n, int price, String about) { return new Offer(() -> new ItemStack(i, n), price, null, Rank.RECRUIT, about); }
		static Offer only(Faction f, Rank r, Item i, int n, int price, String about) { return new Offer(() -> new ItemStack(i, n), price, f, r, about); }
	}

	public enum Shop {
		GENERAL("&2Free Town General Store", Faction.FREE),
		ARMORY("&9LAW Armory", Faction.LAW),
		BLACK_MARKET("&4Black Market", Faction.MAFIA),
		FORGE("&6Cindercrest Forge", Faction.CINDERCREST),
		ARENA("&5Colosseum Sigil Stand", Faction.FREE);

		public final String title;
		public final Faction home;

		Shop(String title, Faction home) { this.title = title; this.home = home; }
	}

	public static List<Offer> offers(Shop s) {
		List<Offer> o = new ArrayList<>();
		switch (s) {
			case GENERAL -> {
				o.add(Offer.any(Items.BREAD, 8, 8, "Fills you up"));
				o.add(Offer.any(Items.COOKED_BEEF, 8, 14, "Better food"));
				o.add(Offer.any(Items.TORCH, 32, 6, "Light the way"));
				o.add(Offer.any(Items.OAK_LOG, 32, 12, "For building"));
				o.add(Offer.any(Items.STONE_BRICKS, 64, 20, "For building"));
				o.add(Offer.any(Items.IRON_PICKAXE, 1, 30, "Mine faster"));
				o.add(Offer.any(Items.IRON_SWORD, 1, 30, "A basic weapon"));
				o.add(Offer.any(Items.SHIELD, 1, 20, "Block hits"));
				o.add(Offer.any(Items.BOW, 1, 25, "Shoot from far"));
				o.add(Offer.any(Items.ARROW, 32, 12, "For your bow"));
				o.add(Offer.any(Items.GOLDEN_APPLE, 1, 60, "Emergency heal"));
				o.add(Offer.any(Items.ENDER_PEARL, 2, 30, "Escape!"));
				o.add(new Offer(() -> new ItemStack(ModItems.EMBER_FLASK, 2), 40, null, Rank.RECRUIT, "Heals and stops fire"));
				o.add(new Offer(() -> new ItemStack(ModItems.COIN_BAG, 1), 100, null, Rank.RECRUIT, "100 coins in one item"));
			}
			case ARMORY -> {
				o.add(new Offer(() -> new ItemStack(ModItems.LAW_BATON), 80, Faction.LAW, Rank.RECRUIT, "Stuns criminals"));
				o.add(new Offer(() -> new ItemStack(ModItems.HANDCUFFS), 60, Faction.LAW, Rank.RECRUIT, "Arrest a wanted player you hit"));
				o.add(new Offer(() -> new ItemStack(ModItems.RALLY_HORN), 150, Faction.LAW, Rank.MEMBER, "Strength for every officer near you"));
				o.add(Offer.only(Faction.LAW, Rank.RECRUIT, Items.IRON_HELMET, 1, 25, "Officer gear"));
				o.add(Offer.only(Faction.LAW, Rank.RECRUIT, Items.IRON_CHESTPLATE, 1, 40, "Officer gear"));
				o.add(Offer.only(Faction.LAW, Rank.RECRUIT, Items.IRON_LEGGINGS, 1, 35, "Officer gear"));
				o.add(Offer.only(Faction.LAW, Rank.RECRUIT, Items.IRON_BOOTS, 1, 20, "Officer gear"));
				o.add(Offer.only(Faction.LAW, Rank.CAPTAIN, Items.DIAMOND_CHESTPLATE, 1, 220, "For Captains"));
				o.add(Offer.only(Faction.LAW, Rank.MEMBER, Items.CROSSBOW, 1, 45, "Long range"));
				o.add(Offer.only(Faction.LAW, Rank.RECRUIT, Items.SHIELD, 1, 12, "Cheaper for the LAW"));
			}
			case BLACK_MARKET -> {
				o.add(new Offer(() -> new ItemStack(ModItems.SHADOW_DAGGER), 120, Faction.MAFIA, Rank.RECRUIT, "Blink behind your target"));
				o.add(new Offer(() -> new ItemStack(ModItems.SMOKE_BOMB, 3), 45, null, Rank.RECRUIT, "Vanish in a cloud"));
				o.add(new Offer(() -> new ItemStack(ModItems.SMOKE_BOMB, 8), 100, Faction.MAFIA, Rank.MEMBER, "Family price"));
				o.add(Offer.any(Items.TNT, 4, 80, "No questions asked"));
				o.add(new Offer(() -> new ItemStack(ModItems.ORBITAL_CANNON), 700, null, Rank.MEMBER, "Call TNT down from the sky"));
				o.add(Offer.only(Faction.MAFIA, Rank.RECRUIT, Items.TNT, 32, 120, "Orbital ammo, family price"));
				o.add(Offer.any(Items.ENDER_PEARL, 4, 50, "Cheaper here"));
				o.add(Offer.only(Faction.MAFIA, Rank.RECRUIT, Items.LEATHER_CHESTPLATE, 1, 10, "Looks smart"));
				o.add(Offer.only(Faction.MAFIA, Rank.CAPTAIN, Items.NETHERITE_SWORD, 1, 400, "For the Don's best"));
				o.add(Offer.only(Faction.MAFIA, Rank.MEMBER, Items.SPLASH_POTION, 1, 30, "A mystery splash potion"));
			}
			case FORGE -> {
				o.add(new Offer(() -> new ItemStack(ModItems.EMBER_BLADE), 160, Faction.CINDERCREST, Rank.RECRUIT, "A sword that burns"));
				o.add(new Offer(() -> new ItemStack(ModItems.EMBER_FLASK, 4), 60, Faction.CINDERCREST, Rank.RECRUIT, "Smith's price"));
				o.add(new Offer(() -> new ItemStack(ModItems.CINDER_SHARD, 1), 90, Faction.CINDERCREST, Rank.MEMBER, "Boss summoning material"));
				o.add(Offer.only(Faction.CINDERCREST, Rank.RECRUIT, Items.BLAZE_ROD, 4, 40, "Hot"));
				o.add(Offer.only(Faction.CINDERCREST, Rank.RECRUIT, Items.IRON_INGOT, 16, 70, "Fresh from the forge"));
				o.add(Offer.only(Faction.CINDERCREST, Rank.MEMBER, Items.DIAMOND, 2, 70, "Fresh from the forge"));
				o.add(Offer.only(Faction.CINDERCREST, Rank.GENERAL, Items.NETHERITE_INGOT, 1, 500, "For Generals"));
				o.add(Offer.only(Faction.CINDERCREST, Rank.RECRUIT, Items.MAGMA_BLOCK, 16, 20, "Floor is lava"));
				o.add(new Offer(() -> new ItemStack(ModItems.ORBITAL_CANNON), 550, Faction.CINDERCREST, Rank.MEMBER, "Forged here. Handle with care."));
			}
			case ARENA -> {
				o.add(new Offer(() -> new ItemStack(ModItems.TYRANT_SIGIL), 150, null, Rank.RECRUIT, "Summons the Ember Tyrant"));
				o.add(new Offer(() -> new ItemStack(ModItems.ENFORCER_SIGIL), 150, null, Rank.RECRUIT, "Summons The Enforcer"));
				o.add(new Offer(() -> new ItemStack(ModItems.DON_SIGIL), 150, null, Rank.RECRUIT, "Summons The Don"));
				o.add(new Offer(() -> new ItemStack(ModItems.UNSTABLE_SIGIL), 600, null, Rank.MEMBER, "Summons THE UNSTABLE. Bring friends."));
			}
		}
		return o;
	}

	/** A short reason why the player can't buy this, or null if they can. */
	public static String blocked(ServerPlayer p, Offer o) {
		var r = FactionManager.rec(p);
		if (o.faction() != null && r.faction != o.faction()) return "Only for " + o.faction().display;
		if (o.faction() != null && FactionManager.rank(r).ordinal() < o.rank().ordinal()) return "Needs rank " + o.rank().display;
		return null;
	}

	public static void open(ServerPlayer p, Shop shop, Consumer<ServerPlayer> back) {
		List<Offer> list = offers(shop);
		Menu.open(p, shop.title + " &8· &6" + Economy.coins(p) + "c", 6, b -> {
			int[] slots = b.inner();
			for (int i = 0; i < list.size() && i < slots.length; i++) {
				Offer o = list.get(i);
				String why = blocked(p, o);
				ItemStack shown = o.item().get();
				Icon ic = Icon.of(shown).lore(o.about(), "", "&6Price: " + o.price() + " coins");
				if (why != null) ic.lore("&c✖ " + why); else ic.lore("&aClick to buy");
				b.set(slots[i], ic.build(), (pl, right, shift) -> {
					buy(pl, o);
					open(pl, shop, back);
				});
			}
			b.set(49, Icon.of(ModItems.COIN).name("&6You have " + Economy.coins(p) + " coins").lore("Earn coins with quests, selling, bounties and bosses.").build());
			if (back != null) b.back(45, back);
			b.close(53);
			b.border();
		});
	}

	public static void buy(ServerPlayer p, Offer o) {
		String why = blocked(p, o);
		if (why != null) { Txt.msg(p, "&c" + why + "."); Txt.sound(p, SoundEvents.VILLAGER_NO, 1f); return; }
		if (!Economy.take(p, o.price())) return;
		ItemStack s = o.item().get();
		Economy.giveItem(p, s);
		if (o.faction() != null) FreePlay.data().addBank(o.faction(), o.price() / 10);
		Txt.msg(p, "&aBought &f" + s.getCount() + "x " + s.getHoverName().getString() + " &afor &6" + o.price() + " coins&a.");
		Txt.sound(p, SoundEvents.VILLAGER_YES, 1f);
	}

	/** The Town Merchant's sell menu. */
	public static void openSell(ServerPlayer p, Consumer<ServerPlayer> back) {
		Menu.open(p, "&2Sell to the Merchant &8· &6" + Economy.coins(p) + "c", 6, b -> {
			int[] slots = b.inner();
			int i = 0;
			for (var e : Economy.SELL.entrySet()) {
				if (i >= slots.length) break;
				Item item = e.getKey();
				int have = Economy.count(p, item);
				boolean bonus = FactionManager.of(p) == Faction.CINDERCREST && Economy.isMetal(item);
				Icon ic = Icon.of(item).name("&f" + item.getName().getString())
					.lore("&6" + e.getValue() + " coins each" + (bonus ? " &e(+20% smith bonus)" : ""), "You have: &f" + have, "", have > 0 ? "&aClick to sell all" : "&8Nothing to sell");
				if (have > 0) ic.glow(true);
				b.set(slots[i++], ic.build(), (pl, r, s) -> { Economy.sellAll(pl, item); openSell(pl, back); });
			}
			b.set(49, Icon.of(ModItems.COIN_BAG).name("&6Put coin items back in your balance").lore("Turns Coins and Coin Bags you carry into balance.").build(), (pl, r, s) -> { Economy.depositAll(pl); openSell(pl, back); });
			if (back != null) b.back(45, back);
			b.close(53);
			b.border();
		});
	}
}
