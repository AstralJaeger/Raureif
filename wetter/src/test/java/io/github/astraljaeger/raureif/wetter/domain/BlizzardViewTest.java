package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BlizzardViewTest {
    /** Five seconds each way, without a jump in any frame. */
    @Test
    void comesAndGoesSlowly() {
        BlizzardView view = new BlizzardView();
        assertFalse(view.isVisible());
        float last = 0;
        for (int tick = 0; tick < 300; tick++) {
            boolean outside = tick < 150;
            view.tick(outside);
            for (float part = 0; part <= 1; part += 0.25f) {
                float amount = view.amount(1, part);
                assertTrue(Math.abs(amount - last) <= 0.0026, "jump in tick " + tick);
                last = amount;
            }
            if (tick == 99) {
                assertEquals(1, last, "after 5 seconds");
            }
        }
        assertEquals(0, last);
        assertFalse(view.isVisible());
        view.tick(true);
        assertTrue(view.isVisible());
        view.reset();
        assertFalse(view.isVisible());
        assertEquals(0, view.amount(1, 1));
    }

    /** For the usual fog, that of the sky, of the Nether, and of blind players and those in darkness. */
    @ParameterizedTest
    @CsvSource({"460.8, 512", "172.8, 192", "28, 32", "18, 21", "0, 192", "9.6, 96", "15, 21.5", "1.25, 5", "0, 4", "11.25, 15", "-8, 96"})
    void neverShowsMoreAndNeverHidesTooMuch(float start, float end) {
        float lastEnd = end;
        float lastStart = start;
        for (int percent = 0; percent <= 100; percent++) {
            float amount = percent / 100f;
            float newEnd = BlizzardView.end(end, amount);
            float newStart = BlizzardView.start(start, end, amount);
            assertTrue(newEnd <= lastEnd && newStart <= lastStart, "further at " + percent);
            assertTrue(newEnd >= Math.min(end, 20.99f), "too close at " + percent + ": " + newEnd);
            assertTrue(newStart < newEnd, "the fog must begin before its end");
            lastEnd = newEnd;
            lastStart = newStart;
        }
        assertEquals(end, BlizzardView.end(end, 0), 0.001);
        assertEquals(start, BlizzardView.start(start, end, 0), 0.001);
        assertEquals(Math.min(end, 21), lastEnd, 0.001);
        if (end <= 21) {
            assertEquals(start, lastStart, "fog that is closer must stay as it is");
        }
    }

    /** Blindness closes in within a second. Its fog must not jump when it gets closer than that of the blizzard. */
    @Test
    void otherFogTakesOverWithoutAJump() {
        float last = BlizzardView.start(0.9f * 40, 40, 1);
        for (float end = 40; end > 5; end -= 0.1f) {
            float start = BlizzardView.start(0.9f * end, end, 1);
            assertTrue(Math.abs(start - last) < 1.1, "from " + last + " to " + start + " at " + end);
            last = start;
        }
    }

    @ParameterizedTest
    @ValueSource(floats = {0, 0.25f, 0.5f, 0.75f, 1})
    void settingMakesItThinner(float strength) {
        BlizzardView view = new BlizzardView();
        for (int tick = 0; tick < 200; tick++) {
            view.tick(true);
        }
        float end = BlizzardView.end(192, view.amount(strength, 0.5f));
        assertEquals(192 * Math.pow(21 / 192.0, strength), end, 0.01);
    }
}
