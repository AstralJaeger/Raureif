package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.Test;

class FrostRedrawTest {
    private static final int VIEW = 12;
    private static final int ALL = (2 * VIEW + 1) * (2 * VIEW + 1);

    /** One section with leaves in each chunk. In the east, it is 10 degrees warmer. */
    private static class Forest implements FrostRedraw.Land {
        final Map<Long, Integer> drawn = new HashMap<>();
        final List<Long> redrawn = new ArrayList<>();
        int farthest = 1_000;
        int view = VIEW;
        float shift = Float.NaN;

        static long key(int x, int z) {
            return (long) x << 32 | z & 0xFFFFFFFFL;
        }

        @Override
        public void leaves(int x, int z, LongConsumer sections) {
            if (Math.abs(x) <= farthest && Math.abs(z) <= farthest) {
                sections.accept(key(x, z));
            }
        }

        @Override
        public int look(long section, float shift) {
            int x = (int) (section >> 32);
            return Math.abs(x) > farthest || Math.abs((int) section) > farthest
                    ? 0
                    : 1 + HoarFrost.step(x > 0 ? 10 : 0, shift);
        }

        @Override
        public boolean isDrawn(long section) {
            return true;
        }

        void tick(FrostRedraw redraw, int ticks, int x, boolean isBusy) {
            for (int i = 0; i < ticks; i++) {
                redraw.tick(x, 0, view, shift, this, isBusy, section -> {
                    redrawn.add(section);
                    drawn.put(section, look(section, shift));
                });
            }
        }
    }

    @Test
    void onlyWhatChangesIsDrawnAgain() {
        FrostRedraw redraw = new FrostRedraw();
        Forest forest = new Forest();
        forest.shift = 5;
        forest.tick(redraw, 500, 0, false);
        assertEquals(0, forest.redrawn.size(), "without frost");
        forest.shift = 4.5f;
        forest.tick(redraw, 500, 0, false);
        assertEquals(0, forest.redrawn.size(), "colder, but no frost yet");
        forest.shift = -1;
        forest.tick(redraw, 500, 0, false);
        assertEquals((VIEW + 1) * (2 * VIEW + 1), forest.redrawn.size(), "the cold half");
        assertTrue(forest.redrawn.stream().allMatch(section -> (int) (section >> 32) <= 0), "in the warm half");
        assertEquals(forest.redrawn.size(), forest.drawn.size(), "one of them twice");
        forest.redrawn.clear();
        forest.tick(redraw, 500, 0, false);
        assertEquals(0, forest.redrawn.size(), "nothing has changed since");
        forest.shift = Float.NaN;
        forest.tick(redraw, 500, 0, false);
        assertEquals((VIEW + 1) * (2 * VIEW + 1), forest.redrawn.size(), "switched off");
    }

    @Test
    void theNearestComeFirstAndTheGameIsNotHeldUp() {
        FrostRedraw redraw = new FrostRedraw();
        Forest forest = new Forest();
        forest.shift = 5;
        forest.tick(redraw, 100, 0, false);
        forest.shift = -12;
        forest.tick(redraw, 1, 0, false);
        assertEquals(FrostRedraw.PER_TICK, forest.redrawn.size());
        assertFalse(redraw.isDone());
        assertEquals(Forest.key(0, 0), forest.redrawn.getFirst());
        forest.tick(redraw, FrostRedraw.LONGEST_WAIT, 0, true);
        assertEquals(FrostRedraw.PER_TICK, forest.redrawn.size(), "while the game is busy");
        forest.tick(redraw, 10, 0, true);
        assertEquals(FrostRedraw.PER_TICK + 10, forest.redrawn.size(), "but not for ever");
        forest.tick(redraw, 500, 0, false);
        assertEquals(ALL, forest.drawn.size());
        assertTrue(redraw.isDone());
        double last = 0;
        for (long section : forest.redrawn) {
            double distance = Math.hypot((int) (section >> 32), (int) section);
            assertTrue(distance >= last - 1e-9);
            last = distance;
        }
    }

