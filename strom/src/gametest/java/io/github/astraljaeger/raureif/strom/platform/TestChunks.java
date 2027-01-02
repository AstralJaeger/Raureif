package io.github.astraljaeger.raureif.strom.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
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
}
