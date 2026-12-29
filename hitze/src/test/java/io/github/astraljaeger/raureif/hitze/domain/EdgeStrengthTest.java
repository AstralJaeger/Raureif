package io.github.astraljaeger.raureif.hitze.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EdgeStrengthTest {
    @ParameterizedTest
    @CsvSource({
        "0, 100, 0",
        "24.9, 100, 0",
        "25, 100, 0.25",
        "-25, 100, 0.25",
        "100, 100, 0.85",
        "-100, 50, 0.425",
        "62.5, 100, 0.55",
        "100, 0, 0", // turned off
        "-100, 0, 0",
    })
    void strengthFollowsExposureAndSetting(float exposure, int percent, float expected) {
        assertEquals(expected, EdgeStrength.of(exposure, percent), 1e-6);
    }
}
