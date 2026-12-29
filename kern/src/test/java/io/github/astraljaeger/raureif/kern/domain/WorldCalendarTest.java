package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WorldCalendarTest {
    private static final int LENGTH = 12;
    private static final long DAY = WorldCalendar.TICKS_PER_DAY;

    @Test
    void newWorldStartsOnFirstDayOfSpring() {
        assertEquals(new CalendarDate(1, Season.SPRING, 1, LENGTH), new WorldCalendar().date(LENGTH));
    }

    @ParameterizedTest
    @CsvSource({
        "1, 36, SPRING, 1",
        "19, 36, SPRING, 19",
        "36, 36, SPRING, 36",
        "37, 36, SUMMER, 1",
        "144, 36, WINTER, 36",
        "145, 36, SPRING, 1", // after a year it starts over
        "163, 36, SPRING, 19",
        "19, 12, SUMMER, 7",
        "19, 1, FALL, 1",
        "4000, 1000, WINTER, 1000",
        "4000, 1, WINTER, 1",
    })
    void newWorldCanStartOnAnyDay(int startDay, int length, Season season, int dayOfSeason) {
        WorldCalendar calendar = WorldCalendar.startingOn(startDay, length);
        assertEquals(new CalendarDate(1, season, dayOfSeason, length), calendar.date(length));
        assertEquals(0, calendar.elapsedTicks() % DAY);
    }

    @ParameterizedTest
    @CsvSource({
        "11, 1, SPRING, 12",
        "12, 1, SUMMER, 1",
        "24, 1, FALL, 1",
        "36, 1, WINTER, 1",
        "47, 1, WINTER, 12",
        "48, 2, SPRING, 1",
    })
    void daysMapToDates(long day, long year, Season season, int dayOfSeason) {
        CalendarDate expected = new CalendarDate(year, season, dayOfSeason, LENGTH);
        assertEquals(expected, new WorldCalendar(day * DAY).date(LENGTH));
        assertEquals(expected, new WorldCalendar(day * DAY + DAY - 1).date(LENGTH));
        assertEquals(day * DAY, expected.startTick());
    }

    @Test
    void advanceReportsNewDay() {
        WorldCalendar calendar = new WorldCalendar(DAY - 2);
        assertFalse(calendar.advance());
        assertTrue(calendar.advance());
        assertFalse(calendar.advance());
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "23999, 0", "24000, 1", "47999, 1", "48000, 2"})
    void dayChangesEvery24000Ticks(long ticks, long day) {
        assertEquals(day, new WorldCalendar(ticks).day());
    }

    @Test
    void moveToCanGoBack() {
        WorldCalendar calendar = new WorldCalendar(40 * DAY + 5);
        CalendarDate target = new CalendarDate(1, Season.SUMMER, 3, LENGTH);
        calendar.moveTo(target);
        assertEquals(target, calendar.date(LENGTH));
    }

    @Test
    void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new WorldCalendar(-1));
        assertThrows(IllegalArgumentException.class, () -> new CalendarDate(1, Season.SPRING, 13, LENGTH));
        assertThrows(IllegalArgumentException.class, () -> new CalendarDate(1, Season.SPRING, 0, LENGTH));
    }
}
