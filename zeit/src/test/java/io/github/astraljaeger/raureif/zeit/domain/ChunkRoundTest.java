package io.github.astraljaeger.raureif.zeit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ChunkRoundTest {
    private static final int SIDE = 2 * ChunkRound.MOST_REACH + 1;

    @ParameterizedTest
    @CsvSource({"0, 0, 0", "-1, -1, 7", "7, -250, 319", "-1875, 1875, 123456789", "13, 4, -5"})
    void eachChunkHasOneTurnPerRound(int x, int z, long start) {
        Map<List<Integer>, Integer> turns = new HashMap<>();
        for (long tick = start; tick < start + ChunkRound.TICKS; tick++) {
            int[] inTick = new int[1];
            ChunkRound.visit(x, z, ChunkRound.MOST_REACH, tick, (chunkX, chunkZ) -> {
                turns.merge(List.of(chunkX, chunkZ), 1, Integer::sum);
                inTick[0]++;
                assertTrue(Math.abs(chunkX - x) <= ChunkRound.MOST_REACH && Math.abs(chunkZ - z) <= ChunkRound.MOST_REACH);
            });
            assertTrue(inTick[0] <= 2, "at once: " + inTick[0]);
        }
        assertEquals(SIDE * SIDE, turns.size());
        assertTrue(turns.values().stream().allMatch(count -> count == 1));
    }

    /** Or somebody who walks could leave chunks out, or give them two turns. */
    @Test
    void turnDoesNotDependOnThePlayer() {
        Map<List<Integer>, Long> ticks = new HashMap<>();
        for (int middle = -30; middle <= 30; middle += 3) {
            for (long tick = 0; tick < ChunkRound.TICKS; tick++) {
                long now = tick;
                ChunkRound.visit(middle, -middle, ChunkRound.MOST_REACH, tick, (x, z) -> {
                    Long before = ticks.put(List.of(x, z), now);
                    assertTrue(before == null || before == now, "another turn at " + x + ", " + z);
                });
            }
        }
    }
}
