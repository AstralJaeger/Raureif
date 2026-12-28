package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlantClimateTest {
    @ParameterizedTest
    @CsvSource({
        "-1000, 0", "-13, 0", "5.9, 0", "6, 0", "7, 0.25", "8, 0.5", "10, 1", "12, 1", "14, 1", "24, 0.666667", "29, 0.5",
        "36.5, 0.25", "44, 0", "44.1, 0", "1000, 0",
    })
    void usualTemperatures(float temperature, float expected) {
        assertEquals(expected, PlantClimate.USUAL.suits(temperature), 1e-5f);
    }

    /** Smooth over the year: a tenth of a degree never changes much. */
    @Test
    void noJumps() {
        for (float temperature = -40; temperature < 60; temperature += 0.1f) {
            float change = PlantClimate.USUAL.suits(temperature + 0.1f) - PlantClimate.USUAL.suits(temperature);
            assertTrue(Math.abs(change) < 0.026f, "jump at " + temperature);
        }
    }

    @Test
    void missingPartsKeepTheirUsualValueAsFarAsPossible() {
        assertEquals(new PlantClimate(0, 10, 14, 50, 1), PlantClimate.withLimits(0, 50, 1));
        assertEquals(new PlantClimate(12, 12, 14, 55, 1), PlantClimate.withLimits(12, 55, 1));
        assertEquals(new PlantClimate(20, 20, 20, 50, 1), PlantClimate.withLimits(20, 50, 1));
        assertEquals(new PlantClimate(-20, 5, 5, 5, 1), PlantClimate.withLimits(-20, 5, 1));
        assertEquals(new PlantClimate(6, 24, 34, 44, 2), PlantClimate.withBest(24, 34, 2));
        assertEquals(new PlantClimate(-5, -5, 3, 44, 1), PlantClimate.withBest(-5, 3, 1));
        assertEquals(new PlantClimate(6, 40, 50, 50, 1), PlantClimate.withBest(40, 50, 1));
    }

    /** A pack can leave out the slopes. Such a plant grows at full speed or not at all. */
    @Test
    void rangesCanBeAsShortAsPossible() {
        PlantClimate steep = new PlantClimate(10, 10, 20, 20, 1);
        assertEquals(0, steep.suits(9.99f));
        assertEquals(1, steep.suits(10));
        assertEquals(1, steep.suits(20));
        assertEquals(0, steep.suits(20.01f));
        assertEquals(1, new PlantClimate(10, 10, 10, 10, 1).suits(10));
    }

    @Test
    void rejectsWhatMakesNoSense() {
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(11, 10, 14, 44, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(6, 15, 14, 44, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(6, 10, 14, 13, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(Float.NaN, 10, 14, 44, 1));
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(6, 10, 14, 44, -1));
        assertThrows(IllegalArgumentException.class, () -> new PlantClimate(6, 10, 14, 44, Float.NaN));
    }
}
