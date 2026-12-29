package io.github.astraljaeger.raureif.dunst.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AirTest {
    private static final int MINUTE = 1_200;
    private static final Clearing USUAL = new Clearing(0.01, 0.08);

    private final AirClock clock = new AirClock(7);

    private Air smoky(double smoke) {
        Air air = new Air(clock);
        air.add(smoke);
        return air;
    }

    @Test
    void clearsByAShareOfWhatIsThere() {
        Air air = smoky(100);
        clock.advance(MINUTE, false);
        air.settle(clock, USUAL);
        assertEquals(99, air.smoke(), 1e-9);
        clock.advance(MINUTE, true);
        air.settle(clock, USUAL);
        assertEquals(99 * 0.92, air.smoke(), 1e-9);
        air.settle(clock, USUAL);
        assertEquals(99 * 0.92, air.smoke(), 1e-9, "no time has passed");
    }

    /** So it does not matter how often somebody looks, or whether the chunk was loaded. */
    @Test
    void oftenOrOnceIsTheSame() {
        Air often = smoky(500);
        Air once = smoky(500);
        for (int i = 0; i < 6_000; i++) {
            clock.advance(20, i % 7 < 2);
            often.settle(clock, USUAL);
        }
        once.settle(clock, USUAL);
        assertEquals(often.smoke(), once.smoke(), 1e-9);
    }

    @Test
    void neverBelowZeroOrAboveTheMost() {
        Air air = smoky(10);
        air.add(-50);
        assertEquals(0, air.smoke());
        air.add(1e12);
        assertEquals(Air.MOST, air.smoke());
        clock.advance(MINUTE, true);
        air.settle(clock, new Clearing(5, 5));
        assertEquals(0, air.smoke(), "more than all cannot clear");
    }

    @Test
    void movingKeepsTheSum() {
        for (double share : new double[] {0, 0.05, 0.1, 0.5}) {
            Air a = smoky(300.7);
            Air b = smoky(12.3);
            a.mixWith(b, share);
            assertEquals(313, a.smoke() + b.smoke(), 1e-9);
            assertTrue(a.smoke() >= b.smoke() - 1e-9, "not beyond the middle");
            b.mixWith(a, share);
            assertEquals(313, a.smoke() + b.smoke(), 1e-9);
        }
    }

    /** A year of play in a chunk from which nothing can leave. */
    @Test
    void staysBoundedForever() {
        Air air = smoky(0);
        double after = 0;
        for (int minute = 0; minute < 500_000; minute++) {
            clock.advance(MINUTE, false);
            air.settle(clock, USUAL);
            air.add(10);
            if (minute == 2_000) {
                after = air.smoke();
            }
        }
        assertEquals(1_000, air.smoke(), 1);
        assertEquals(after, air.smoke(), 1e-3, "nothing has been added since the second day");
    }

    @Test
    void damagedNumbersAreClean() {
        for (double smoke : new double[] {-1, Double.NaN, Double.NEGATIVE_INFINITY}) {
            assertEquals(0, new Air(smoke, 7, 0, 0).smoke());
        }
        assertEquals(Air.MOST, new Air(Double.POSITIVE_INFINITY, 7, 0, 0).smoke());
        Air other = new Air(100, 8, 0, 0);
        other.settle(clock, USUAL);
        assertEquals(0, other.smoke(), "of another clock");
    }

    /** After a crash, the file of the dimension can be older than that of a chunk. */
    @Test
    void clockCanBeBehind() {
        Air air = new Air(100, 7, 5_000, 300);
        air.settle(clock, USUAL);
        assertEquals(100, air.smoke());
        clock.advance(MINUTE, false);
        air.settle(clock, USUAL);
        assertEquals(99, air.smoke(), 1e-9, "goes on from there");
    }

    @Test
    void clockCountsRainAndDryTime() {
        clock.advance(20, false);
        assertEquals(0, clock.rainingFor());
        clock.advance(20, true);
        clock.advance(20, true);
        assertEquals(40, clock.rainingFor());
        int first = clock.rain();
        clock.advance(20, false);
        assertEquals(0, clock.rainingFor());
        clock.advance(20, true);
        assertEquals(first + 1, clock.rain(), "another rain");
        assertEquals(new AirClock.Saved(7, 40, 60, 20), clock.save());
        assertEquals(clock.save(), AirClock.restore(clock.save()).save());
        assertThrows(IllegalArgumentException.class, () -> AirClock.restore(new AirClock.Saved(1, -1, 0, 0)));
    }

    @Test
    void tracesAreNothing() {
        assertTrue(smoky(0.49).isTrace());
        assertFalse(smoky(0.5).isTrace());
    }
}
