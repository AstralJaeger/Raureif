package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SaplingGrowthTest {
    /** How many times as long both stages take together, at the default slowdown of 3. */
    @ParameterizedTest
    @CsvSource({"1.8, 1.666667", "1.2, 2.5", "1, 3", "0.8, 3.75", "0.25, 12"})
    void timesAsLongAsInVanilla(float speed, float timesAsLong) {
        float lastStage = SaplingGrowth.lastStageChance(CropGrowth.chance(speed, 3f));
        // The first stage takes as long as in vanilla, and the last one 1 / chance times as long.
        assertEquals(timesAsLong, (1f + 1f / lastStage) / 2f, 1e-4f);
    }

    /** Saplings follow the same temperatures as crops, but never stop. */
    @ParameterizedTest
    @CsvSource({"-100, 0.25", "6, 0.25", "6.5, 0.25", "8, 0.75", "12, 1.5", "24, 1", "39, 0.25", "43, 0.25", "100, 0.25"})
    void neverStop(float temperature, float expected) {
        PlantClimate usual = PlantClimate.USUAL;
        assertEquals(expected, SaplingGrowth.speed(usual, CropGrowth.outdoor(usual, temperature, 1f)), 1e-5f);
        PlantClimate slow = PlantClimate.withBest(10, 14, 0.5f);
        assertEquals(expected / 2, SaplingGrowth.speed(slow, CropGrowth.outdoor(slow, temperature, 1f)), 1e-5f);
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "0, 0", "0.5, 0.333333"})
    void limits(float chance, float lastStage) {
        assertEquals(lastStage, SaplingGrowth.lastStageChance(chance), 1e-5f);
    }
}
