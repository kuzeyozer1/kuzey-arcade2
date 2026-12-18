package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/** The small quality-of-life plugins: vein miner, timber, player heads, dragon egg, sit and /ec. */
public final class Gameplay {
    private Gameplay() {}

    static boolean busy = false;

    // ================================================================ vein miner + timber

    /** Called after a player breaks a block. */
    public static void afterBreak(World world, PlayerEntity player, BlockPos pos, BlockState state) {
        if (busy || !(player instanceof ServerPlayerEntity p) || !(world instanceof ServerWorld w) || p.isCreative()) return;
        ItemStack tool = p.getMainHandStack();
        if (Plugins.on(Plugins.Plugin.VEIN_MINER) && p.isSneaking() && state.isIn(ConventionalBlockTags.ORES) && tool.isIn(ItemTags.PICKAXES)) {
            List<BlockPos> vein = flood(w, pos, s -> s.isOf(state.getBlock()), Config.I.veinMinerMax, false);
            breakAll(p, w, vein, tool);
        } else if (Plugins.on(Plugins.Plugin.TIMBER) && !p.isSneaking() && state.isIn(BlockTags.LOGS) && tool.isIn(ItemTags.AXES)) {
            List<BlockPos> logs = flood(w, pos, s -> s.isIn(BlockTags.LOGS), Config.I.timberMax, true);
            if (logs.isEmpty() || naturalLeaves(w, logs) < 3) return;
            logs.sort(Comparator.comparingInt(BlockPos::getY));
            breakAll(p, w, logs, tool);
            if (!logs.isEmpty()) w.playSound(null, pos, SoundEvents.BLOCK_WOOD_BREAK, net.minecraft.sound.SoundCategory.BLOCKS, 1.2f, 0.6f);
        }
    }

    /** Blocks connected to start (not including it) that match. */
    static List<BlockPos> flood(ServerWorld w, BlockPos start, java.util.function.Predicate<BlockState> match, int max, boolean upOnly) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> q = new ArrayDeque<>(List.of(start));
        while (!q.isEmpty() && out.size() < max) {
            BlockPos c = q.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos n = c.add(dx, dy, dz);
                if (upOnly && n.getY() < start.getY()) continue;
                if (!seen.add(n) || !match.test(w.getBlockState(n))) continue;
                out.add(n); q.add(n);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    static int naturalLeaves(ServerWorld w, List<BlockPos> logs) {
        int n = 0;
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos l : logs) for (BlockPos d : new BlockPos[]{l.up(), l.north(), l.south(), l.east(), l.west()}) {
            if (!seen.add(d)) continue;
            BlockState s = w.getBlockState(d);
            if (s.isIn(BlockTags.LEAVES) && s.contains(LeavesBlock.PERSISTENT) && !s.get(LeavesBlock.PERSISTENT)) n++;
            if (n >= 3) return n;
        }
        return n;
    }

    static void breakAll(ServerPlayerEntity p, ServerWorld w, List<BlockPos> list, ItemStack tool) {
        busy = true;
        try {
            Profile pr = Data.I.profile(p);
            for (BlockPos b : list) {
                if (tool.isEmpty() || (tool.isDamageable() && tool.getDamage() >= tool.getMaxDamage() - 1)) break;
                if (!Claims.allowed(p, w, b)) continue;
                BlockState s = w.getBlockState(b);
                if (s.isAir() || !p.canHarvest(s)) continue;
                var be = w.getBlockEntity(b);
                w.breakBlock(b, false, p);
                net.minecraft.block.Block.dropStacks(s, w, b, be, p, tool);
                s.onStacksDropped(w, b, tool, true);
                tool.damage(1, p, EquipmentSlot.MAINHAND);
                pr.blocksMined++;
            }
            Economy.progress(p, "mine", list.size());
        } finally { busy = false; }
    }

    // ================================================================ player heads

