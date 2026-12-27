package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LocalClimateTest {
    /** The table under "Local temperature" in the spec. */
    @ParameterizedTest
    @CsvSource({
        "0.0,  -2,  8, -5, -16",
        "0.25,  3, 13,  0, -11",
        "0.8,  14, 24, 11,   0",
        "2.0,  38, 48, 35,  24",
    })
    void matchesSpecTable(float biome, float spring, float summer, float fall, float winter) {
        assertEquals(spring, daytime(biome, Season.SPRING), 1e-4f);
        assertEquals(summer, daytime(biome, Season.SUMMER), 1e-4f);
        assertEquals(fall, daytime(biome, Season.FALL), 1e-4f);
        assertEquals(winter, daytime(biome, Season.WINTER), 1e-4f);
    }

    @Test
    void nightIsFourDegreesColder() {
        assertEquals(10f, LocalClimate.temperature(0.8f, 0f, true, 64), 1e-4f);
    }

    @Test
    void altitudeCoolsOnlyAbove80() {
        assertEquals(14f, LocalClimate.temperature(0.8f, 0f, false, -60), 1e-4f);
        assertEquals(14f, LocalClimate.temperature(0.8f, 0f, false, 80), 1e-4f);
        assertEquals(13f, LocalClimate.temperature(0.8f, 0f, false, 96), 1e-4f);
        assertEquals(4f, LocalClimate.temperature(0.8f, 0f, false, 240), 1e-4f);
    }

    @ParameterizedTest
    @CsvSource({"0, false", "12999, false", "13000, true", "22999, true", "23000, false", "37000, true"})
    void nightFollowsTimeOfDay(long dayTime, boolean expected) {
        assertEquals(expected, LocalClimate.isNight(dayTime));
    }

    private static float daytime(float biome, Season season) {
        return LocalClimate.temperature(biome, season.temperatureOffset(), false, 80);
    }
}
