package io.github.astraljaeger.raureif.wetter.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** Chunks of tests that do everything within one tick. */
final class TestChunks {
    private static final long LONGEST_WAIT_NANOS = 10_000_000_000L;

    private TestChunks() {}

    /** Without its entities, no water flows in a chunk. They are loaded on another thread, also if there are none. */
    static void waitForEntities(GameTestHelper helper, BlockPos from, BlockPos to) {
        ServerLevel level = helper.getLevel();
        PersistentEntitySectionManager<?> entities =
                ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
        long start = System.nanoTime();
        level.getServer().managedBlock(() -> {
            entities.tick();
            return areLoaded(level, from, to) || System.nanoTime() - start > LONGEST_WAIT_NANOS;
        });
        helper.assertTrue(areLoaded(level, from, to), "the test needs the entities of its chunks");
    }

    private static boolean areLoaded(ServerLevel level, BlockPos from, BlockPos to) {
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
            for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }
}
