package io.github.astraljaeger.raureif.dunst.platform;


import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * The smoke that a datapack gives a block.
 *
 * @param smoke per minute
 * @param state properties of the block that it must have to burn, such as {@code lit} and {@code true}. If there are none, it
 *     always burns.
 */
record Emission(float smoke, Map<String, String> state) {
    static final Codec<Emission> CODEC = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(
                            Codec.floatRange(0, 1_000).fieldOf("smoke").forGetter(Emission::smoke),
                            Codec.unboundedMap(Codec.STRING, Codec.STRING)
                                    .optionalFieldOf("state", Map.of())
                                    .forGetter(Emission::state))
                    .apply(instance, Emission::new)),
            List.of("smoke", "state"));

    static final DataMapType<Block, Emission> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "emissions"), Registries.BLOCK, CODEC)
            .build();
}
