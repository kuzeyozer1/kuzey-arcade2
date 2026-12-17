package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.VoidStalkerEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<BotEntity> BOT = register("bot",
        EntityType.Builder.create(BotEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(10));
    public static final EntityType<VoidStalkerEntity> VOID_STALKER = register("void_stalker",
        EntityType.Builder.create(VoidStalkerEntity::new, SpawnGroup.MONSTER).dimensions(0.6f, 2.2f).eyeHeight(1.95f).maxTrackingRange(10).makeFireImmune());

    private static <T extends net.minecraft.entity.Entity> EntityType<T> register(String id, EntityType.Builder<T> b) {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of(FractureSMP.MOD_ID, id));
        return Registry.register(Registries.ENTITY_TYPE, key, b.build(key));
    }

    public static void init() {
        FabricDefaultAttributeRegistry.register(BOT, BotEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(VOID_STALKER, VoidStalkerEntity.createAttributes());
    }
}
