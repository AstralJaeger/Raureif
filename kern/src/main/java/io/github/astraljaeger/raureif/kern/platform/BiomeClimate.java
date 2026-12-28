package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * The climate a datapack gives a biome. It is an object in JSON, so that later fields do not break existing packs.
 *
 * @param temperature yearly average by day in degrees Celsius, without altitude cooling
 */
record BiomeClimate(float temperature) {
    private static final float MIN_TEMPERATURE = -100f;
    private static final float MAX_TEMPERATURE = 100f;

    static final Codec<BiomeClimate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.floatRange(MIN_TEMPERATURE, MAX_TEMPERATURE)
                            .fieldOf("temperature")
                            .forGetter(BiomeClimate::temperature))
            .apply(instance, BiomeClimate::new));

    /** Synced for {@link ClientClimate}. Clients without Kern cannot join anyway. */
    static final DataMapType<Biome, BiomeClimate> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(KernMod.ID, "climate"), Registries.BIOME, CODEC)
            .synced(CODEC, false)
            .build();

    /**
     * Yearly average by day in degrees Celsius, from the data map or from the vanilla temperature if the biome has no
     * entry. In a dimension without seasons, it is the same all the time.
     */
    static float yearlyAverage(Holder<Biome> biome) {
        BiomeClimate climate = biome.getData(DATA_MAP);
        return climate != null
                ? climate.temperature()
                : LocalClimate.fromVanilla(biome.value().getBaseTemperature());
    }
}
