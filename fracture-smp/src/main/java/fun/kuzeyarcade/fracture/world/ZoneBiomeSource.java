package fun.kuzeyarcade.fracture.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;

import java.util.List;
import java.util.stream.Stream;

/**
 * Picks biomes from {@link Zones}, so every Far Lands / Underworld area has the biome that matches its land.
 * In the dimension file: {"type": "fracture-smp:zones", "world": "farlands", "biomes": [... in Zones order ...]}
 */
public class ZoneBiomeSource extends BiomeSource {
    public static final MapCodec<ZoneBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("world").forGetter(s -> s.world),
            Biome.REGISTRY_CODEC.listOf().fieldOf("biomes").forGetter(s -> s.biomes)
    ).apply(i, ZoneBiomeSource::new));

    final String world;
    final List<RegistryEntry<Biome>> biomes;
    final boolean far;

    public ZoneBiomeSource(String world, List<RegistryEntry<Biome>> biomes) {
        this.world = world;
        this.biomes = biomes;
        this.far = world.equals("farlands");
    }

    @Override protected MapCodec<? extends BiomeSource> getCodec() { return CODEC; }
    @Override protected Stream<RegistryEntry<Biome>> biomeStream() { return biomes.stream(); }

    @Override
    public RegistryEntry<Biome> getBiome(int x, int y, int z, MultiNoiseUtil.MultiNoiseSampler noise) {
        // x, y, z are in steps of 4 blocks
        int i = far ? Zones.farBiome(x * 4.0, z * 4.0).ordinal() : Zones.under(x * 4.0, z * 4.0).ordinal();
        return biomes.get(Math.min(i, biomes.size() - 1));
    }
}
