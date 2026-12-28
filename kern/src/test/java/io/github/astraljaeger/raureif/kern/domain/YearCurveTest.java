package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class YearCurveTest {
    private static final long DAY = WorldCalendar.TICKS_PER_DAY;
    private static final double SWING = 13;

    /** In halves of a season since the start of spring. 9.1924 is 13 times the cosine of 45 degrees. */
    @ParameterizedTest
    @CsvSource({
        "0, -9.1924", // start of spring
        "1, 0",
        "2, 9.1924", // start of summer
        "3, 13",
        "4, 9.1924", // start of fall
        "5, 0",
        "6, -9.1924", // start of winter
        "7, -13",
        "8, -9.1924", // second spring
    })
    void sameShapeForEverySeasonLength(int halfSeasons, float expected) {
        for (int length : new int[] {1, 12, 1000}) {
            assertEquals(expected, YearCurve.offset(halfSeasons * length * DAY / 2, length), 1e-4f, "length " + length);
        }
    }

    /** Checks each change of season and year tick by tick, and samples from all over two years. */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 12, 1000})
    void neverJumps(int length) {
        long year = 4 * length * DAY;
        double steepest = SWING * 2 * Math.PI / year + 2e-6; // plus the precision of a float
        for (long season = 1; season <= 8; season++) {
            long start = season * length * DAY;
            for (long tick = start - 100; tick < start + 100; tick++) {
                assertStep(tick, length, steepest);
            }
        }
        for (long tick = 0; tick < 2 * year; tick += Math.max(1, year / 10_007)) {
            assertStep(tick, length, steepest);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12, 1000})
    void symmetricAroundMidsummerAndMidwinter(int length) {
        long season = length * DAY;
        for (long middle : new long[] {season * 3 / 2, season * 7 / 2}) {
            // Half a year to each side, so the one around midwinter crosses into the next year.
            for (long distance = 0; distance <= season * 3 / 2; distance += season / 97) {
                assertEquals(
                        YearCurve.offset(middle - distance, length),
                        YearCurve.offset(middle + distance, length),
                        1e-5f,
                        distance + " ticks from " + middle);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12, 1000})
    void lateYearsAreExactlyLikeTheFirst(int length) {
        long year = 4 * length * DAY;
        long manyYears = Long.MAX_VALUE / year - 1;
        for (long tick = 0; tick < year; tick += year / 1009) {
            assertEquals(YearCurve.offset(tick, length), YearCurve.offset(manyYears * year + tick, length));
        }
    }

    /** The temperature belongs to the date, so both change together in an existing world. */
    @Test
    void newSeasonLengthMovesDateAndTemperature() {
        WorldCalendar calendar = new WorldCalendar(30 * DAY);
        assertEquals(new CalendarDate(1, Season.FALL, 7, 12), calendar.date(12));
        assertEquals(0f, YearCurve.offset(calendar.elapsedTicks(), 12), 1e-4f);
        assertEquals(new CalendarDate(1, Season.WINTER, 1, 10), calendar.date(10));
        assertEquals(-9.1924f, YearCurve.offset(calendar.elapsedTicks(), 10), 1e-4f);
    }

    private static void assertStep(long tick, int length, double limit) {
        double step = Math.abs(YearCurve.offset(tick + 1, length) - YearCurve.offset(tick, length));
        assertTrue(step <= limit, "step of " + step + " after tick " + tick);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12, 36})
    void yearAlsoRepeatsBeforeTheWorldWasCreated(int length) {
        long year = 4 * length * DAY;
        for (long tick = 0; tick < year; tick += DAY / 3) {
            assertEquals(YearCurve.offset(tick, length), YearCurve.offset(tick - 3 * year, length), 1e-4f);
        }
    }
}
