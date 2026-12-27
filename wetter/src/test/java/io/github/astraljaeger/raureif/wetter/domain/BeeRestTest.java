package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BeeRestTest {
    @ParameterizedTest
    @CsvSource({"-32, true", "0, true", "5.99, true", "6, false", "24, false"})
    void beesRestWhileNightsFreeze(float byDay, boolean expected) {
        for (boolean resting : new boolean[] {true, false}) {
            assertEquals(expected, BeeRest.isTooCold(byDay, false, resting), "by day");
        }
        // Night comes with -6 degrees, but it gets dark a little earlier. Neither may change anything.
        assertEquals(expected, BeeRest.isTooCold(byDay - 6f, true, expected), "at night");
        assertEquals(expected, BeeRest.isTooCold(byDay, true, expected), "at dusk");
    }

    @ParameterizedTest
    @CsvSource({"-0.01, true, true", "0, true, false", "5.99, true, false", "6, false, false"})
    void onlyFrostStartsTheRestAtNight(float atNight, boolean resting, boolean awake) {
        assertEquals(resting, BeeRest.isTooCold(atNight, true, true), "resting before");
        assertEquals(awake, BeeRest.isTooCold(atNight, true, false), "awake before");
    }
}
