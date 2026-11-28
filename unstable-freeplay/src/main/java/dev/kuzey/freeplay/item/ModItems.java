package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.boss.BossType;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Every item the mod adds, and the creative tab they are in. */
public final class ModItems {
	private ModItems() {}

	public static final List<Item> ALL = new ArrayList<>();

	public static final Item COIN = reg("coin", p -> new SimpleItem(p, false, "Unstable SMP money.", "Put it in the bank to add it to your balance."), new Item.Properties());
	public static final Item COIN_BAG = reg("coin_bag", CoinBagItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
	public static final Item CINDER_SHARD = reg("cinder_shard", p -> new SimpleItem(p, false, "A glowing piece of the Ember Tyrant.", "Used to make the Unstable Sigil."), new Item.Properties().fireResistant().rarity(Rarity.UNCOMMON));

	public static final Item EMBER_BLADE = reg("ember_blade", EmberBladeItem::new, new Item.Properties().sword(ToolMaterial.DIAMOND, 3.5f, -2.4f).fireResistant().rarity(Rarity.RARE));
	public static final Item LAW_BATON = reg("law_baton", LawBatonItem::new, new Item.Properties().sword(ToolMaterial.IRON, 2f, -2.0f).rarity(Rarity.UNCOMMON));
	public static final Item HANDCUFFS = reg("handcuffs", HandcuffsItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	public static final Item SHADOW_DAGGER = reg("shadow_dagger", ShadowDaggerItem::new, new Item.Properties().sword(ToolMaterial.IRON, 2.5f, -1.6f).rarity(Rarity.RARE));
	public static final Item SMOKE_BOMB = reg("smoke_bomb", SmokeBombItem::new, new Item.Properties().stacksTo(16));
	public static final Item RALLY_HORN = reg("rally_horn", RallyHornItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	public static final Item EMBER_FLASK = reg("ember_flask", EmberFlaskItem::new, new Item.Properties().stacksTo(16));
	public static final Item UNSTABLE_CORE = reg("unstable_core", UnstableCoreItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));

	public static final Item ORBITAL_CANNON = reg("orbital_cannon", OrbitalCannonItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));

	public static final Item TYRANT_SIGIL = reg("tyrant_sigil", p -> new SigilItem(p, BossType.EMBER_TYRANT), sigil());
	public static final Item ENFORCER_SIGIL = reg("enforcer_sigil", p -> new SigilItem(p, BossType.ENFORCER), sigil());
	public static final Item DON_SIGIL = reg("don_sigil", p -> new SigilItem(p, BossType.DON), sigil());
	public static final Item UNSTABLE_SIGIL = reg("unstable_sigil", p -> new SigilItem(p, BossType.UNSTABLE), sigil().rarity(Rarity.EPIC));

	public static final ResourceKey<CreativeModeTab> TAB_KEY = ResourceKey.create(Registries.CREATIVE_MODE_TAB, id("main"));

	private static Item.Properties sigil() { return new Item.Properties().stacksTo(4).rarity(Rarity.RARE); }

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(FreePlay.MOD_ID, path); }

	private static Item reg(String name, Function<Item.Properties, Item> make, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		Item item = make.apply(props.setId(key));
		Registry.register(BuiltInRegistries.ITEM, key, item);
		ALL.add(item);
		return item;
	}

	public static Item byName(String name) {
		return BuiltInRegistries.ITEM.getOptional(id(name)).orElse(null);
	}

	/** Called from the mod's start-up so the static fields above are filled in. */
	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB_KEY, FabricItemGroup.builder()
			.title(Component.literal("Unstable SMP: Free Play"))
			.icon(() -> new ItemStack(UNSTABLE_CORE))
			.displayItems((params, out) -> { for (Item i : ALL) out.accept(i); })
			.build());
		FreePlay.LOG.info("Registered {} items", ALL.size());
	}
}
