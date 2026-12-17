package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.item.ControlTabletItem;
import fun.kuzeyarcade.fracture.item.OrbitalRodItem;
import fun.kuzeyarcade.fracture.item.StasisHookItem;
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
            }).build());
    }
}
