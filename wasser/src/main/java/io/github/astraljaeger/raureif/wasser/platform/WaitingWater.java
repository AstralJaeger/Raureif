package io.github.astraljaeger.raureif.wasser.platform;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Knows the loaded chunks of a dimension with water that waits for a source, and wakes it when there is some left. */
final class WaitingWater {
    /** Stored in the dimension itself, so nothing is left of it when that is closed. */
    static final AttachmentType<WaitingWater> TYPE =
            AttachmentType.builder(WaitingWater::new).build();
    static final String NAME = "waiting_water";

    private final LongOpenHashSet chunks = new LongOpenHashSet();

    static WaitingWater of(ServerLevel level) {
        return level.getData(TYPE);
    }

    static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            ChunkWater water = chunk.getExistingDataOrNull(ChunkWater.TYPE);
            if (water != null && water.isWaiting()) {
                of(level).chunks.add(chunk.getPos().toLong());
            }
        }
    }

    static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(TYPE)) {
            of(level).chunks.remove(event.getChunk().getPos().toLong());
        }
    }

    /** @param source the one whose chunk has nothing left. It is the water that waits, or beside it, or feeds a block beside it. */
    void await(ServerLevel level, BlockPos source, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(source.getX() >> 4, source.getZ() >> 4);
        if (chunk == null) {
            return;
        }
        ChunkWater water = chunk.getData(ChunkWater.TYPE);
        if (water.await(chunk.getPos(), pos)) {
            ChunkWater.changed(chunk, water);
        }
        if (water.isWaiting()) {
            chunks.add(chunk.getPos().toLong());
        }
    }

    /** Must be called regularly. Each source that can form wakes one block of water. */
    void wake(ServerLevel level) {
        if (chunks.isEmpty()) {
            return;
        }
        List<LevelChunk> ready = new ArrayList<>();
        for (LongIterator all = chunks.iterator(); all.hasNext(); ) {
            long pos = all.nextLong();
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
            ChunkWater water = chunk == null ? null : chunk.getExistingDataOrNull(ChunkWater.TYPE);
            if (water == null || !water.isWaiting()) {
                all.remove();
            } else if (level.shouldTickBlocksAt(pos)) {
                ready.add(chunk);
            }
        }
        for (LevelChunk chunk : ready) {
            wake(level, chunk);
        }
    }

    private static void wake(ServerLevel level, LevelChunk chunk) {
        ChunkWater water = chunk.getData(ChunkWater.TYPE);
        boolean limited = WaterRules.INSTANCE.isOn();
        double left = limited ? WaterRules.left(level, chunk) : ChunkWater.MOST_WAITING;
        int count = Math.min(water.waiting(), (int) left);
        boolean isAnyAwake = false;
        // In the order in which they were found. Those that a drought stops go to the end.
        for (int i = 0; i < count; i++) {
            BlockPos pos = water.takeFirst(chunk.getPos());
            if (limited && WaterRules.INSTANCE.isStopped(level, pos)) {
                water.await(chunk.getPos(), pos);
                continue;
            }
            // Its own chunk can be a neighbour.
            if (!level.isLoaded(pos)) {
                water.await(chunk.getPos(), pos);
                continue;
            }
            isAnyAwake = true;
            FluidState fluid = level.getFluidState(pos);
            if (fluid.is(WaterRules.LIMITED)) {
                level.scheduleTick(pos, fluid.getType(), 1);
            }
        }
        // Otherwise the game would save the chunk again and again during a drought.
        if (isAnyAwake) {
            ChunkWater.changed(chunk, water);
        }
    }
}
