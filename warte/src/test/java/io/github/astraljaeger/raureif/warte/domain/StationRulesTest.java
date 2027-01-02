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
