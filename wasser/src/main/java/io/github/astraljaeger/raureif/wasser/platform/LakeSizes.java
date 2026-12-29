package io.github.astraljaeger.raureif.wasser.platform;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.jetbrains.annotations.Nullable;

/**
 * Measures how large some water is, and remembers it for a while, so that a machine can ask in every tick. Kept with the
 * dimension and never saved.
 */
final class LakeSizes {
    /** Stored in the dimension itself, so nothing is left of it when that is closed. */
    static final AttachmentType<LakeSizes> TYPE =
            AttachmentType.builder(LakeSizes::new).build();
    static final String NAME = "lake_sizes";

    /** An answer counts for this long at least, and twice as long at most. */
    static final int MEMORY_TICKS = 200;

    /**
     * Blocks that all dimensions together look at in one tick. The last search may go over it. What does not fit has to wait
     * for a later tick.
     */
    static final int BLOCKS_PER_TICK = 512;

    private static final Long2BooleanOpenHashMap NONE = new Long2BooleanOpenHashMap();

    private static final Direction[] DIRECTIONS = Direction.values();

    private static int budgetTick = -1;
    private static int spent;

    /** All blocks since the game has started, for tests and measurements. */
    static long looked;

    // Two parts, of which the older one is dropped as a whole. So there is no time to store for each block.
    private Long2BooleanOpenHashMap recent = new Long2BooleanOpenHashMap();
    private Long2BooleanOpenHashMap older = new Long2BooleanOpenHashMap();
    private long turnedAt;
    private long olderFrom;

    private void turn(long now) {
        long age = now - turnedAt;
        if (age < 0 || age >= MEMORY_TICKS) {
            older = recent;
            olderFrom = turnedAt;
            recent = new Long2BooleanOpenHashMap();
            turnedAt = now;
        }
        if (now < olderFrom || now - olderFrom >= 2 * MEMORY_TICKS) {
            older = NONE;
        }
    }

    /** Whether this source belongs to large water, or null if nobody has measured it lately. */
    @Nullable
    Boolean remembered(ServerLevel level, BlockPos source) {
        turn(level.getGameTime());
        long key = source.asLong();
        if (recent.containsKey(key)) {
            return recent.get(key);
        }
        return older.containsKey(key) ? older.get(key) : null;
    }

    /**
     * Whether this source belongs to large water, or null if there is no time left for it in this tick.
     *
     * @param isComplete false while one source of this water is missing, which then counts too
     * @param now whether to answer in any case. Only for those who cannot ask again.
     */
    @Nullable
    Boolean isLarge(ServerLevel level, BlockPos source, boolean isComplete, boolean now) {
        Boolean known = remembered(level, source);
        if (known != null) {
            return known;
        }
        known = fromNeighbour(level, source);
        if (known != null) {
            recent.put(source.asLong(), known.booleanValue());
            return known;
        }
        int tick = level.getServer().getTickCount();
        if (tick != budgetTick) {
            budgetTick = tick;
            spent = 0;
        }
        if (spent >= BLOCKS_PER_TICK && !now) {
            return null;
        }
        LongOpenHashSet seen = new LongOpenHashSet();
        int sources = WasserConfig.LARGE_FROM.getAsInt() - (isComplete ? 0 : 1);
        boolean large = reaches(level, source, sources, true, seen);
        spent += seen.size();
        looked += seen.size();
        for (long pos : seen) {
            recent.put(pos, large);
        }
        return large;
    }

    /**
     * What is known of the water beside it, which is the same water. Otherwise each new source and each hole would start a
     * search. Only from the newer part, so that an answer is never handed on for longer than it counts.
     */
    @Nullable
    private Boolean fromNeighbour(ServerLevel level, BlockPos source) {
        for (Direction direction : DIRECTIONS) {
            BlockPos next = source.relative(direction);
            if (recent.containsKey(next.asLong())) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
                if (chunk != null && isWater(chunk.getBlockState(next))) {
                    return recent.get(next.asLong());
                }
            }
        }
        return null;
    }

    /** Only for tests, which do the work of many ticks in one. */
    static void resetBudget() {
        spent = 0;
    }

    /** For commands, which nobody runs in every tick. One hole more or less does not matter there. */
    boolean isLargeNow(ServerLevel level, BlockPos source) {
        Boolean known = remembered(level, source);
        return known != null
                ? known
                : reaches(level, source, WasserConfig.LARGE_FROM.getAsInt(), true, new LongOpenHashSet());
    }

    /**
     * Whether fewer sources than this are connected. Only for small numbers, because nothing is remembered.
     *
     * @param taken a source that does not count, as if it were taken already, or null
     */
    static boolean isSmallerThan(ServerLevel level, BlockPos source, int sources, @Nullable BlockPos taken) {
        LongOpenHashSet seen = new LongOpenHashSet();
        if (taken != null) {
            seen.add(taken.asLong());
        }
        return !reaches(level, source, sources, false, seen);
    }

    /**
     * Follows connected sources. Ice counts as one, because it turns into one when it thaws. Where a chunk is not loaded,
     * the water could go on, so it counts as large. No chunk is loaded for this.
     *
     * @param orEndless whether water that is connected with a river or an ocean counts as well
     */
    private static boolean reaches(
            ServerLevel level, BlockPos source, int sources, boolean orEndless, LongOpenHashSet seen) {
        LongArrayList found = new LongArrayList();
        found.add(source.asLong());
        seen.add(source.asLong());
        LevelChunk chunk = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < found.size(); i++) {
            if (found.size() >= sources) {
                return true;
            }
            long current = found.getLong(i);
            for (Direction direction : DIRECTIONS) {
                long next = BlockPos.offset(current, direction);
                pos.set(next);
                if (level.isOutsideBuildHeight(pos) || seen.contains(next)) {
                    continue;
                }
                int x = pos.getX() >> 4;
                int z = pos.getZ() >> 4;
                if (chunk == null || chunk.getPos().x != x || chunk.getPos().z != z) {
                    chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        return true;
                    }
                }
                if (isWater(chunk.getBlockState(pos))) {
                    if (orEndless && BiomeWater.isEndless(chunk, pos)) {
                        return true;
                    }
                    seen.add(next);
                    found.add(next);
                }
            }
        }
        return found.size() >= sources;
    }

    private static boolean isWater(BlockState state) {
        FluidState fluid = state.getFluidState();
        return fluid.isSource() && fluid.is(WaterRules.LIMITED) || state.is(Blocks.ICE);
    }
}
