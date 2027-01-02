package io.github.astraljaeger.raureif.glut.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class WaterTest {
    @Test
    void waterLiesAtTheBottom() {
        assertArrayEquals(new int[] {12_000, 3_000, 0}, Water.share(15_000, new int[] {0, 1, 2}));
        assertArrayEquals(new int[] {0, 5_000, 5_000}, Water.share(10_000, new int[] {1, 0, 0}));
        assertArrayEquals(new int[] {1, 1, 0, 0}, Water.share(2, new int[] {0, 0, 0, 0}));
    }

    /** Also if a part of it is not loaded, so that layers have a different number of blocks. */
    @Test
    void noneIsLostOrMade() {
        Random random = new Random(1);
        for (int run = 0; run < 10_000; run++) {
            int[] layers = random.ints(1 + random.nextInt(63), 0, Joining.HIGHEST).toArray();
            int total = random.nextInt(layers.length * Water.MOST + 1);
            int[] shares = Water.share(total, layers);
            assertEquals(total, Arrays.stream(shares).sum());
            assertTrue(Arrays.stream(shares).allMatch(share -> share >= 0 && share <= Water.MOST), Arrays.toString(shares));
        }
        assertThrows(IllegalArgumentException.class, () -> Water.share(Water.MOST + 1, new int[] {0}));
    }

    /** As in the guide: ten minutes of rain for one layer, and forty of snow. */
    @Test
    void rainFillsALayer() {
        assertEquals(Water.MOST, Water.collected(10 * 60 * 20, false));
        assertEquals(Water.MOST, Water.collected(40 * 60 * 20, true));
    }
}
