package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LocalClimateTest {
    private static final int LENGTH = 12;
    private static final long DAY = WorldCalendar.TICKS_PER_DAY;

    /**
     * The table in the README, by day: start and middle of spring, summer, fall and winter. The reference for all other
     * numbers. Rounded to whole degrees, and nights are 6 degrees colder.
     */
    @ParameterizedTest
    @CsvSource({
        "0.8,    2,  11,  20,  24,  20,  11,   2,  -2", // plains
        "0.25,  -9,   0,   9,  13,   9,   0,  -9, -13", // taiga
        "0.0,  -14,  -5,   4,   8,   4,  -5, -14, -18", // snowy plains
        "2.0,   26,  35,  44,  48,  44,  35,  26,  22", // desert
        "-0.7, -28, -19, -10,  -6, -10, -19, -28, -32", // frozen peaks
    })
    void matchesTableOfTheYear(
            float biome, int spring, int midSpring, int summer, int midSummer, int fall, int midFall, int winter, int midWinter) {
        int[] expected = {spring, midSpring, summer, midSummer, fall, midFall, winter, midWinter};
        for (int half = 0; half < expected.length; half++) {
            long ticks = half * LENGTH * DAY / 2;
            assertEquals(expected[half], Math.round(temperature(biome, ticks, LENGTH, false)), "half season " + half);
            assertEquals(expected[half] - 6, Math.round(temperature(biome, ticks, LENGTH, true)), "night, half season " + half);
        }
    }

    /** The dates in the README: frost at night in the last quarter of fall, in winter and in the first quarter of spring. */
    @ParameterizedTest
    @CsvSource({"36, 28, 9", "12, 10, 3"})
    void plainsFreezeFromLateFallToEarlySpring(int length, int firstInFall, int lastInSpring) {
        int[] nights = IntStream.rangeClosed(1, 2 * 4 * length)
                .filter(day -> temperature(0.8f, (day - 1) * DAY + DAY * 3 / 4, length, true) <= 0f)
                .toArray();
        int fall = 2 * length;
        int secondSpring = 4 * length;
        int[] expected = IntStream.concat(
                        IntStream.concat(
                                IntStream.rangeClosed(1, lastInSpring),
                                IntStream.rangeClosed(fall + firstInFall, secondSpring + lastInSpring)),
                        IntStream.rangeClosed(secondSpring + fall + firstInFall, 2 * secondSpring))
                .toArray();
        assertArrayEquals(expected, nights);
    }

    @Test
    void nightIsSixDegreesColder() {
        assertEquals(5f, averagePlains(true, 64, true), 1e-4f);
    }

    @Test
    void altitudeCoolsOnlyAbove80() {
        assertEquals(11f, averagePlains(false, -60, true), 1e-4f);
        assertEquals(11f, averagePlains(false, 80, true), 1e-4f);
        assertEquals(10f, averagePlains(false, 96, true), 1e-4f);
        assertEquals(1f, averagePlains(false, 240, true), 1e-4f);
    }

    @ParameterizedTest
    @CsvSource({"-60", "80", "96", "240"})
    void altitudeCoolingCanBeTurnedOff(int y) {
        assertEquals(11f, averagePlains(false, y, false), 1e-4f);
    }

    @ParameterizedTest
    @CsvSource({"0, false", "12999, false", "13000, true", "22999, true", "23000, false", "37000, true"})
    void nightFollowsTimeOfDay(long dayTime, boolean expected) {
        assertEquals(expected, LocalClimate.isNight(dayTime));
    }

    private static float temperature(float biome, long elapsedTicks, int length, boolean night) {
        return LocalClimate.temperature(
                LocalClimate.fromVanilla(biome), YearCurve.offset(elapsedTicks, length), night, 80, true);
    }

    private static float averagePlains(boolean night, int y, boolean altitudeCooling) {
        return LocalClimate.temperature(LocalClimate.fromVanilla(0.8f), 0f, night, y, altitudeCooling);
    }
}
