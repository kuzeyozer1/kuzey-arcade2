package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.Codec;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.bot.Schematic;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.Map;

/** Rare Orbital Outposts out in the Far Lands (far from 0,0), each with a loot chest. */
public class OutpostFeature extends Feature<DefaultFeatureConfig> {
    public OutpostFeature(Codec<DefaultFeatureConfig> codec) { super(codec); }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        Config c = Config.I;
        if (!c.outpostsEnabled) return false;
        var random = ctx.getRandom();
        if (random.nextInt(Math.max(1, c.outpostRarity)) != 0) return false;
        StructureWorldAccess world = ctx.getWorld();
        ChunkPos chunk = new ChunkPos(ctx.getOrigin());
        int cx = chunk.getCenterX(), cz = chunk.getCenterZ();
        if ((long) cx * cx + (long) cz * cz < (long) c.outpostMinDistance * c.outpostMinDistance) return false;
        int y = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx, cz);
        BlockPos center = new BlockPos(cx, y, cz);
        BlockState below = world.getBlockState(center.down());
        if (!below.getFluidState().isEmpty() || below.isOf(Blocks.ICE)) return false;
        // reject very steep spots
        int a = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx - 6, cz - 6), b = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx + 6, cz + 6);
        if (Math.abs(a - b) > 6) return false;

        Schematic s = Schematic.outpost(random);
        for (Map.Entry<BlockPos, BlockState> e : s.blocks.entrySet()) {
            BlockPos p = center.add(e.getKey());
            world.setBlockState(p, e.getValue(), Block.NOTIFY_LISTENERS);
            if (e.getKey().getY() == -1) {
                // fill down so it never floats
                BlockPos q = p.down();
                for (int i = 0; i < 8 && (world.isAir(q) || !world.getFluidState(q).isEmpty() || world.getBlockState(q).isReplaceable()); i++) {
                    world.setBlockState(q, Blocks.COBBLED_DEEPSLATE.getDefaultState(), Block.NOTIFY_LISTENERS);
                    q = q.down();
                }
            }
        }
        for (BlockPos rel : s.lootChests) OutpostLoot.fill(world, center.add(rel));
        Data.I.outposts.add(new Data.Loc(world.toServerWorld().getRegistryKey().getValue().toString(), cx, y, cz, 0, 0));
        return true;
    }
}
