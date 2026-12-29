package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HailColumnsTest {
    /** WEA-4 counts on it: one storm takes one stage, never two, and leaves out no plant. */
    @ParameterizedTest
    @ValueSource(longs = {1, 10, 256, 300, 2_400, 3_601, 4_800, 40_000})
    void eachColumnHasOneTurn(long duration) {
        for (int chunk = -300; chunk < 300; chunk += 7) {
            long seed = HailColumns.seed(5_000_000_000L + chunk, chunk, -chunk * 3);
            BitSet hit = new BitSet();
            int next = HailColumns.reached(seed, 0, duration);
            assertEquals(0, next);
            for (long elapsed = 0; elapsed < duration; elapsed++) {
                int end = HailColumns.reached(seed, elapsed + 1, duration);
                assertTrue(end >= next && end - next <= HailColumns.COLUMNS / duration + 1, "even speed");
                for (; next < end; next++) {
                    int column = HailColumns.column(seed, next);
                    assertTrue(column >= 0 && column < HailColumns.COLUMNS && !hit.get(column), "column " + column);
                    hit.set(column);
                }
            }
            assertEquals(HailColumns.COLUMNS, hit.cardinality());
        }
    }

    /** Otherwise a server would have nothing to do in most ticks, and everything at once in some. */
    @Test
    void chunksTakeTurns() {
        int[] perTick = new int[2_400];
        int chunks = 0;
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++, chunks++) {
                long seed = HailColumns.seed(1_000_000, x, z);
                for (int tick = 0; tick < perTick.length; tick++) {
                    perTick[tick] += HailColumns.reached(seed, tick + 1, 2_400) - HailColumns.reached(seed, tick, 2_400);
                }
            }
        }
        double average = chunks * 256 / 2_400.0;
        for (int columns : perTick) {
            assertTrue(columns < 2.5 * average, columns + " columns in a tick, on average " + average);
        }
    }

    /** Neighbouring chunks and the next storm must not show the same pattern. */
    @Test
    void ordersDiffer() {
        Set<Integer> orders = new HashSet<>();
        int number = 0;
        for (long start : new long[] {0, 1, 24_000}) {
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++, number++) {
                    long seed = HailColumns.seed(start, x, z);
                    int order = 0;
                    for (int turn = 0; turn < 8; turn++) {
                        order = 31 * order + HailColumns.column(seed, turn);
                    }
                    orders.add(order);
                }
            }
        }
        assertTrue(orders.size() > 0.95 * number, orders.size() + " orders of " + number);
    }
}
