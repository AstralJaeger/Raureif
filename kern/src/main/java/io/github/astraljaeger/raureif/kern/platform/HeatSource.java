package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * When a block gives heat, from a datapack. For blocks that show it in another way than with {@code lit}. All others only need
 * the tag {@link HeatSources#TAG}.
 *
 * @param state the states in which it is hot. If there are none, it always is.
 */
record HeatSource(BlockStates state) {
    static final Codec<HeatSource> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(BlockStates.CODEC
                            .optionalFieldOf("state", BlockStates.ALL)
                            .forGetter(HeatSource::state))
                    .apply(instance, HeatSource::new)),
            List.of("state"));

    static final DataMapType<Block, HeatSource> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(KernMod.ID, "heat_sources"), Registries.BLOCK, CODEC)
            .build();
}
