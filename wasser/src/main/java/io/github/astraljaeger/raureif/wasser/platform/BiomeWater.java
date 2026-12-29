package io.github.astraljaeger.raureif.wasser.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.wasser.domain.Supply;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * How much water a datapack gives a biome, compared with the settings of the server.
 *
 * @param reserve times the usual reserve
 * @param refill times as much as usual comes back without rain
 * @param rain the same for rain. If it is missing, 1 where rain or snow can fall, and 0 elsewhere.
 * @param endless whether all water renews and costs nothing, as in rivers and oceans
 */
record BiomeWater(float reserve, float refill, Optional<Float> rain, boolean endless) {
    private static final Codec<Float> FACTOR = Codec.floatRange(0, 100);

    private static final BiomeWater USUAL = new BiomeWater(1, 1, Optional.empty(), false);

    static final Codec<BiomeWater> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(
                            FACTOR.optionalFieldOf("reserve", 1f).forGetter(BiomeWater::reserve),
                            FACTOR.optionalFieldOf("refill", 1f).forGetter(BiomeWater::refill),
                            FACTOR.optionalFieldOf("rain").forGetter(BiomeWater::rain),
                            Codec.BOOL.optionalFieldOf("endless", false).forGetter(BiomeWater::endless))
                    .apply(instance, BiomeWater::new)),
            List.of("reserve", "refill", "rain", "endless"));

    static final DataMapType<Biome, BiomeWater> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "water"), Registries.BIOME, CODEC)
            .build();

    private static final int SEA_LEVEL = 64;

    private static BiomeWater of(Holder<Biome> biome) {
        BiomeWater water = biome.getData(DATA_MAP);
        return water == null ? USUAL : water;
    }

    /** Whether the biome of a position makes its water endless. Never looks into another chunk. */
    static boolean isEndless(LevelChunk chunk, BlockPos pos) {
        return isEndless(chunk, pos.getX(), pos.getY(), pos.getZ());
    }

    static boolean isEndless(LevelChunk chunk, int x, int y, int z) {
        return of(chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)))
                .endless;
    }

    /** What a chunk has, by the biome in its middle at sea level. One value for all, so that players can understand it. */
    static Supply supply(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        Holder<Biome> biome = chunk.getNoiseBiome(
                QuartPos.fromBlock(pos.getMiddleBlockX()),
                QuartPos.fromBlock(SEA_LEVEL),
                QuartPos.fromBlock(pos.getMiddleBlockZ()));
        BiomeWater water = of(biome);
        float rain = water.rain.orElseGet(() -> biome.value().hasPrecipitation() ? 1f : 0f);
        return Supply.perMinute(
                Math.max(1, water.reserve * WasserConfig.RESERVE.getAsInt()),
                water.refill * (float) WasserConfig.REFILL.getAsDouble(),
                rain * (float) WasserConfig.RAIN_REFILL.getAsDouble());
    }
}
