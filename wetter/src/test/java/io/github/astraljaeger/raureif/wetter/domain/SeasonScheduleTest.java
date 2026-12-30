package io.github.astraljaeger.raureif.wetter.domain;

import static io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase.ACTIVE;
import static io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase.ANNOUNCED;
import static io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase.OVER;
import static io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase.PLANNED;
import static io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase.SKIPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SeasonScheduleTest {
    private static final long DAY = 24_000;
    private static final int LENGTH = 12;

    /** Summer of the first year. */
    private static final long SUMMER = LENGTH * DAY;

    private static final long WARNING = SUMMER + 3 * DAY;
    private static final long START = WARNING + 2_400;
    private static final long END = START + 3_000;

    private final SeasonSchedule schedule = schedule(
            event(WeatherEvent.HAIL, WARNING, START, END),
            event(WeatherEvent.THUNDERSTORM, WARNING + 5 * DAY, START + 5 * DAY, END + 5 * DAY));

    @Test
    void eventGoesThroughItsPhases() {
        assertFalse(update(WARNING - 1));
        assertPhase(PLANNED, WARNING - 1);
        assertEquals(Optional.empty(), schedule.current(WARNING - 1));
        assertTrue(update(WARNING), "the warning must be saved");
        assertPhase(ANNOUNCED, WARNING);
        assertEquals(WeatherEvent.HAIL, schedule.current(WARNING).orElseThrow().type());
        for (long time = WARNING + 1; time <= END; time++) {
            assertFalse(update(time), "nothing else has to be saved");
        }
        assertPhase(ANNOUNCED, START - 1);
        assertPhase(ACTIVE, START);
        assertPhase(ACTIVE, END - 1);
        assertPhase(OVER, END);
        assertEquals(Optional.empty(), schedule.current(END));
    }

    @Test
    void jumpPastTheWarningSkipsTheEvent() {
        for (long time : new long[] {WARNING + 1, START, END - 1, END, END + DAY}) {
            SeasonSchedule jumped = schedule(event(WeatherEvent.HAIL, WARNING, START, END));
            jumped.update(WARNING - 1, type -> true);
            assertFalse(jumped.update(time, type -> true));
            assertEquals(SKIPPED, jumped.events().get(0).phase(time), "at " + (time - WARNING));
            assertEquals(Optional.empty(), jumped.current(time));
        }
    }

    @Test
    void jumpBackNeedsANewWarning() {
        runUntil(END);
        assertTrue(update(WARNING - 10));
        assertPhase(PLANNED, WARNING - 10);
        runUntil(START);
        assertPhase(ACTIVE, START);

        // Back into the middle of an event that was over.
        runUntil(END);
        assertTrue(update(START + 1));
        assertPhase(SKIPPED, START + 1);
    }

    @Test
    void jumpBackWithinARunningEventKeepsIt() {
        runUntil(START + 100);
        assertFalse(update(START + 1));
        assertPhase(ACTIVE, START + 1);
    }

    /** The plan was saved during the event, and the game was closed. */
    @Test
    void loadedScheduleGoesOn() {
        runUntil(START + 100);
        SeasonSchedule loaded = new SeasonSchedule(1, LENGTH, schedule.events());
        assertFalse(loaded.update(START + 100, type -> true));
        assertEquals(ACTIVE, loaded.events().get(0).phase(START + 100));
    }

    @Test
    void switchedOffEventDisappearsAtOnce() {
        runUntil(START + 100);
        assertTrue(schedule.update(START + 101, type -> type != WeatherEvent.HAIL));
        assertEquals(Optional.empty(), schedule.current(START + 101));
        assertEquals(List.of(WeatherEvent.THUNDERSTORM), types());
    }

    @Test
    void startEndsTheActiveEventAndMakesRoom() {
        SeasonSchedule busy = schedule(
                event(WeatherEvent.HAIL, WARNING, START, END),
                event(WeatherEvent.THUNDERSTORM, END + 100, END + 2_500, END + 9_000),
                event(WeatherEvent.HEATWAVE, END + DAY + 1_000, END + DAY + 3_400, END + 2 * DAY + 3_400),
                event(WeatherEvent.HAIL, SUMMER + 9 * DAY, SUMMER + 9 * DAY + 2_400, SUMMER + 9 * DAY + 5_000));
        for (long time = WARNING; time <= START + 100; time++) {
            busy.update(time, type -> true);
        }
        long now = START + 100;
        assertEquals(2, busy.start(WeatherEvent.BLIZZARD, now, 0), "thunderstorm and heatwave are too close");
        List<PlannedEvent> events = busy.events();
        assertEquals(
                List.of(WeatherEvent.HAIL, WeatherEvent.BLIZZARD, WeatherEvent.HAIL),
                events.stream().map(PlannedEvent::type).toList());
        assertEquals(now, events.get(0).end());
        assertEquals(new PlannedEvent(WeatherEvent.BLIZZARD, now, now, now + 18_000, true), events.get(1));
        assertEquals(WeatherEvent.BLIZZARD, busy.current(now).orElseThrow().type());
        assertFalse(busy.update(now + 1, type -> true));
        assertEquals(ACTIVE, events.get(1).phase(now + 1));
    }

    @Test
    void startKeepsExactlyTheCalmDay() {
        long now = SUMMER + DAY;
        long hailEnd = now + 3_600; // average of 2 and 4 minutes
        for (int tooClose : new int[] {1, 0}) {
            long warning = hailEnd + DAY - tooClose;
            SeasonSchedule close = schedule(event(WeatherEvent.HEATWAVE, warning, warning + 2_400, warning + DAY));
            close.update(now, type -> true);
            assertEquals(tooClose, close.start(WeatherEvent.HAIL, now, 0));
        }
        // No calm day is needed next to a thunderstorm.
        SeasonSchedule thunder = schedule(event(WeatherEvent.THUNDERSTORM, hailEnd, hailEnd + 2_400, hailEnd + 9_000));
        thunder.update(now, type -> true);
        assertEquals(0, thunder.start(WeatherEvent.HAIL, now, 0));
    }

    @Test
    void startedEventEndsWithTheSeason() {
        long now = SUMMER + 12 * DAY - 10;
        schedule.update(now, type -> true);
        schedule.start(WeatherEvent.HEATWAVE, now, 0);
        assertEquals(now + 10, schedule.current(now).orElseThrow().end());
    }

    @Test
    void startedEventDoesNotReturnAfterAJumpBack() {
        long now = SUMMER + DAY;
        schedule.update(now, type -> true);
        schedule.start(WeatherEvent.HAIL, now, 0);
        assertTrue(schedule.update(now - 1, type -> true));
        assertEquals(List.of(WeatherEvent.HAIL, WeatherEvent.THUNDERSTORM), types());
        assertEquals(START, schedule.events().get(0).start());
    }

    @Test
    void warningOfAStartedEvent() {
        long now = SUMMER + DAY;
        schedule.update(now, type -> true);
        schedule.start(WeatherEvent.HAIL, now, 2_400);
        PlannedEvent hail = schedule.current(now).orElseThrow();
        assertEquals(new PlannedEvent(WeatherEvent.HAIL, now, now + 2_400, now + 2_400 + 3_600, true, true), hail);
        assertFalse(schedule.update(now + 2_400, type -> true));
        assertPhase(ACTIVE, now + 2_400);
        // It is not a part of the plan, so it does not come again.
        assertTrue(schedule.update(now - 1, type -> true));
        assertEquals(List.of(WeatherEvent.HAIL, WeatherEvent.THUNDERSTORM), types());
        assertThrows(IllegalArgumentException.class, () -> schedule.manual(WeatherEvent.HAIL, SUMMER + 12 * DAY - 10, 2_400));
    }

    @Test
    void startTwiceInOneTick() {
        long now = SUMMER + DAY;
        schedule.update(now, type -> true);
        schedule.start(WeatherEvent.HAIL, now, 0);
        schedule.start(WeatherEvent.THUNDERSTORM, now, 0);
        assertEquals(WeatherEvent.THUNDERSTORM, schedule.current(now).orElseThrow().type());
        assertEquals(1, schedule.events().stream().filter(event -> event.start() == now).count());
    }

    @Test
    void stopEndsOrCancels() {
        update(WARNING - 1);
        assertEquals(Optional.empty(), schedule.stop(WARNING - 1));
        update(WARNING);
        assertEquals(WeatherEvent.HAIL, schedule.stop(WARNING).orElseThrow().type());
        assertEquals(List.of(WeatherEvent.THUNDERSTORM), types());

        for (long time = WARNING; time <= START + 5 * DAY + 7; time++) {
            update(time);
        }
        long now = START + 5 * DAY + 7;
        assertTrue(schedule.stop(now).isPresent());
        assertEquals(now, schedule.events().get(0).end());
        assertEquals(OVER, schedule.events().get(0).phase(now));
        assertEquals(Optional.empty(), schedule.stop(now));
    }

    @Test
    void coversOnlyItsSeason() {
        assertFalse(schedule.covers(SUMMER - 1, LENGTH));
        assertTrue(schedule.covers(SUMMER, LENGTH));
        assertTrue(schedule.covers(2 * SUMMER - 1, LENGTH));
        assertFalse(schedule.covers(2 * SUMMER, LENGTH));
        assertFalse(schedule.covers(SUMMER, LENGTH + 1));
        assertEquals(1, schedule.dayOfSeason(SUMMER + DAY - 1));
        assertEquals(12, schedule.dayOfSeason(SUMMER + 11 * DAY));
    }

    /** Such plans can only come from a damaged file. */
    @Test
    void rejectsImpossiblePlans() {
        PlannedEvent hail = event(WeatherEvent.HAIL, WARNING, START, END);
        assertInvalid(1, LENGTH, hail, event(WeatherEvent.THUNDERSTORM, END - 10, END - 1, END + 10));
        assertInvalid(0, LENGTH, hail);
        assertInvalid(2, LENGTH, hail);
        assertInvalid(1, 0, hail);
        assertInvalid(-1, LENGTH);
        assertThrows(RuntimeException.class, () -> new SeasonSchedule(Long.MAX_VALUE / 2, 1000, List.of()));
        assertThrows(IllegalArgumentException.class, () -> event(WeatherEvent.HAIL, 10, 9, 20));
        assertThrows(IllegalArgumentException.class, () -> event(WeatherEvent.HAIL, 10, 20, 19));
        assertThrows(IllegalArgumentException.class, () -> event(WeatherEvent.HAIL, -1, 20, 30));
    }

    private static void assertInvalid(long season, int length, PlannedEvent... events) {
        assertThrows(IllegalArgumentException.class, () -> new SeasonSchedule(season, length, List.of(events)));
    }

    private void runUntil(long end) {
        for (long time = WARNING - 1; time <= end; time++) {
            update(time);
        }
    }

    private boolean update(long time) {
        return schedule.update(time, type -> true);
    }

    private void assertPhase(PlannedEvent.Phase expected, long time) {
        assertEquals(expected, schedule.events().get(0).phase(time));
    }

    private List<WeatherEvent> types() {
        return schedule.events().stream().map(PlannedEvent::type).toList();
    }

    private static SeasonSchedule schedule(PlannedEvent... events) {
        return new SeasonSchedule(1, LENGTH, List.of(events));
    }

    private static PlannedEvent event(WeatherEvent type, long warning, long start, long end) {
        return new PlannedEvent(type, warning, start, end, false);
    }
}
