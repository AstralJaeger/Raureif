package io.github.astraljaeger.raureif.dunst.platform;


import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Finds what burns in a chunk. It looks at the blocks of all block entities, but only at their state and never calls into a block
 * entity, because most of them belong to other mods. Nothing here changes anything.
 */
final class Burning {
    /** Smoke per minute of a furnace, also for those of other mods that work like one. */
    private static final float FURNACE = 1f;

    /** What most mods call the state in which a machine runs. It does not say whether it burns fuel or needs electricity. */
    private static final Set<String> RUNNING = Set.of("lit", "active", "powered", "burning", "working", "running", "on");

    private static final Logger LOGGER = LogUtils.getLogger();

    /** How to read a block. Tests replace it, because nothing in the game fails here. */
    interface Reader {
        BlockState read(LevelChunk chunk, BlockPos pos);
    }

    static Reader reader = LevelChunk::getBlockState;

    /** By block, from the data map. Replaced as a whole. */
    static Map<Block, Rule> rules = Map.of();

    /** Blocks, or classes of block entities if not even the block is known, that have failed once. */
    private static final Set<Object> FAILED = new HashSet<>();

    /** An entry of the data map with the real properties of the block. */
    record Rule(float smoke, Map<Property<?>, Comparable<?>> state) {
        private boolean matches(BlockState block) {
            for (Map.Entry<Property<?>, Comparable<?>> part : state.entrySet()) {
                if (!part.getValue().equals(block.getValue(part.getKey()))) {
                    return false;
                }
            }
            return true;
        }
    }

    private Burning() {}

    /** All smoke of a minute, after the filters. */
    static double smoke(ServerLevel level, LevelChunk chunk, Filters filters) {
        double sum = 0;
        for (Source source : sources(chunk)) {
            sum += filters.apply(level, source.pos, source.smoke);
        }
        return sum;
    }

    record Source(BlockPos pos, float smoke) {}

    /** In a list, because a filter of another mod could change the blocks while this is still looking for more. */
    static List<Source> sources(LevelChunk chunk) {
        List<Source> found = List.of();
        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
            float smoke = smoke(chunk, entry.getKey(), entry.getValue());
            if (smoke > 0) {
                found = found.isEmpty() ? new ArrayList<>() : found;
                found.add(new Source(entry.getKey(), smoke));
            }
        }
        return found;
    }

    private static float smoke(LevelChunk chunk, BlockPos pos, BlockEntity machine) {
        Block block = null;
        try {
            if (!FAILED.isEmpty() && FAILED.contains(machine.getClass())) {
                return 0;
            }
            BlockState state = reader.read(chunk, pos);
            block = state.getBlock();
            if (!FAILED.isEmpty() && FAILED.contains(block)) {
                return 0;
            }
            Rule rule = rules.get(block);
            if (rule != null) {
                return rule.matches(state) ? rule.smoke : 0;
            }
            return machine instanceof AbstractFurnaceBlockEntity
                            && state.hasProperty(BlockStateProperties.LIT)
                            && state.getValue(BlockStateProperties.LIT)
                    ? FURNACE
                    : 0;
        } catch (RuntimeException | LinkageError e) {
            FAILED.add(block == null ? machine.getClass() : block);
            LOGGER.error(
                    "Could not find out whether {} at {} burns. Blocks like this give off no smoke until the game is restarted.",
                    block == null ? machine.getClass().getName() : BuiltInRegistries.BLOCK.getKey(block),
                    pos.toShortString(),
                    e);
            return 0;
        }
    }

    /** Only for tests. */
    static void forgetFailures() {
        FAILED.clear();
    }

    /**
     * Machines in a chunk that seem to run and have no entry in the data map, so that somebody can decide whether they burn
     * something. By the name of the block and its property.
     */
    static Map<String, Integer> unknown(LevelChunk chunk) {
        Map<String, Integer> found = new TreeMap<>();
        chunk.getBlockEntities().forEach((pos, machine) -> {
            if (!(machine instanceof AbstractFurnaceBlockEntity)) {
                try {
                    String name = running(reader.read(chunk, pos));
                    if (name != null) {
                        found.merge(name, 1, Integer::sum);
                    }
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.debug("Could not read the block at {}", pos, e); // the log already names it
                }
            }
        });
        return found;
    }

    @Nullable
    private static String running(BlockState state) {
        if (!rules.containsKey(state.getBlock())) {
            for (Property<?> property : state.getProperties()) {
                if (RUNNING.contains(property.getName()) && Boolean.TRUE.equals(state.getValue(property))) {
                    return BuiltInRegistries.BLOCK.getKey(state.getBlock()) + "[" + property.getName() + "=true]";
                }
            }
        }
        return null;
    }

    // The data map

    static void onDataMaps(DataMapsUpdatedEvent event) {
        if (event.getCause() == DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD) {
            event.ifRegistry(Registries.BLOCK, blocks -> rules = compile(blocks));
        }
    }

    private static Map<Block, Rule> compile(Registry<Block> blocks) {
        Map<Block, Rule> compiled = new IdentityHashMap<>();
        blocks.getDataMap(Emission.DATA_MAP).forEach((key, emission) -> {
            Block block = blocks.getOrThrow(key);
            compiled.put(block, compile(block, emission));
        });
        return compiled;
    }

    /** A block with a wrong state gives off no smoke, and the log says why. */
    static Rule compile(Block block, Emission emission) {
        Map<Property<?>, Comparable<?>> state = new HashMap<>();
        for (Map.Entry<String, String> part : emission.state().entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(part.getKey());
            Optional<? extends Comparable<?>> value =
                    property == null ? Optional.empty() : property.getValue(part.getValue());
            if (value.isEmpty()) {
                LOGGER.error(
                        "The data map {} is wrong for {}: this block has no state {}={}. It gives off no smoke.",
                        Emission.DATA_MAP.id(),
                        BuiltInRegistries.BLOCK.getKey(block),
                        part.getKey(),
                        part.getValue());
                return new Rule(0, Map.of());
            }
            state.put(property, value.get());
        }
        return new Rule(emission.smoke(), state);
    }
}
