package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class ChangeBudgetTest {
    @Test
    void everythingMayHappenBelowTheLimit() {
        ChangeBudget budget = new ChangeBudget(64);
        Random random = new Random(1);
        for (long tick = 0; tick < 1_000; tick++) {
            for (int i = 0; i < 32; i++) {
                assertTrue(budget.take(tick, 2, random.nextFloat()));
            }
        }
    }

    @Test
    void neverMoreThanTheLimitInOneTick() {
        ChangeBudget budget = new ChangeBudget(64);
        Random random = new Random(2);
        for (long tick = 0; tick < 1_000; tick++) {
            int changes = 0;
            for (int i = 0; i < random.nextInt(400); i++) {
                int blocks = 1 + random.nextInt(2);
                changes += budget.take(tick, blocks, random.nextFloat()) ? blocks : 0;
            }
            assertTrue(changes <= 64, "changes: " + changes);
        }
    }

    /** Ten players far apart, always asked in the same order. The last one must not have to wait for the others. */
    @Test
    void orderHardlyMatters() {
        ChangeBudget budget = new ChangeBudget(64);
        Random random = new Random(3);
        int[] changes = new int[10];
        int ticks = 5_000;
        for (long tick = 0; tick < ticks; tick++) {
            for (int player = 0; player < 10; player++) {
                for (int i = 0; i < 24; i++) {
                    changes[player] += budget.take(tick, 1, random.nextFloat()) ? 1 : 0;
                }
            }
        }
        int all = 0;
        for (int player = 0; player < 10; player++) {
            assertEquals(5.4, changes[player] / (double) ticks, 0.3, "player " + player);
            all += changes[player];
        }
        assertTrue(all > 52 * ticks, "the budget must be used: " + all / ticks);
    }

    @Test
    void oldCrowdIsForgotten() {
        ChangeBudget budget = new ChangeBudget(1);
        for (int i = 0; i < 100; i++) {
            budget.take(5, 1, 0.9f);
        }
        assertFalse(budget.take(6, 1, 0.9f));
        assertTrue(budget.take(8, 1, 0.9f));
    }
}
