package io.github.astraljaeger.raureif.dunst.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HazeViewTest {
    private final HazeView view = new HazeView();

    private void ticks(int count, float wanted, int depth) {
        for (int i = 0; i < count; i++) {
            view.tick(wanted, depth);
        }
    }

    @Test
    void followsSlowly() {
        assertFalse(view.isVisible());
        ticks(1, 1, 0);
        assertTrue(view.isVisible());
        assertEquals(0, view.amount(1, 0));
        assertEquals(0.01f, view.amount(1, 1), 1e-6);
        ticks(200, 1, 0);
        assertEquals(1, view.amount(1, 1), 1e-5);
        // Into another chunk, into a cave, or out of the smoke: never more than a hundredth per tick.
        for (float[] place : new float[][] {{0.3f, 0}, {0.3f, 100}, {1, 0}, {0, 0}}) {
            for (int i = 0; i < 120; i++) {
                float before = view.amount(1, 1);
                view.tick(place[0], (int) place[1]);
                assertEquals(before, view.amount(1, 0), 1e-6, "no jump between two ticks");
                assertEquals(before, view.amount(1, 1), 0.010001);
            }
        }
        assertFalse(view.isVisible());
    }

    @Test
    void cavesAreClear() {
        ticks(200, 1, 8);
        assertEquals(1, view.amount(1, 1), 1e-5, "in a house or below trees");
        ticks(200, 1, 16);
        assertEquals(0.5, view.amount(1, 1), 1e-5);
        ticks(200, 1, 24);
        assertFalse(view.isVisible());
        ticks(200, 1, -500);
        assertEquals(1, view.amount(1, 1), 1e-5, "high above the ground");
    }

    /** The number comes from the server. */
    @Test
    void noServerCanTakeTheWholeView() {
        ticks(2_000, 1e7f, 0);
        assertEquals(1, view.amount(1, 1), 1e-5);
        ticks(200, -1e7f, 0);
        assertFalse(view.isVisible());
    }

    @Test
    void settingAtZeroChangesNothing() {
        ticks(200, 1, 0);
        float amount = view.amount(0, 0.5f);
        assertEquals(0, amount);
        assertEquals(192, HazeView.end(192, amount));
        assertEquals(172.8f, HazeView.start(172.8f, 192, amount));
        assertArrayEquals(new float[] {0.7f, 0.8f, 1}, HazeView.colour(0.7f, 0.8f, 1, amount));
    }

    @Test
    void hazeOnlyHasAColour() {
        assertEquals(192, HazeView.end(192, 0.25f));
        assertTrue(HazeView.start(172.8f, 192, 0.25f) < 172.8f, "it begins closer");
        assertEquals(64, HazeView.end(192, 1), 1e-3);
        assertEquals(64, HazeView.end(512, 1), 1e-3);
    }

    /** Blindness, darkness and the fog of a short view stay as they are. */
    @Test
    void neverBringsOtherFogFurtherAway() {
        for (float usualEnd : new float[] {5, 32, 64, 65, 96, 192, 512}) {
            for (float usualStart : new float[] {-8, 0, usualEnd * 0.05f, usualEnd * 0.9f}) {
                float lastEnd = Float.MAX_VALUE;
                for (float amount = 0; amount <= 1; amount += 0.01f) {
                    float end = HazeView.end(usualEnd, amount);
                    float start = HazeView.start(usualStart, usualEnd, amount);
                    assertTrue(end <= usualEnd && end >= Math.min(usualEnd, 63.99f), "end");
                    assertTrue(start <= usualStart && start < end, "start");
                    assertTrue(end <= lastEnd + 1e-3, "no way back");
                    lastEnd = end;
                    if (usualEnd <= 64) {
                        assertEquals(usualStart, start);
                        assertEquals(usualEnd, end);
                    }
                }
            }
        }
    }

    @Test
    void nightsStayDark() {
        float[] night = HazeView.colour(0.02f, 0.03f, 0.05f, 1);
        for (float part : night) {
            assertTrue(part >= 0 && part < 0.06f);
        }
        float[] black = HazeView.colour(0, 0, 0, 1);
        assertArrayEquals(new float[] {0, 0, 0}, black);
        for (float part : HazeView.colour(1, 1, 1, 1)) {
            assertTrue(part <= 1);
        }
    }

    @Test
    void anotherWorldBeginsWithoutIt() {
        ticks(200, 1, 0);
        view.reset();
        assertFalse(view.isVisible());
    }
}
