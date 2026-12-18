package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.item.ControlTabletItem;
import fun.kuzeyarcade.fracture.item.OrbitalRodItem;
import fun.kuzeyarcade.fracture.item.StasisHookItem;
import fun.kuzeyarcade.fracture.item.PowerItem;
import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.function.Function;

public final class ModItems {
    private ModItems() {}

    public static final Item ORBITAL_ROD = register("orbital_rod", OrbitalRodItem::new, new Item.Settings().maxDamage(1).rarity(Rarity.EPIC));
    public static final Item STASIS_HOOK = register("stasis_hook", StasisHookItem::new, new Item.Settings().maxDamage(16).rarity(Rarity.RARE));
    public static final Item CONTROL_TABLET = register("control_tablet", ControlTabletItem::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item ORBITAL_CORE = register("orbital_core", Item::new, new Item.Settings().maxCount(16).rarity(Rarity.RARE));
    public static final Item BOT_SPAWN_EGG = register("bot_spawn_egg", net.minecraft.item.SpawnEggItem::new, new Item.Settings().spawnEgg(ModEntities.BOT));
    public static final Item VOID_STALKER_SPAWN_EGG = register("void_stalker_spawn_egg", net.minecraft.item.SpawnEggItem::new, new Item.Settings().spawnEgg(ModEntities.VOID_STALKER));

    public static final Item HEART_CRYSTAL = register("heart_crystal", st -> new PowerItem(st, PowerItem.Kind.HEART, ""), new Item.Settings().maxCount(16).rarity(Rarity.RARE));
    public static final Item REVIVE_BEACON = register("revive_beacon", st -> new PowerItem(st, PowerItem.Kind.REVIVE, ""), new Item.Settings().maxCount(1).rarity(Rarity.EPIC));
    public static final Item ENERGY_SHARD = register("energy_shard", st -> new PowerItem(st, PowerItem.Kind.SHARD, ""), new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item EMBER_GEM = gem("ember");
    public static final Item GALE_GEM = gem("gale");
    public static final Item VITAL_GEM = gem("vital");
    public static final Item STONE_GEM = gem("stone");
    public static final Item TIDE_GEM = gem("tide");
    public static final Item FORTUNE_GEM = gem("fortune");
    public static final Item SHADOW_GEM = gem("shadow");

    public static final Item RECIPE_JOURNAL = register("recipe_journal", st -> new PowerItem(st, PowerItem.Kind.JOURNAL, ""), new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item REROLL_TOKEN = register("reroll_token", st -> new PowerItem(st, PowerItem.Kind.REROLL, ""), new Item.Settings().maxCount(16).rarity(Rarity.EPIC));

    public static final Item STORMCALLER = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.STORMCALLER, false);
    public static final Item FROSTBITE_EDGE = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.FROSTBITE, false);
    public static final Item VOIDREAVER = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.VOIDREAVER, false);
    public static final Item SUNFORGE_HAMMER = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.SUNFORGE, true);
    public static final Item TIDECALLER = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.TIDECALLER, false);
    public static final Item SHADOWFANG = legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon.SHADOWFANG, false);

    private static Item legendary(fun.kuzeyarcade.fracture.smp.Legendary.Weapon w, boolean axe) {
        Item.Settings s = new Item.Settings().rarity(Rarity.EPIC).fireproof()
            .component(net.minecraft.component.DataComponentTypes.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
        s = axe ? s.axe(net.minecraft.item.ToolMaterial.NETHERITE, 7f, -3.0f) : s.sword(net.minecraft.item.ToolMaterial.NETHERITE, 5f, -2.4f);
        return register(w.id, st -> new fun.kuzeyarcade.fracture.item.LegendaryItem(st, w), s);
    }

    private static Item gem(String id) { return register(id + "_gem", st -> new PowerItem(st, PowerItem.Kind.GEM, id), new Item.Settings().maxCount(1).rarity(Rarity.EPIC)); }

    private static Item register(String id, Function<Item.Settings, Item> f, Item.Settings s) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(FractureSMP.MOD_ID, id));
        return Registry.register(Registries.ITEM, key, f.apply(s.registryKey(key)));
    }

    public static void init() {
        RegistryKey<ItemGroup> key = RegistryKey.of(RegistryKeys.ITEM_GROUP, Identifier.of(FractureSMP.MOD_ID, "main"));
        Registry.register(Registries.ITEM_GROUP, key, FabricItemGroup.builder()
            .icon(() -> new ItemStack(ORBITAL_CORE))
            .displayName(Text.translatable("itemGroup.fracture-smp.main"))
            .entries((ctx, entries) -> {
                entries.add(CONTROL_TABLET);
                for (OrbitalType t : OrbitalType.values()) if (t != OrbitalType.STASIS) entries.add(OrbitalRodItem.create(ORBITAL_ROD, t, new OrbitalSettings()));
                entries.add(STASIS_HOOK);
                entries.add(ORBITAL_CORE);
                entries.add(BOT_SPAWN_EGG);
                entries.add(VOID_STALKER_SPAWN_EGG);
                entries.add(HEART_CRYSTAL);
                entries.add(REVIVE_BEACON);
                entries.add(ENERGY_SHARD);
                entries.add(RECIPE_JOURNAL);
                entries.add(REROLL_TOKEN);
                for (Item l : new Item[]{STORMCALLER, FROSTBITE_EDGE, VOIDREAVER, SUNFORGE_HAMMER, TIDECALLER, SHADOWFANG}) entries.add(l);
                for (Item g : new Item[]{EMBER_GEM, GALE_GEM, VITAL_GEM, STONE_GEM, TIDE_GEM, FORTUNE_GEM, SHADOW_GEM}) entries.add(g);
            }).build());
    }
}