    public static void dropHead(ServerPlayerEntity victim, ServerPlayerEntity killer) {
        if (!Plugins.on(Plugins.Plugin.PLAYER_HEADS) || killer == null || killer == victim) return;
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponentTypes.PROFILE, ProfileComponent.ofStatic(victim.getGameProfile()));
        head.set(DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(List.of(
            Text.literal("Slain by " + killer.getName().getString()).formatted(Formatting.GRAY))));
        victim.dropStack(victim.getEntityWorld(), head);
    }

    // ================================================================ dragon egg

    static final Identifier EGG_HEALTH = Identifier.of("fracture-smp", "dragon_egg");

    static boolean hasEgg(ServerPlayerEntity p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(Items.DRAGON_EGG)) return true;
        return false;
    }

    public static void clearEgg(ServerPlayerEntity p) {
        var hp = p.getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (hp != null && hp.hasModifier(EGG_HEALTH)) { hp.removeModifier(EGG_HEALTH); if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth()); }
    }

    static void eggTick(MinecraftServer server) {
        if (!Plugins.on(Plugins.Plugin.DRAGON_EGG)) return;
        String holder = "";
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!p.isSpectator() && hasEgg(p)) {
                holder = p.getUuidAsString();
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 60, 0, true, false, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0, true, false, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 60, 0, true, false, true));
                var hp = p.getAttributeInstance(EntityAttributes.MAX_HEALTH);
                if (hp != null && !hp.hasModifier(EGG_HEALTH)) hp.addTemporaryModifier(new EntityAttributeModifier(EGG_HEALTH, 8, EntityAttributeModifier.Operation.ADD_VALUE));
                p.getEntityWorld().spawnParticles(net.minecraft.particle.ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 3, 0.3, 0.5, 0.3, 0.01);
            } else clearEgg(p);
        }
        if (!holder.isEmpty() && !holder.equals(Data.I.eggHolder)) {
            Data.I.eggHolder = holder;
            ServerPlayerEntity h = server.getPlayerManager().getPlayer(UUID.fromString(holder));
            if (h != null) for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
                Msg.toast(o, "🐉 Dragon Egg", h.getName().getString() + " has the Dragon Egg! They glow and have +4 hearts.", "minecraft:dragon_egg");
                Msg.sound(o, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.2f);
            }
        }
    }

    // ================================================================ sit

    static final Set<UUID> SEATS = new HashSet<>();

    public static String sit(ServerPlayerEntity p) {
        String off = Plugins.off(Plugins.Plugin.SIT); if (off != null) return off;
        if (p.hasVehicle()) return "You're already sitting.";
        if (!p.isOnGround()) return "Stand on the ground first.";
        seat(p, p.getX(), p.getY(), p.getZ());
        return null;
    }

    static void seat(ServerPlayerEntity p, double x, double y, double z) {
        ServerWorld w = p.getEntityWorld();
        DisplayEntity.ItemDisplayEntity e = EntityType.ITEM_DISPLAY.create(w, SpawnReason.COMMAND);
        if (e == null) return;
        e.refreshPositionAndAngles(x, y, z, p.getYaw(), 0);
        e.addCommandTag("fracture_seat");
        w.spawnEntity(e);
        SEATS.add(e.getUuid());
        p.startRiding(e, true, false);
        Msg.bar(p, Text.literal("Sneak to stand up.").formatted(Formatting.GRAY));
    }

    /** Right-clicking a stair or bottom slab with an empty hand sits you on it. */
    public static ActionResult useBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (world.isClient() || !(player instanceof ServerPlayerEntity p)) return ActionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        if (!Claims.guard(p, world, pos)) return ActionResult.FAIL;
        if (!Plugins.on(Plugins.Plugin.SIT) || hand != Hand.MAIN_HAND || p.isSneaking() || !p.getMainHandStack().isEmpty() || p.hasVehicle()) return ActionResult.PASS;
        BlockState s = world.getBlockState(pos);
        boolean stair = s.getBlock() instanceof StairsBlock && s.get(StairsBlock.HALF) == BlockHalf.BOTTOM;
        boolean slab = s.getBlock() instanceof SlabBlock && s.get(SlabBlock.TYPE) == SlabType.BOTTOM;
        if (!stair && !slab) return ActionResult.PASS;
        if (!world.getBlockState(pos.up()).getCollisionShape(world, pos.up()).isEmpty()) return ActionResult.PASS;
        if (p.squaredDistanceTo(pos.toCenterPos()) > 9) return ActionResult.PASS;
        seat(p, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return ActionResult.SUCCESS;
    }

    static void seatTick(MinecraftServer server) {
        if (SEATS.isEmpty()) return;
        for (ServerWorld w : server.getWorlds()) {
            for (Iterator<UUID> it = SEATS.iterator(); it.hasNext(); ) {
                Entity e = w.getEntity(it.next());
                if (e == null) continue;
                if (!e.hasPassengers()) { e.discard(); it.remove(); }
            }
        }
    }

    /** Seats left over from a crash or restart. */
    public static void onLoad(Entity e) {
        if (e instanceof DisplayEntity && e.getCommandTags().contains("fracture_seat") && !SEATS.contains(e.getUuid())) e.discard();
    }

    // ================================================================ ender chest

    public static String enderChest(ServerPlayerEntity p) {
        String off = Plugins.off(Plugins.Plugin.ENDER_CHEST); if (off != null) return off;
        var inv = p.getEnderChestInventory();
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory((syncId, pinv, pl) -> GenericContainerScreenHandler.createGeneric9x3(syncId, pinv, inv), Text.translatable("container.enderchest")));
        Msg.sound(p, SoundEvents.BLOCK_ENDER_CHEST_OPEN, 0.7f, 1f);
        return null;
    }

    // ================================================================ tick

    public static void tick(MinecraftServer server) {
        int t = server.getTicks();
        if (t % 20 == 0) eggTick(server);
        if (t % 10 == 0) seatTick(server);
    }
}
