package io.github.astraljaeger.raureif.zeit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class FateTest {
    private static double share(long seed, double limit) {
        int chosen = 0;
        for (int x = -100; x < 100; x++) {
            for (int y = 40; y < 60; y++) {
                for (int z = -100; z < 100; z++) {
                    chosen += Fate.threshold(seed, x, y, z) < limit ? 1 : 0;
                }
            }
        }
        return chosen / (200.0 * 20 * 200);
    }

    @Test
    void asManyAreChosenAsTheShareSays() {
        for (long seed : new long[] {0, 1, -5, 42, Long.MAX_VALUE}) {
            for (double limit : new double[] {0.015, 0.02, 0.04, 0.12, 0.3}) {
                assertEquals(limit, share(seed, limit), 0.03 * limit + 0.0005, "seed " + seed + ", share " + limit);
            }
        }
        assertEquals(0, share(7, 0));
    }

    /** What is saved nowhere must never change, or the walls of all worlds would age a second time in other places. */
    @Test
    void staysTheSameForEver() {
        assertEquals(FIRST, Fate.threshold(0, 0, 64, 0), 1e-12);
        assertEquals(SECOND, Fate.threshold(-123456789L, -17, 100, 3000001), 1e-12);
    }

    private static final double FIRST = 0.7354599886962756;
    private static final double SECOND = 0.9304934489156357;

    @Test
    void dependsOnSeedAndPlace() {
        double here = Fate.threshold(1, 5, 64, 5);
        assertNotEquals(here, Fate.threshold(2, 5, 64, 5));
        assertNotEquals(here, Fate.threshold(1, 6, 64, 5));
        assertNotEquals(here, Fate.threshold(1, 5, 65, 5));
        assertNotEquals(here, Fate.threshold(1, 5, 64, 6));
        assertNotEquals(Fate.threshold(1, 5, 64, 7), Fate.threshold(1, 7, 64, 5));
    }

    /** Patches: beside a chosen block, others are chosen more often than elsewhere, but it is far from solid. */
    @Test
    void chosenPlacesAreALittleCloserTogether() {
        Random random = new Random(1);
        int pairs = 0;
        int chosen = 0;
        for (int i = 0; i < 400_000; i++) {
            int x = random.nextInt(100_000);
            int y = random.nextInt(200);
            int z = random.nextInt(100_000);
            if (Fate.threshold(3, x, y, z) < 0.1) {
                chosen++;
                pairs += Fate.threshold(3, x + 1, y, z) < 0.1 ? 1 : 0;
            }
        }
        double beside = (double) pairs / chosen;
        assertTrue(beside > 0.105 && beside < 0.2, "beside a chosen one: " + beside);
    }
}
