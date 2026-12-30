package io.github.astraljaeger.raureif.dunst.platform;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Finds what burns in a chunk. It looks at the blocks of all block entities, but only at their state, because most of them belong
 * to other mods. Only if an entry of the data map asks for saved data, it lets that machine write them down, as the game does when
 * it saves the chunk, and at most once a minute. Nothing here changes anything. Only for the server thread.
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

    /**
     * Blocks that heat a furnace beside them with electricity. While one of them runs, the furnace looks lit, but burns nothing.
     */
    static final TagKey<Block> ELECTRIC_HEATERS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "electric_heaters"));

    /** An entry of the data map with the real states of the block. */
    record Rule(List<Case> cases) {
        static final Rule NEVER = new Rule(List.of());

        record Case(float smoke, Set<BlockState> states, List<SavedValue> data) {}
    }

    /**
     * What the saved data of a machine said the last time.
     *
     * @param tick of {@link DunstMod#ticks}
     */
    private record Reading(long tick, float smoke) {}

    /** By machine, and forgotten with it. Whoever asks more often than once a minute gets the same answer again. */
    private static final Map<BlockEntity, Reading> READINGS = new MapMaker().weakKeys().makeMap();

    /** Blocks whose saved data do not have what the data map asks for. Only so that the log says it once. */
    private static final Set<Block> INCOMPLETE = new HashSet<>();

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
        List<Source> found = new ArrayList<>(0);
        List<Map.Entry<BlockPos, BlockEntity>> toAsk = new ArrayList<>(0);
        for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
            float smoke = smoke(chunk, entry.getKey(), entry.getValue(), false);
            if (Float.isNaN(smoke)) {
                toAsk.add(Map.entry(entry.getKey(), entry.getValue()));
            } else {
                add(found, chunk, entry, smoke);
            }
        }
        // Afterwards, because a machine that saves its data could look for others and so create them.
        for (Map.Entry<BlockPos, BlockEntity> entry : toAsk) {
            add(found, chunk, entry, smoke(chunk, entry.getKey(), entry.getValue(), true));
        }
        return found;
    }

    private static void add(List<Source> found, LevelChunk chunk, Map.Entry<BlockPos, BlockEntity> entry, float smoke) {
        if (smoke > 0 && !isHeatedByElectricity(chunk, entry.getKey(), entry.getValue())) {
            found.add(new Source(entry.getKey(), smoke));
        }
    }

    /**
     * @param mayAsk whether the machine may be asked for its saved data
     * @return NaN if it would have to be asked, but must not
     */
    private static float smoke(LevelChunk chunk, BlockPos pos, BlockEntity machine, boolean mayAsk) {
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
            if (isIgnored(block)) {
                return 0;
            }
            Rule rule = rules.get(block);
            if (rule != null) {
                return smoke(rule, chunk, state, machine, mayAsk);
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

    /** By the data map. */
    private static float smoke(Rule rule, LevelChunk chunk, BlockState state, BlockEntity machine, boolean mayAsk) {
        CompoundTag saved = null;
        float smoke = 0;
        for (Rule.Case part : rule.cases) {
            if (!part.states.contains(state)) {
                continue;
            }
            if (!part.data.isEmpty() && saved == null) {
                Reading last = READINGS.get(machine);
                if (last != null && DunstMod.ticks() - last.tick < LoadedChunks.TICKS_PER_ROUND) {
                    return last.smoke;
                }
                if (!mayAsk) {
                    return Float.NaN;
                }
                saved = machine.saveCustomOnly(chunk.getLevel().registryAccess());
            }
            SavedValue.Answer answer = check(part.data, saved, state.getBlock());
            if (answer == SavedValue.Answer.MISSING) {
                break;
            }
            if (answer == SavedValue.Answer.YES) {
                smoke = part.smoke;
                break;
            }
        }
        if (saved != null) {
            READINGS.put(machine, new Reading(DunstMod.ticks(), smoke));
        }
        return smoke;
    }

    /** @param saved null if nothing is asked for */
    private static SavedValue.Answer check(List<SavedValue> data, @Nullable CompoundTag saved, Block block) {
        for (SavedValue value : data) {
            SavedValue.Answer answer = value.check(saved);
            if (answer == SavedValue.Answer.MISSING && INCOMPLETE.add(block)) {
                LOGGER.error(
                        "The data map {} is wrong for {}: this block does not save \"{}\". It gives off no smoke.",
                        Emission.DATA_MAP.id(),
                        BuiltInRegistries.BLOCK.getKey(block),
                        value.name());
            }
            if (answer != SavedValue.Answer.YES) {
                return answer;
            }
        }
        return SavedValue.Answer.YES;
    }

    private static boolean isIgnored(Block block) {
        List<? extends String> mods = DunstConfig.IGNORED_MODS.get();
        return !mods.isEmpty() && mods.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    /** Never loads a chunk. A heater that is not loaded does not run anyway. */
    private static boolean isHeatedByElectricity(LevelChunk chunk, BlockPos pos, BlockEntity machine) {
        if (!(machine instanceof AbstractFurnaceBlockEntity) || !(chunk.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        for (Direction side : Direction.values()) {
            BlockPos beside = pos.relative(side);
            LevelChunk there = AirRules.chunk(level, beside.getX() >> 4, beside.getZ() >> 4);
            if (there != null) {
                BlockState heater = there.getBlockState(beside);
                if (heater.is(ELECTRIC_HEATERS) && isRunning(heater)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A block that does not show whether it runs counts as if it did. */
    private static boolean isRunning(BlockState state) {
        boolean showsIt = false;
        for (Property<?> property : state.getProperties()) {
            if (property instanceof BooleanProperty shown && RUNNING.contains(property.getName())) {
                if (state.getValue(shown)) {
                    return true;
                }
                showsIt = true;
            }
        }
        return !showsIt;
    }

    /** Only for tests. */
    static void forgetFailures() {
        FAILED.clear();
        INCOMPLETE.clear();
        READINGS.clear();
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
        if (!rules.containsKey(state.getBlock()) && !isIgnored(state.getBlock())) {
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
            event.ifRegistry(Registries.BLOCK, blocks -> {
                rules = compile(blocks);
                INCOMPLETE.clear();
                READINGS.clear();
            });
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

    /** A block with a wrong state gives off no smoke at all, and the log says why. */
    static Rule compile(Block block, Emission emission) {
        boolean[] isWrong = {false};
        List<Rule.Case> cases = new ArrayList<>();
        for (Emission.Case part : emission.cases()) {
            Set<BlockState> states = part.state().of(block, wrong -> {
                isWrong[0] = true;
                LOGGER.error(
                        "The data map {} is wrong for {}: this block has no state {}. It gives off no smoke.",
                        Emission.DATA_MAP.id(),
                        BuiltInRegistries.BLOCK.getKey(block),
                        wrong);
            });
            cases.add(new Rule.Case(part.smoke(), states, part.data()));
        }
        return isWrong[0] ? Rule.NEVER : new Rule(List.copyOf(cases));
    }
}
