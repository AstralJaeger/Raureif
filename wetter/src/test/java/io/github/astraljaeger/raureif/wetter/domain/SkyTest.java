package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SkyTest {
    private static final long DAY = 24_000;

    /** Summer of the first year. */
    private static final long SUMMER = 12 * DAY;

    private static final long NOW = SUMMER + 5 * DAY;
    private static final long END = 2 * SUMMER;

    @Test
    void rainFallsAsPlanned() {
        SeasonSchedule plan = plan(List.of(), new RainSpell(NOW, NOW + 100), new RainSpell(NOW + 100, NOW + 150));
        assertEquals(Sky.DRY, plan.sky(NOW - 1));
        assertEquals(Sky.RAIN, plan.sky(NOW));
        assertEquals(Sky.RAIN, plan.sky(NOW + 100));
        assertEquals(Sky.DRY, plan.sky(NOW + 150));
        assertEquals(NOW, plan.nextChange(NOW - 1, Sky::isRaining));
        assertEquals(NOW + 150, plan.nextChange(NOW, Sky::isRaining), "one spell follows the other");
        assertEquals(END, plan.nextChange(NOW + 150, Sky::isRaining));
        assertEquals(END, plan.nextChange(NOW, Sky::isThundering));
    }

    /** No rain in a heatwave, also if a command starts it while it rains. */
    @Test
    void activeEventDecidesAlone() {
        for (WeatherEvent type : WeatherEvent.values()) {
            SeasonSchedule plan = plan(List.of(), new RainSpell(NOW - 10, NOW + 100_000));
            plan.update(NOW, event -> true);
            plan.start(type, NOW);
            long end = plan.current(NOW).orElseThrow().end();
            Sky expected = type == WeatherEvent.THUNDERSTORM ? Sky.THUNDERSTORM : Sky.DRY;
            assertEquals(expected, plan.sky(NOW), type.id());
            assertEquals(expected, plan.sky(end - 1), type.id());
            assertEquals(Sky.RAIN, plan.sky(end), "after " + type);
            boolean storm = type == WeatherEvent.THUNDERSTORM;
            assertEquals(storm ? NOW + 100_000 : end, plan.nextChange(NOW, Sky::isRaining), type.id());
            assertEquals(storm ? end : END, plan.nextChange(NOW, Sky::isThundering), type.id());
        }
    }

    @Test
    void announcedAndPlannedStormsAreKnownBefore() {
        PlannedEvent storm = event(NOW + 50, NOW + 90, NOW + 200);
        SeasonSchedule plan = plan(List.of(storm));
        plan.update(NOW, type -> true);
        assertEquals(NOW + 90, plan.nextChange(NOW, Sky::isRaining));
        assertEquals(NOW + 90, plan.nextChange(NOW, Sky::isThundering));
        plan.update(NOW + 50, type -> true);
        assertEquals(Sky.DRY, plan.sky(NOW + 89));
        assertEquals(NOW + 90, plan.nextChange(NOW + 50, Sky::isRaining));
        assertEquals(Sky.THUNDERSTORM, plan.sky(NOW + 90));
        assertEquals(NOW + 200, plan.nextChange(NOW + 90, Sky::isThundering));
    }

    @Test
    void skippedStormHasNoRain() {
        SeasonSchedule plan = plan(List.of(event(NOW - 50, NOW - 10, NOW + 200)));
        plan.update(NOW - 100, type -> true);
        plan.update(NOW, type -> true);
        assertEquals(Sky.DRY, plan.sky(NOW));
        assertEquals(END, plan.nextChange(NOW, Sky::isRaining));
    }

    @Test
    void sleepingEndsOnlyTheCurrentRain() {
        SeasonSchedule plan =
                plan(List.of(), new RainSpell(NOW - 10, NOW + 100), new RainSpell(NOW + 7_000, NOW + 9_000));
        assertFalse(plan.clearSky(NOW - 11), "nothing to end before the rain");
        assertTrue(plan.clearSky(NOW));
        assertEquals(List.of(new RainSpell(NOW - 10, NOW), new RainSpell(NOW + 7_000, NOW + 9_000)), plan.rain());
        assertEquals(Sky.DRY, plan.sky(NOW));
        assertFalse(plan.clearSky(NOW));
        assertTrue(plan.clearSky(NOW + 7_000), "in its first tick");
        assertEquals(List.of(new RainSpell(NOW - 10, NOW)), plan.rain());
    }

    @Test
    void sleepingEndsAStormAndTheRainBelowIt() {
        SeasonSchedule plan = plan(List.of(), new RainSpell(NOW - 10, NOW + 100_000));
        plan.update(NOW, type -> true);
        plan.start(WeatherEvent.THUNDERSTORM, NOW);
        assertTrue(plan.clearSky(NOW + 5));
        assertEquals(PlannedEvent.Phase.OVER, plan.events().get(0).phase(NOW + 5));
        assertEquals(Sky.DRY, plan.sky(NOW + 5));
        assertEquals(END, plan.nextChange(NOW + 5, Sky::isRaining));
    }

    @Test
    void sleepingKeepsOtherEvents() {
        SeasonSchedule plan = plan(List.of(), new RainSpell(NOW - 10, NOW + 100_000));
        plan.update(NOW, type -> true);
        plan.start(WeatherEvent.HEATWAVE, NOW);
        assertFalse(plan.clearSky(NOW + 5), "a heatwave is dry already");
        assertEquals(WeatherEvent.HEATWAVE, plan.current(NOW + 5).orElseThrow().type());

        // Rain in the time of a warning can only come from a command or a changed plan.
        PlannedEvent storm = event(NOW, NOW + 50, NOW + 200);
        SeasonSchedule announced = plan(List.of(storm), new RainSpell(NOW - 10, NOW + 20));
        announced.update(NOW, type -> true);
        assertTrue(announced.clearSky(NOW + 1));
        assertEquals(PlannedEvent.Phase.ANNOUNCED, announced.events().get(0).phase(NOW + 1));
    }

    @Test
    void comingRainLeavesOutWhatAnEventKeepsAway() {
        SeasonSchedule plan = plan(
                List.of(event(NOW + 500, NOW + 600, NOW + 700)),
                new RainSpell(NOW - 100, NOW - 50),
                new RainSpell(NOW - 10, NOW + 100),
                new RainSpell(NOW + 200, NOW + 300),
                new RainSpell(NOW + 550, NOW + 650),
                new RainSpell(END - 10, END));
        plan.update(NOW, type -> true);
        assertEquals(
                List.of(
                        new RainSpell(NOW, NOW + 100),
                        new RainSpell(NOW + 200, NOW + 300),
                        new RainSpell(NOW + 550, NOW + 600),
                        new RainSpell(END - 10, END)),
                plan.rainFrom(NOW));
        plan.start(WeatherEvent.HAIL, NOW);
        assertEquals(List.of(new RainSpell(END - 10, END)), plan.rainFrom(NOW));
        assertEquals(List.of(), plan(List.of()).rainFrom(NOW));
    }

    /** Such rain can only come from a damaged file. */
    @Test
    void rejectsImpossibleRain() {
        for (RainSpell[] rain : new RainSpell[][] {
            {new RainSpell(SUMMER - 1, NOW)},
            {new RainSpell(NOW, END + 1)},
            {new RainSpell(NOW, NOW + 10), new RainSpell(NOW + 9, NOW + 20)},
            {new RainSpell(NOW + 10, NOW + 20), new RainSpell(NOW, NOW + 5)},
        }) {
            assertThrows(IllegalArgumentException.class, () -> plan(List.of(), rain));
        }
        assertThrows(IllegalArgumentException.class, () -> new RainSpell(5, 5));
        assertThrows(IllegalArgumentException.class, () -> new RainSpell(-1, 5));
    }

    private static SeasonSchedule plan(List<PlannedEvent> events, RainSpell... rain) {
        return new SeasonSchedule(1, 12, events, List.of(rain));
    }

    private static PlannedEvent event(long warning, long start, long end) {
        return new PlannedEvent(WeatherEvent.THUNDERSTORM, warning, start, end, false);
    }
}
