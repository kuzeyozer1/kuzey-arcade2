package fun.kuzeyarcade.fracture.world;

import fun.kuzeyarcade.fracture.FractureSMP;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.LootableInventory;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;

public final class OutpostLoot {
    private OutpostLoot() {}
    public static final RegistryKey<LootTable> KEY = RegistryKey.of(RegistryKeys.LOOT_TABLE, Identifier.of(FractureSMP.MOD_ID, "chests/orbital_outpost"));

    public static void fill(WorldAccess world, BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be instanceof LootableInventory inv) inv.setLootTable(KEY, world.getRandom().nextLong());
    }
}
