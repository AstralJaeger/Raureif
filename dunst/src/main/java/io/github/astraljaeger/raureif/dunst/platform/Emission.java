package io.github.astraljaeger.raureif.dunst.platform;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * The smoke that a datapack gives a block. The first case that fits counts, and if none does, the block does not burn. A single
 * case can be written without the list around it.
 */
record Emission(List<Case> cases) {
    /**
     * @param smoke per minute
     * @param state the states that the block must have to burn, such as {@code lit} and {@code true}
     * @param data what its block entity must have saved, for machines that do not show it in their state
     */
    record Case(float smoke, BlockStates state, List<SavedValue> data) {
        static final Codec<Case> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                Codec.floatRange(0, 1_000).fieldOf("smoke").forGetter(Case::smoke),
                                BlockStates.CODEC
                                        .optionalFieldOf("state", BlockStates.ALL)
                                        .forGetter(Case::state),
                                SavedValue.CODEC.optionalFieldOf("data", List.of()).forGetter(Case::data))
                        .apply(instance, Case::new)),
                List.of("smoke", "state", "data"));
    }

    private static final Codec<Emission> ONE_CASE = Case.CODEC.xmap(only -> new Emission(List.of(only)), all -> all.cases.get(0));

    private static final Codec<Emission> SEVERAL_CASES = StrictCodec.of(
            RecordCodecBuilder.create(instance -> instance.group(Case.CODEC
                            .listOf()
                            .validate(cases -> cases.isEmpty()
                                    ? DataResult.error(() -> "There must be at least one case")
                                    : DataResult.success(cases))
                            .fieldOf("cases")
                            .forGetter(Emission::cases))
                    .apply(instance, Emission::new)),
            List.of("cases"));

    /** Decides by the field {@code cases} which form it is, so that a mistake is explained for that form only. */
    static final Codec<Emission> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Emission, T>> decode(DynamicOps<T> ops, T input) {
            boolean isLong = ops.get(input, "cases").result().isPresent();
            return (isLong ? SEVERAL_CASES : ONE_CASE).decode(ops, input);
        }

        @Override
        public <T> DataResult<T> encode(Emission emission, DynamicOps<T> ops, T prefix) {
            return (emission.cases.size() == 1 ? ONE_CASE : SEVERAL_CASES).encode(emission, ops, prefix);
        }
    };

    static final DataMapType<Block, Emission> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "emissions"), Registries.BLOCK, CODEC)
            .build();
}
