package io.github.astraljaeger.raureif.wasser.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Waits for what other threads do: they generate and load chunks, read creatures and calculate light. The test server
 * does not pause between its ticks, so hundreds of them can be over before those threads had any time. Tests must
 * therefore never count ticks for this.
 */
final class TestChunks {
    private TestChunks() {}

    /**
     * Ends the waiting if the progress has not changed for a minute of real time. How long everything takes together does
     * not matter, so a slow machine only makes a test slower.
     */
    static final class Patience {
        static final long LONGEST_STALL_NANOS = 60_000_000_000L;

        private Object last;
        private long since = System.nanoTime();

        /** @param progress anything that is different as soon as something has moved on */
        boolean isOver(Object progress) {
            if (!progress.equals(last)) {
                last = progress;
                since = System.nanoTime();
            }
            return System.nanoTime() - since > LONGEST_STALL_NANOS;
        }
    }

    /**
     * For all chunks between two corners, at the beginning of a test and before it changes anything. Before their creatures
     * are loaded, even if there are none, water neither flows nor freezes. The light can still be that of the lamps and
     * roofs of another test, because several share a chunk.
     */
    static void settle(GameTestHelper helper, BlockPos from, BlockPos to) {
        ServerLevel level = helper.getLevel();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(from), new ChunkPos(to))
                .toList();
        waitForChunks(helper, chunks, chunk -> level.areEntitiesLoaded(chunk.toLong()));
        waitForLight(helper, from, to);
    }

    /**
     * Loads the chunks around a test, until the creatures there move. The framework itself only waits for the chunk of the
     * test. It releases these chunks after the batch.
     */
    static void loadAround(GameTestHelper helper, int radius) {
        ServerLevel level = helper.getLevel();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(helper.absolutePos(BlockPos.ZERO)), radius)
                .toList();
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        waitForChunks(
                helper,
                chunks,
                chunk -> level.areEntitiesLoaded(chunk.toLong())
                        && level.isPositionEntityTicking(chunk.getWorldPosition()));
    }

    private static void waitForChunks(GameTestHelper helper, List<ChunkPos> chunks, Predicate<ChunkPos> isReady) {
        ServerLevel level = helper.getLevel();
        PersistentEntitySectionManager<?> entities =
                ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
        List<ChunkPos> missing = new ArrayList<>(chunks);
        Patience patience = new Patience();
        level.getServer().managedBlock(() -> {
            // The server itself leaves these tasks for later if it is behind its schedule.
            while (level.getChunkSource().pollTask()) {}
            entities.tick();
            missing.removeIf(isReady);
            return missing.isEmpty()
                    || patience.isOver(
                            List.of(missing.size(), level.getChunkSource().getLoadedChunksCount()));
        });
        helper.assertTrue(missing.isEmpty(), "chunks are not ready: " + missing);
    }

    /** Until the light in all chunks between two corners fits their blocks. */
    static void waitForLight(GameTestHelper helper, BlockPos from, BlockPos to) {
        ServerLevel level = helper.getLevel();
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        List<CompletableFuture<?>> missing = new ArrayList<>();
        ChunkPos.rangeClosed(new ChunkPos(from), new ChunkPos(to))
                .forEach(chunk -> missing.add(light.waitForPendingTasks(chunk.x, chunk.z)));
        Patience patience = new Patience();
        level.getServer().managedBlock(() -> {
            light.tryScheduleUpdate(); // the task may only arrive now
            missing.removeIf(CompletableFuture::isDone);
            return missing.isEmpty() || patience.isOver(missing.size());
        });
        helper.assertTrue(missing.isEmpty(), "light is not ready in " + missing.size() + " chunks");
    }
}
