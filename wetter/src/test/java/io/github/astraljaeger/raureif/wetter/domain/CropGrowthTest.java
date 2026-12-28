package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropGrowthTest {
    /** The table in the spec, as shares of growth attempts at the default slowdown of 3. */
    @ParameterizedTest
    @CsvSource({
        "SPRING, 0.4, 0.4, 0.4",
        "SUMMER, 0.333333, 0.333333, 0.333333",
        "FALL, 0.266667, 0.266667, 0.266667",
        "WINTER, 0, 0.166667, 0.333333",
    })
    void seasonTable(Season season, float outdoor, float sheltered, float heated) {
        assertEquals(outdoor, CropGrowth.chance(season.cropSpeed(), 3f), 1e-5f);
        assertEquals(sheltered, CropGrowth.chance(CropGrowth.sheltered(season, season.cropSpeed()), 3f), 1e-5f);
        assertEquals(heated, CropGrowth.chance(CropGrowth.heated(season, season.cropSpeed()), 3f), 1e-5f);
    }

    /** Always below 1 at the default slowdown, so rejecting attempts is enough for the bonus. */
    @ParameterizedTest
    @CsvSource({"SPRING, 0.5", "SUMMER, 0.416667", "FALL, 0.333333", "WINTER, 0"})
    void rainBonus(Season season, float chance) {
        assertEquals(chance, CropGrowth.chance(CropGrowth.inRain(season.cropSpeed()), 3f), 1e-5f);
    }

    /** A crop with its own speed in winter. */
    @ParameterizedTest
    @CsvSource({"0.3, 0.5, 1", "0.7, 0.7, 1", "2, 2, 2"})
    void protectionNeverSlowsDown(float outdoor, float sheltered, float heated) {
        assertEquals(sheltered, CropGrowth.sheltered(Season.WINTER, outdoor));
        assertEquals(heated, CropGrowth.heated(Season.WINTER, outdoor));
    }

    /** Otherwise a crop that a pack keeps from growing in summer would grow in a greenhouse. */
    @Test
    void protectionOnlyHelpsInWinter() {
        for (Season season : new Season[] {Season.SPRING, Season.SUMMER, Season.FALL}) {
            assertEquals(0f, CropGrowth.sheltered(season, 0f));
            assertEquals(0f, CropGrowth.heated(season, 0f));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "1, 1, 1", // vanilla speed
        "1.2, 1, 1", // not faster than vanilla
        "0.8, 1, 0.8",
        "100, 100, 1", // speed 100 is vanilla speed at every slowdown
        "1, 100, 0.01",
    })
    void chanceIsLimitedToVanilla(float speed, float slowdown, float chance) {
        assertEquals(chance, CropGrowth.chance(speed, slowdown), 1e-6f);
    }
}
