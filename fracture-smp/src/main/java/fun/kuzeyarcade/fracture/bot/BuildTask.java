package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.world.OutpostLoot;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.*;

/** Bots walk around and build a schematic block by block. More bots = faster. */
public class BuildTask {
    static final List<BuildTask> ACTIVE = new ArrayList<>();

    final ServerWorld world; final Schematic schem; final BlockPos origin; final List<BotEntity> bots; final ServerPlayerEntity owner;
    final List<Map.Entry<BlockPos, BlockState>> todo;
    final Map<BotEntity, Integer> current = new HashMap<>();
    final Map<BotEntity, Integer> waited = new HashMap<>();
    int next = 0, placed = 0, t = 0;

    BuildTask(ServerWorld world, Schematic schem, BlockPos origin, List<BotEntity> bots, ServerPlayerEntity owner) {
        this.world = world; this.schem = schem; this.origin = origin; this.bots = bots; this.owner = owner;
        this.todo = new ArrayList<>(schem.blocks.entrySet());
        for (BotEntity b : bots) { b.mode = BotMode.BUILD; b.setTarget(null); }
    }

    public static String start(ServerWorld world, Schematic s, BlockPos origin, List<BotEntity> bots, ServerPlayerEntity owner) {
        if (bots.isEmpty()) return "No builder bots.";
        for (BuildTask t : ACTIVE) for (BotEntity b : bots) if (t.bots.contains(b)) return b.botName + " is already building.";
        ACTIVE.add(new BuildTask(world, s, origin, bots, owner));
        return null;
    }

    public static int stopAll() {
        int n = ACTIVE.size();
        for (BuildTask t : ACTIVE) t.finish(false);
        ACTIVE.clear();
        return n;
    }

    public static List<String> describe() {
        List<String> out = new ArrayList<>();
        for (BuildTask t : ACTIVE) out.add(t.schem.name + " " + t.placed + "/" + t.todo.size());
        return out;
    }

    static void tickAll() { ACTIVE.removeIf(BuildTask::tick); }

    boolean tick() {
        t++;
        bots.removeIf(b -> b.isRemoved() || !b.isAlive());
        if (bots.isEmpty()) { finish(false); return true; }
        for (BotEntity b : bots) {
            Integer idx = current.get(b);
            if (idx == null) {
                if (next >= todo.size()) continue;
                idx = next++;
                current.put(b, idx);
                waited.put(b, 0);
            }
            var e = todo.get(idx);
            BlockPos at = origin.add(e.getKey());
            BlockState state = e.getValue();
            b.buildMoveTo(at);
            b.lookAtBlock(at);
            ItemStack hold = new ItemStack(state.getBlock().asItem());
            if (!ItemStack.areItemsEqual(b.getMainHandStack(), hold)) b.equipStack(EquipmentSlot.MAINHAND, hold);
            int w = waited.merge(b, 1, Integer::sum);
            if (w > 80) { // stuck: hop next to it
                b.refreshPositionAndAngles(at.getX() + 0.5, at.getY() + 1, at.getZ() - 1.5, b.getYaw(), 0);
                waited.put(b, 0);
            }
            boolean close = b.getEyePos().squaredDistanceTo(at.toCenterPos()) < 4.8 * 4.8;
            if (close && w >= 3) {
                place(b, at, state, e.getKey());
                current.remove(b);
            }
        }
        if (owner != null && t % 20 == 0)
            Msg.bar(owner, Text.literal("⚒ Building " + schem.name + ": " + placed + "/" + todo.size()).formatted(Formatting.GOLD));
        if (next >= todo.size() && current.isEmpty()) { finish(true); return true; }
        return false;
    }

    void place(BotEntity b, BlockPos at, BlockState state, BlockPos rel) {
        if (!world.getBlockState(at).equals(state)) {
            world.setBlockState(at, state, Block.NOTIFY_ALL);
            if (!state.isAir()) {
                var snd = state.getSoundGroup();
                world.playSound(null, at, snd.getPlaceSound(), SoundCategory.BLOCKS, 0.7f, snd.getPitch() * 0.9f);
            }
        }
        if (schem.lootChests.contains(rel)) OutpostLoot.fill(world, at);
        b.swingHand(Hand.MAIN_HAND);
        placed++;
    }

    void finish(boolean done) {
        for (BotEntity b : bots) {
            if (b.isRemoved()) continue;
            b.mode = b.owner != null ? BotMode.FOLLOW : BotMode.IDLE;
            if (b.owner != null) b.follow = b.owner;
            b.equipGear();
        }
        if (owner != null && done) Msg.toast(owner, "⚒ Build finished", schem.name + " (" + placed + " blocks)", "minecraft:bricks");
    }
}
