package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SaplingGrowthTest {
    /** The table in the spec: how many times as long both stages take together, at the default slowdown of 3. */
    @ParameterizedTest
    @CsvSource({"SPRING, 2.5", "SUMMER, 3", "FALL, 3.75", "WINTER, 12"})
    void seasonTable(Season season, float timesAsLong) {
        float lastStage = SaplingGrowth.lastStageChance(CropGrowth.chance(season.saplingSpeed(), 3f));
        // The first stage takes as long as in vanilla, and the last one 1 / chance times as long.
        assertEquals(timesAsLong, (1f + 1f / lastStage) / 2f, 1e-4f);
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "0, 0", "0.5, 0.333333"})
    void limits(float chance, float lastStage) {
        assertEquals(lastStage, SaplingGrowth.lastStageChance(chance), 1e-5f);
    }
}
