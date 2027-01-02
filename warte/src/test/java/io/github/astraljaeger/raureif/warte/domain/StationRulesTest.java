package io.github.astraljaeger.raureif.warte.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationRulesTest {
    private static final long DAY = Reach.DAY;

    @Test
    void itSeesAsFarAsItHasWatched() {
        assertEquals(0, Reach.of(0, 36, false));
        assertEquals(DAY / 2, Reach.of(DAY / 2, 36, false));
        assertEquals(DAY, Reach.of(DAY, 36, false));
        assertEquals(DAY, Reach.of(500 * DAY, 36, false));
        assertEquals(2 * DAY, Reach.of(2 * DAY, 36, true));
        assertEquals(3 * DAY, Reach.of(500 * DAY, 36, true));
        assertEquals(0, Reach.of(-5, 36, true), "a world that was copied");
    }

    @Test
    void shortYearsHaveShortForecasts() {
        assertEquals(DAY, Reach.most(12, false));
        assertEquals(3 * DAY, Reach.most(12, true));
        assertEquals(DAY / 2, Reach.most(3, false));
        assertEquals(DAY, Reach.most(3, true));
        assertEquals(DAY / 6, Reach.most(1, false));
        assertEquals(3 * DAY, Reach.most(1_000, true));
    }

    /** In the evening, 10,000 ticks before the next morning. The calendar has gone on for other days than the sun. */
    private static final long EVENING = 7 * DAY + 3_000;

    private static Days evening(long reach) {
        return Days.of(EVENING, 9 * DAY + 14_000, reach);
    }

    @Test
    void aDayBeginsInTheMorning() {
        assertEquals(Days.Sight.WHOLE, evening(10_000).sight(0), "the rest of today");
        assertEquals(Days.Sight.PART, evening(9_999).sight(0));
        assertEquals(Days.Sight.NONE, evening(0).sight(0), "a new station");
        assertEquals(Days.Sight.NONE, evening(10_000).sight(1));
        assertEquals(Days.Sight.PART, evening(DAY).sight(1), "without a barometer");
        assertEquals(Days.Sight.NONE, evening(DAY).sight(2), "without a barometer");
        assertEquals(Days.Sight.WHOLE, evening(3 * DAY).sight(2), "with a barometer");
        assertEquals(Days.Sight.WHOLE, Days.of(500, DAY, 3 * DAY).sight(2), "right in the morning");
        assertEquals(Days.Sight.PART, Days.of(500, 2 * DAY - 1, DAY).sight(1), "right before the morning");
    }

    private static String days(long reach, long start, long end) {
        StringBuilder days = new StringBuilder();
        for (int day = 0; day < Days.SHOWN; day++) {
            days.append(!evening(reach).isOn(EVENING + start, EVENING + end, day) ? '-' : evening(reach).goesOn(EVENING + start, day) ? '>' : '#');
        }
        return days.toString();
    }

    @Test
    void weatherIsShownOnItsDays() {
        assertEquals("#--", days(3 * DAY, 9_999, 10_000));
        assertEquals("-#-", days(3 * DAY, 10_000, 12_000), "from the first tick of tomorrow");
        assertEquals("#>-", days(3 * DAY, -5_000, 12_000), "it is there, and lasts until tomorrow");
        assertEquals("#>>", days(3 * DAY, 1, 9 * DAY));
        assertEquals("#--", days(10_000, 0, 9 * DAY), "nobody knows yet how long it lasts");
        assertEquals("#--", days(0, -1, 9 * DAY), "a new station in the middle of it");
        assertEquals("---", days(3 * DAY, 4 * DAY, 5 * DAY));
    }

    @Test
    void itNeverSaysMoreThanItShould() {
        assertEquals(Distance.LATER, Distance.of(0, DAY + 1));
        assertEquals(Distance.TODAY, Distance.of(0, DAY));
        assertEquals(Distance.TODAY, Distance.of(0, DAY / 2 + 1));
        assertEquals(Distance.SOON, Distance.of(0, DAY / 2));
        assertEquals(Distance.SOON, Distance.of(0, 1));
        assertEquals(Distance.NOW, Distance.of(0, 0));
        assertEquals(Distance.NOW, Distance.of(DAY, 0));
    }

    /** The warning time of a server can be as long as a day, and all players then know the name already. */
    @Test
    void whatIsAnnouncedHasAName() {
        long longestWarning = 20 * 60 * 20;
        assertTrue(Distance.of(0, longestWarning) != Distance.LATER);
    }

    @Test
    void theSignalComesBeforeTheWarningAndStays() {
        long warning = 50_000;
        long end = 60_000;
        assertFalse(Signal.isOn(warning - Signal.LEAD - 1, DAY, warning, end));
        assertTrue(Signal.isOn(warning - Signal.LEAD, DAY, warning, end));
        assertTrue(Signal.isOn(end - 1, DAY, warning, end));
        assertFalse(Signal.isOn(end, DAY, warning, end));
    }

    @Test
    void aNewStationOnlyKnowsWhatEverybodyKnows() {
        assertFalse(Signal.isOn(49_999, 0, 50_000, 60_000));
        assertTrue(Signal.isOn(50_000, 0, 50_000, 60_000));
        assertFalse(Signal.isOn(48_999, 1_000, 50_000, 60_000));
        assertTrue(Signal.isOn(49_000, 1_000, 50_000, 60_000));
    }
}
