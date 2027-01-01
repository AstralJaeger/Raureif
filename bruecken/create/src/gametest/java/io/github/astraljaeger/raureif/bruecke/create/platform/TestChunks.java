package io.github.astraljaeger.raureif.bruecke.create.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Waits for the threads that generate and load chunks. The test server does not pause between its ticks, so hundreds of them can
 * be over before those threads had any time. Tests must therefore never count ticks for this.
 */
final class TestChunks {
    /** Of real time without any progress. How long everything takes together does not matter. */
    private static final long LONGEST_STALL_NANOS = 60_000_000_000L;

    private TestChunks() {}

    /**
     * Loads the chunks around a test, until entities move there. The framework itself only waits for the chunk of the test. It
     * releases these chunks after the batch.
     */
    static void loadAround(GameTestHelper helper, int radius) {
        ServerLevel level = helper.getLevel();
        List<ChunkPos> missing = new ArrayList<>(
                ChunkPos.rangeClosed(new ChunkPos(helper.absolutePos(BlockPos.ZERO)), radius).toList());
        missing.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        PersistentEntitySectionManager<?> entities =
                ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
        Object[] last = new Object[1];
        long[] since = {System.nanoTime()};
        level.getServer().managedBlock(() -> {
            // The server itself leaves these tasks for later if it is behind its schedule.
            while (level.getChunkSource().pollTask()) {}
            entities.tick();
            missing.removeIf(chunk -> level.areEntitiesLoaded(chunk.toLong())
                    && level.isPositionEntityTicking(chunk.getWorldPosition()));
            Object progress = List.of(missing.size(), level.getChunkSource().getLoadedChunksCount());
            if (!progress.equals(last[0])) {
                last[0] = progress;
                since[0] = System.nanoTime();
            }
            return missing.isEmpty() || System.nanoTime() - since[0] > LONGEST_STALL_NANOS;
        });
        helper.assertTrue(missing.isEmpty(), "chunks are not ready: " + missing);
    }
}
