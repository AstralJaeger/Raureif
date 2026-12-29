package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.wetter.domain.WindLoop.Action;
import org.junit.jupiter.api.Test;

/** With a sound engine that does what it is told, as long as it wants to. */
class WindLoopTest {
    private final WindLoop loop = new WindLoop();
    private boolean refuses;
    private boolean playing;
    private int starts;
    private float loudest;

    private void ticks(int count, float wanted, boolean audible) {
        for (int i = 0; i < count; i++) {
            float before = loop.volume();
            switch (loop.tick(wanted, audible, playing)) {
                case START -> {
                    assertTrue(!playing, "two at once");
                    assertTrue(loop.volume() > 0, "the game leaves out silent sounds");
                    playing = !refuses;
                    starts++;
                }
                case STOP -> playing = false;
                case NOTHING -> {}
            }
            assertTrue(Math.abs(loop.volume() - before) <= 0.0051, "jump of the volume");
            loudest = Math.max(loudest, loop.volume());
        }
    }

    @Test
    void oneSoundForAWholeBlizzard() {
        ticks(100, 0, true);
        assertEquals(0, starts, "without a blizzard");
        ticks(1_000, WindLoop.IN_THE_OPEN, true);
        assertEquals(WindLoop.IN_THE_OPEN, loop.volume());
        ticks(1_000, WindLoop.BELOW_A_ROOF, true);
        assertEquals(WindLoop.BELOW_A_ROOF, loop.volume());
        ticks(10, 0, true);
        assertTrue(playing, "it fades out");
        ticks(1_000, WindLoop.IN_THE_OPEN, true);
        assertEquals(1, starts);
        ticks(61, 0, true);
        assertEquals(Action.NOTHING, loop.tick(0, true, playing));
        assertTrue(!playing, "it ends after 3 seconds");
        ticks(100, WindLoop.IN_THE_OPEN, true);
        assertEquals(2, starts, "the next blizzard");
        assertEquals(WindLoop.IN_THE_OPEN, loudest);
    }

    /** After a change of the sound device or of the resource packs, or with the volume at 0 for a while. */
    @Test
    void comesBackIfItIsLost() {
        ticks(100, WindLoop.IN_THE_OPEN, true);
        playing = false;
        ticks(100, WindLoop.IN_THE_OPEN, true);
        assertTrue(playing);
        assertEquals(2, starts);
        playing = false;
        ticks(100, WindLoop.IN_THE_OPEN, false);
        assertEquals(2, starts, "nothing to hear");
        ticks(100, WindLoop.IN_THE_OPEN, true);
        assertTrue(playing);
        assertEquals(3, starts);
    }

    /** Another mod may have replaced it with a sound of its own. */
    @Test
    void doesNotInsist() {
        refuses = true;
        ticks(1_000, WindLoop.IN_THE_OPEN, true);
        assertEquals(1, starts);
        ticks(100, 0, true);
        refuses = false;
        ticks(100, WindLoop.IN_THE_OPEN, true);
        assertTrue(playing, "in the next blizzard");
        assertEquals(2, starts);
    }

    @Test
    void beginsAnewInAnotherWorld() {
        ticks(100, WindLoop.IN_THE_OPEN, true);
        loop.reset();
        playing = false;
        assertEquals(0, loop.volume());
        ticks(1, 0, true);
        assertEquals(1, starts);
        ticks(1, WindLoop.IN_THE_OPEN, true);
        assertEquals(2, starts);
    }
}
