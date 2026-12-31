package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class HoarFrostTest {
    /** Plains, by day and at night. The difference is from the season and the night. */
    private static final float PLAINS = 11f;

    private static final int MINUTE = 1_200;

    private static void wait(HoarFrost frost, float target, int ticks) {
        for (int i = 0; i < ticks; i++) {
            frost.tick(target);
        }
    }

    private static int step(HoarFrost frost) {
        return HoarFrost.step(PLAINS, frost.shift());
    }

    @Test
    void itComesInAColdNightAndGoesOnAMildDay() {
        HoarFrost frost = new HoarFrost();
        wait(frost, 2 - PLAINS, 1);
        assertEquals(0, step(frost), "a day at the start of spring");
        wait(frost, -4 - PLAINS, 2 * MINUTE);
        assertEquals(2, step(frost), "the night after it");
        wait(frost, 2 - PLAINS, 2 * MINUTE);
        assertEquals(0, step(frost), "the next day");
        wait(frost, -8 - PLAINS, 2 * MINUTE);
        assertEquals(2, step(frost), "a winter night");
        wait(frost, -2 - PLAINS, 2 * MINUTE);
        assertTrue(step(frost) > 0, "a day in the middle of winter");
    }

    /** Both steps are seen, and nothing is skipped or comes back. */
    @Test
    void itGrowsAndMeltsStepByStep() {
        HoarFrost frost = new HoarFrost();
        wait(frost, 4 - PLAINS, 1);
        int last = 0;
        for (int i = 0; i < 2 * MINUTE; i++) {
            frost.tick(-8 - PLAINS);
            assertTrue(step(frost) == last || step(frost) == last + 1, "from " + last + " to " + step(frost));
            last = step(frost);
        }
        assertEquals(2, last);
        // As after sleeping: at once, it is a warm morning.
        for (int i = 0; i < 2 * MINUTE; i++) {
            frost.tick(4 - PLAINS);
            assertTrue(step(frost) == last || step(frost) == last - 1, "from " + last + " to " + step(frost));
            last = step(frost);
        }
        assertEquals(0, last);
    }

    @Test
    void nothingFlickersCloseToALimit() {
        Random random = new Random(1);
        for (float around = -4; around <= 2; around += 0.1f) {
            HoarFrost frost = new HoarFrost();
            wait(frost, around - PLAINS, 1);
            int changes = 0;
            float last = frost.shift();
            for (int i = 0; i < 20 * MINUTE; i++) {
                frost.tick(around - PLAINS + (random.nextFloat() - 0.5f) * 1.9f);
                changes += frost.shift() == last ? 0 : 1;
                last = frost.shift();
            }
            assertTrue(changes <= 2, changes + " changes around " + around);
        }
    }

    /** Whoever comes later, or looks from the other side of a border, sees the same. */
    @Test
    void itOnlyDependsOnThePlaceAndOneNumber() {
        for (float shift = -30; shift < 10; shift += 0.5f) {
            int last = 2;
            for (float base = -30; base < 40; base += 0.25f) {
                int step = HoarFrost.step(base, shift);
                assertTrue(step <= last, "a warmer place has more");
                last = step;
            }
        }
    }

    @Test
    void unknownMeansNone() {
        HoarFrost frost = new HoarFrost();
        assertTrue(Float.isNaN(frost.shift()));
        assertEquals(0, HoarFrost.step(-50, frost.shift()));
        wait(frost, -20, 1);
        assertEquals(-20, frost.shift(), "at once when it is known");
        wait(frost, Float.NaN, 1);
        assertTrue(Float.isNaN(frost.shift()), "switched off");
        wait(frost, 5, 1);
        assertEquals(5, frost.shift());
        frost.forget();
        assertTrue(Float.isNaN(frost.shift()));
        assertEquals(0, HoarFrost.step(Float.NaN, -20), "an unknown place");
    }
}
