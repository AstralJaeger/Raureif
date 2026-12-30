package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.logging.LogUtils;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * All blocks that can age, from the data map. An entry that would change more than the look of a block is left out, and the log
 * says why. So whatever a pack writes, no machine and no building can stop working.
 */
final class AgingBlocks {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Replaced as a whole, because in singleplayer the client reads it too. */
    private static volatile AgingBlocks current = new AgingBlocks();

    private final Map<Block, Forms> aging = new IdentityHashMap<>();
    private final Map<Block, Origin> aged = new IdentityHashMap<>();

    /** What a block turns into, or null if it has no such form. */
    record Forms(@Nullable Block mossy, @Nullable Block cracked) {
        @Nullable
        Block of(AgingKind kind) {
            return kind == AgingKind.MOSSY ? mossy : cracked;
        }
    }

    /** What an aged block was before. */
    record Origin(Block block, AgingKind kind) {}

    private AgingBlocks() {}

    static void onDataMaps(DataMapsUpdatedEvent event) {
        event.ifRegistry(Registries.BLOCK, blocks -> current = compile(blocks, blocks.getDataMap(AgingPath.DATA_MAP)
                .entrySet()
                .stream()
                .sorted(Map.Entry.comparingByKey()) // the same on client and server, whatever is left out
                .collect(Collectors.toMap(
                        entry -> entry.getKey().location(),
                        Map.Entry::getValue,
                        (first, second) -> first,
                        LinkedHashMap::new))));
    }

    @Nullable
    static Forms forms(Block block) {
        return current.aging.get(block);
    }

    @Nullable
    static Origin origin(Block block) {
        return current.aged.get(block);
    }

    /** Whether it is on the list, new or aged. */
    static boolean isKnown(Block block) {
        return forms(block) != null || origin(block) != null;
    }

    /** With facing, water, connections and everything else. */
    static BlockState change(BlockState state, Block to) {
        return to.withPropertiesOf(state);
    }

    static AgingBlocks compile(Registry<Block> blocks, Map<ResourceLocation, AgingPath> paths) {
        AgingBlocks compiled = new AgingBlocks();
        paths.forEach((id, path) -> {
            Block block = blocks.get(id);
            Block mossy = compiled.target(blocks, paths, id, block, path.mossy());
            Block cracked = compiled.target(blocks, paths, id, block, path.cracked());
            if (mossy != null) {
                compiled.aged.put(mossy, new Origin(block, AgingKind.MOSSY));
            }
            if (cracked != null) {
                compiled.aged.putIfAbsent(cracked, new Origin(block, AgingKind.CRACKED));
            }
            if (mossy != null || cracked != null) {
                compiled.aging.put(block, new Forms(mossy, cracked));
            }
        });
        return compiled;
    }

    @Nullable
    private Block target(
            Registry<Block> blocks,
            Map<ResourceLocation, AgingPath> paths,
            ResourceLocation from,
            Block block,
            Optional<ResourceLocation> to) {
        if (to.isEmpty()) {
            return null;
        }
        ResourceLocation id = to.get();
        String problem = !blocks.containsKey(id)
                ? "there is no such block"
                : paths.containsKey(id)
                        ? "that block ages too, and each block may only age once"
                        : aged.containsKey(blocks.get(id))
                                ? "another block turns into it already, so an axe could not know which one to bring back"
                                : SameBlock.difference(block, blocks.get(id));
        if (problem != null) {
            LOGGER.error("{} does not turn into {} with age: {}", from, id, problem);
            return null;
        }
        return blocks.get(id);
    }

    Map<Block, Forms> all() {
        return aging;
    }

    static AgingBlocks current() {
        return current;
    }
}
