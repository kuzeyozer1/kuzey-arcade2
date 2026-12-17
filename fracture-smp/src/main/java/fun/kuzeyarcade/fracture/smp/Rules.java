package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.rule.GameRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Item bans, enchant limits, death chests and Far Lands discovery. */
public final class Rules {
    private Rules() {}

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!Data.I.bannedItems.isEmpty() || !Data.I.enchantLimits.isEmpty()) scan(p);
            if (server.getTicks() % 40 == 0) discover(p);
        }
    }

    public static boolean isBanned(ItemStack s) {
        if (s.isEmpty() || Data.I.bannedItems.isEmpty()) return false;
        return Data.I.bannedItems.contains(Registries.ITEM.getId(s.getItem()).toString());
    }

    static void scan(ServerPlayerEntity p) {
        if (Msg.isOp(p) && p.isCreative()) return;
        PlayerInventory inv = p.getInventory();
        boolean removed = false;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.isEmpty()) continue;
            if (isBanned(s)) { inv.setStack(i, ItemStack.EMPTY); removed = true; continue; }
            if (!Data.I.enchantLimits.isEmpty()) limitEnchants(s);
        }
        if (removed) Msg.toast(p, "⛔ Banned item removed", "That item is banned on this server.", "minecraft:barrier");
    }

    static void limitEnchants(ItemStack s) {
        ItemEnchantmentsComponent ench = s.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        if (ench.isEmpty()) return;
        List<Map.Entry<RegistryEntry<Enchantment>, Integer>> change = new ArrayList<>();
        for (var e : ench.getEnchantmentEntries()) {
            String id = e.getKey().getIdAsString();
            Integer max = Data.I.enchantLimits.get(id);
            if (max != null && e.getIntValue() > max) change.add(Map.entry(e.getKey(), max));
        }
        if (change.isEmpty()) return;
        EnchantmentHelper.apply(s, b -> { for (var c : change) b.set(c.getKey(), c.getValue()); });
    }

    // ---- death chest
    /** Puts a dead player's items in a chest where they died. Skipped if they hold a totem or keepInventory is on. */
    public static void deathChest(ServerPlayerEntity p) {
        if (!Config.I.deathChestEnabled) return;
        ServerWorld w = p.getEntityWorld();
        if (w.getGameRules().getValue(GameRules.KEEP_INVENTORY)) return;
        if (p.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING) || p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
        PlayerInventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty()) { items.add(s.copy()); }
        }
        if (items.isEmpty()) return;
        BlockPos pos = findSpot(w, p.getBlockPos());
        if (pos == null) return;
        BlockPos pos2 = pos.east();
        boolean dbl = items.size() > 27 && w.getBlockState(pos2).isReplaceable();
        w.setBlockState(pos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
        if (dbl) {
            w.setBlockState(pos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH).with(ChestBlock.CHEST_TYPE, net.minecraft.block.enums.ChestType.LEFT));
            w.setBlockState(pos2, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH).with(ChestBlock.CHEST_TYPE, net.minecraft.block.enums.ChestType.RIGHT));
        }
        int idx = 0;
        for (BlockPos cp : dbl ? List.of(pos, pos2) : List.of(pos)) {
            if (w.getBlockEntity(cp) instanceof ChestBlockEntity chest) {
                for (int slot = 0; slot < chest.size() && idx < items.size(); slot++) chest.setStack(slot, items.get(idx++));
            }
        }
        // anything that did not fit drops normally
        inv.clear();
        for (; idx < items.size(); idx++) p.dropItem(items.get(idx), true, false);
        p.sendMessage(Msg.info("☠ Your items are in a chest at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ". Use /back to return."), false);
    }

    static BlockPos findSpot(ServerWorld w, BlockPos at) {
        int minY = w.getBottomY() + 1, maxY = w.getTopYInclusive() - 1;
        BlockPos start = new BlockPos(at.getX(), Math.max(minY, Math.min(maxY, at.getY())), at.getZ());
        for (int r = 0; r <= 3; r++)
            for (int dy = 0; dy <= 3; dy++)
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos q = start.add(dx, dy, dz);
                        if (q.getY() > maxY) continue;
                        if (w.getBlockState(q).isReplaceable() && w.getFluidState(q).isEmpty()) return q;
                    }
        return start;
    }

    // ---- Far Lands discovery
    static void discover(ServerPlayerEntity p) {
        String dim = p.getEntityWorld().getRegistryKey().getValue().toString();
        List<Data.Loc> list;
        synchronized (Data.I.outposts) { list = new ArrayList<>(Data.I.outposts); }
        for (int i = 0; i < list.size(); i++) {
            Data.Loc l = list.get(i);
            if (!l.dim.equals(dim)) continue;
            if (p.squaredDistanceTo(l.x, l.y, l.z) < 48 * 48) {
                var set = Data.I.discovered.computeIfAbsent(p.getUuidAsString(), k -> new java.util.TreeSet<>());
                if (set.add(i)) Msg.toast(p, "☄ Outpost discovered!", "Orbital Outpost at " + l.pretty(), "fracture-smp:orbital_core");
            }
        }
    }
}
