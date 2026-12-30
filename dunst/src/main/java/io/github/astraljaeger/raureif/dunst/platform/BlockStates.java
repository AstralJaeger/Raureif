package io.github.astraljaeger.raureif.dunst.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * States of a block as a datapack names them: {@code {"lit": "true"}}, or with several values that all count,
 * {@code {"blaze": ["fading", "kindled"]}}. All properties must fit. Without any, every state does.
 */
record BlockStates(Map<String, List<String>> values) {
    static final BlockStates ALL = new BlockStates(Map.of());

    private static final Codec<List<String>> ONE_OR_MORE = Codec.withAlternative(
            Codec.STRING.listOf().validate(values -> values.isEmpty()
                    ? DataResult.error(() -> "A list of values must not be empty")
                    : DataResult.success(values)),
            Codec.STRING,
            List::of);

    static final Codec<BlockStates> CODEC =
            Codec.unboundedMap(Codec.STRING, ONE_OR_MORE).xmap(BlockStates::new, BlockStates::values);

    /**
     * The real states, for a fast answer later.
     *
     * @param problem gets each name that the block does not have, such as {@code lit=yes}
     * @return nothing if there is a problem
     */
    Set<BlockState> of(Block block, Consumer<String> problem) {
        Set<BlockState> fitting = new ReferenceOpenHashSet<>(block.getStateDefinition().getPossibleStates());
        boolean isRight = true;
        for (Map.Entry<String, List<String>> part : values.entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(part.getKey());
            Set<Comparable<?>> wanted = new HashSet<>();
            for (String name : part.getValue()) {
                Optional<? extends Comparable<?>> value = property == null ? Optional.empty() : property.getValue(name);
                if (value.isEmpty()) {
                    problem.accept(part.getKey() + "=" + name);
                    isRight = false;
                } else {
                    wanted.add(value.get());
                }
            }
            if (property != null) {
                fitting.removeIf(state -> !wanted.contains(state.getValue(property)));
            }
        }
        return isRight ? fitting : Set.of();
    }
}