    /** What is gone is not drawn, and what has come since the last change is right already. */
    @Test
    void chunksComeAndGo() {
        FrostRedraw redraw = new FrostRedraw();
        Forest forest = new Forest();
        forest.farthest = 5;
        forest.shift = -12;
        forest.tick(redraw, 100, 0, false);
        forest.redrawn.clear();
        forest.shift = 20;
        forest.tick(redraw, 1, 0, false);
        forest.farthest = 1;
        forest.tick(redraw, 100, 0, false);
        assertTrue(forest.redrawn.size() <= 9 + FrostRedraw.PER_TICK, "drawn: " + forest.redrawn.size());
        forest.redrawn.clear();
        // The game has drawn these without frost. So they need it later, although nobody has looked at them before.
        forest.farthest = 5;
        forest.tick(redraw, 100, 0, false);
        assertEquals(0, forest.redrawn.size(), "new chunks");
        forest.shift = -12;
        forest.tick(redraw, 100, 0, false);
        assertEquals(11 * 11, forest.redrawn.size(), "new chunks when it gets cold");
        redraw.clear();
        forest.redrawn.clear();
        assertTrue(Float.isNaN(redraw.shown()));
        forest.shift = -30;
        forest.tick(redraw, 100, 0, false);
        assertEquals(11 * 11, forest.redrawn.size(), "in another world, which was drawn before anything was known");
    }

    /**
     * Sodium leaves out what it has not finished for the first time. If it has begun before the frost came, the section would stay
     * green for hours.
     */
    @Test
    void whatIsBeingDrawnForTheFirstTimeIsNotForgotten() {
        int[] time = {0};
        Forest forest = new Forest() {
            /** Takes longer to draw the closer it is. The last ones are never in sight, so nobody ever draws them. */
            @Override
            public boolean isDrawn(long section) {
                int distance = Math.max(Math.abs((int) (section >> 32)), Math.abs((int) section));
                return distance < VIEW && time[0] > 30 - distance;
            }
        };
        FrostRedraw redraw = new FrostRedraw();
        Map<Long, Integer> seen = new HashMap<>();
        for (time[0] = 0; time[0] < 500; time[0]++) {
            redraw.tick(0, 0, VIEW, -12, forest, false, section -> {
                if (forest.isDrawn(section)) {
                    seen.put(section, forest.look(section, -12));
                }
            });
        }
        assertEquals((2 * VIEW - 1) * (2 * VIEW - 1), seen.size());
        assertTrue(redraw.isDone(), "what is never drawn must not wait for ever");
    }

    /** Far away, nobody sees it. Whoever goes there does. */
    @Test
    void whatIsFarAwayIsDrawnWhenThePlayerComesCloser() {
        FrostRedraw redraw = new FrostRedraw();
        Forest forest = new Forest();
        forest.view = 32;
        forest.shift = 20;
        forest.tick(redraw, 500, 0, false);
        forest.shift = -30;
        forest.tick(redraw, 2_000, 0, false);
        int near = 2 * FrostRedraw.FARTHEST + 1;
        assertEquals(near * near, forest.redrawn.size());
        forest.redrawn.clear();
        forest.tick(redraw, 2_000, FrostRedraw.NEW_PLACE - 1, false);
        assertEquals(0, forest.redrawn.size(), "after a few steps");
        forest.tick(redraw, 2_000, FrostRedraw.NEW_PLACE, false);
        assertEquals(FrostRedraw.NEW_PLACE * near, forest.redrawn.size());
        assertTrue(forest.redrawn.stream().allMatch(section -> (int) (section >> 32) > FrostRedraw.FARTHEST));
    }

    /** A section that the game draws while others are still looked at must not be forgotten. */
    @Test
    void whoDrawsUsesTheSameAsTheRest() {
        FrostRedraw redraw = new FrostRedraw();
        Forest forest = new Forest();
        forest.shift = -30;
        forest.tick(redraw, 1, 0, false);
        assertEquals(-30, redraw.shown());
        forest.shift = 20;
        forest.tick(redraw, 1, 0, false);
        assertEquals(-30, redraw.shown(), "before all have been looked at");
        forest.tick(redraw, 500, 0, false);
        assertEquals(20, redraw.shown());
    }
}
