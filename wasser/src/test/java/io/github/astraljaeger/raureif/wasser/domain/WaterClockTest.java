package io.github.astraljaeger.raureif.wasser.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.wasser.domain.WaterClock.Change;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock.Weather;
import org.junit.jupiter.api.Test;

class WaterClockTest {
    private static final long STEP = 20;
    private static final long LIMIT = 100 * STEP;
    private static final Weather SPRING = new Weather(false, false, false, true, LIMIT, true);
    private static final Weather SUMMER = new Weather(false, false, true, true, LIMIT, true);
    private static final Weather HOT = new Weather(false, true, true, true, LIMIT, true);
    private static final Weather RAIN = new Weather(true, false, true, true, LIMIT, true);
    private static final Weather NEVER_RAINS = new Weather(false, false, true, false, LIMIT, true);

    private WaterClock clock = new WaterClock(3);
    private long now = 5_000;

    private Change step(Weather weather) {
        now += STEP;
        return clock.advance(now, 2 * STEP, weather, () -> true);
    }

    /** @return the number of steps until something changes, or 0 if nothing does */
    private int until(Change expected, Weather weather, int most) {
        for (int i = 1; i <= most; i++) {
            Change change = step(weather);
            if (change != Change.NONE) {
                assertEquals(expected, change);
                return i;
            }
        }
        return 0;
    }

    @Test
    void startsAfterDryDaysInSummer() {
        step(RAIN);
        assertEquals(0, until(null, SPRING, 1_000), "not in spring");
        step(RAIN);
        assertEquals(100, until(Change.DROUGHT_STARTED, SUMMER, 1_000));
        assertTrue(clock.isDrought());
        assertEquals(0, until(null, SUMMER, 5_000), "goes on until it rains");
        assertEquals(Change.DROUGHT_ENDED_BY_RAIN, step(RAIN));
        assertFalse(clock.isDrought());
        assertEquals(100, until(Change.DROUGHT_STARTED, SUMMER, 1_000), "counts from the last rain");
    }

    @Test
    void endsWithTheSummer() {
        until(Change.DROUGHT_STARTED, SUMMER, 1_000);
        assertEquals(Change.DROUGHT_ENDED, step(SPRING));
        assertEquals(0, until(null, SPRING, 1_000));
    }

    @Test
    void heatStartsItAtOnceAndRainEndsIt() {
        assertEquals(Change.DROUGHT_STARTED, step(HOT));
        assertEquals(0, until(null, SUMMER, 500), "goes on after the heat");
        assertEquals(Change.DROUGHT_ENDED_BY_RAIN, step(RAIN));
        assertEquals(0, until(null, SUMMER, 50));
        Weather hotInWinter = new Weather(false, true, false, true, LIMIT, true);
        assertEquals(Change.DROUGHT_STARTED, step(hotInWinter));
        assertEquals(Change.DROUGHT_ENDED, step(SPRING), "outside of summer, only the heat counts");
    }

    /** Nobody must wait for rain that never comes. */
    @Test
    void withoutWeatherItOnlyLastsAsLongAsTheHeat() {
        assertEquals(0, until(null, NEVER_RAINS, 10_000));
        assertEquals(Change.DROUGHT_STARTED, step(new Weather(false, true, true, false, LIMIT, true)));
        assertEquals(Change.DROUGHT_ENDED, step(NEVER_RAINS));
        assertEquals(100, until(Change.DROUGHT_STARTED, SUMMER, 1_000), "the time before does not count");
    }

    @Test
    void canBeSwitchedOff() {
        until(Change.DROUGHT_STARTED, SUMMER, 1_000);
        Weather off = new Weather(false, true, true, true, LIMIT, false);
        assertEquals(Change.DROUGHT_ENDED, step(off));
        assertEquals(0, until(null, off, 1_000));
    }

    @Test
    void calledOffUntilTheReasonIsOver() {
        int[] asked = new int[1];
        for (int i = 0; i < 500; i++) {
            now += STEP;
            clock.advance(now, 2 * STEP, SUMMER, () -> {
                asked[0]++;
                return false;
            });
        }
        assertEquals(1, asked[0]);
        assertFalse(clock.isDrought());
        assertEquals(0, until(null, SUMMER, 500), "also if nobody would mind any more");
        step(RAIN);
        assertEquals(100, until(Change.DROUGHT_STARTED, SUMMER, 1_000));
    }

    @Test
    void countsEachTickOnce() {
        for (int i = 0; i < 10; i++) {
            step(SPRING);
        }
        assertEquals(9 * STEP, clock.dryTicks(), "nobody knows what was before the first look");
        for (int i = 0; i < 5; i++) {
            step(RAIN);
        }
        assertEquals(5 * STEP, clock.rainTicks());
        until(Change.DROUGHT_STARTED, SUMMER, 1_000);
        long before = clock.dryTicks();
        until(null, SUMMER, 100);
        assertEquals(before, clock.dryTicks(), "nothing comes back in a drought");
        assertEquals(5 * STEP, clock.rainTicks());
    }

    /** A command that moves the calendar is no rain and no time. */
    @Test
    void jumpsAreNoTime() {
        step(SPRING);
        step(SPRING);
        long before = clock.dryTicks();
        now += 1_000_000;
        step(SPRING);
        now -= 2_000_000;
        step(SPRING);
        assertEquals(before, clock.dryTicks());
        step(SPRING);
        assertEquals(before + STEP, clock.dryTicks());
        clock.advance(now, 2 * STEP, SPRING, () -> true);
        assertEquals(before + STEP, clock.dryTicks(), "while the calendar stands still");
    }

    @Test
    void goesOnAfterARestart() {
        step(RAIN);
        step(RAIN);
        until(Change.DROUGHT_STARTED, SUMMER, 1_000);
        WaterClock.Saved saved = clock.save();
        clock = WaterClock.restore(saved);
        assertEquals(saved, clock.save());
        assertTrue(clock.isDrought());
        assertEquals(0, until(null, SUMMER, 100), "does not start again");
        assertEquals(Change.DROUGHT_ENDED_BY_RAIN, step(RAIN));
        assertThrows(
                IllegalArgumentException.class,
                () -> WaterClock.restore(new WaterClock.Saved(1, -1, 0, 0, 0, false, false)));
    }
}
