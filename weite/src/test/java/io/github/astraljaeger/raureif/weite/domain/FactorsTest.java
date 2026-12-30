package io.github.astraljaeger.raureif.weite.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FactorsTest {
    @Test
    void onlyFromOneToFour() {
        for (double wrong : new double[] {0, 0.99, 4.01, -3, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new Factors(wrong, 1, 1));
            assertThrows(IllegalArgumentException.class, () -> new Factors(1, wrong, 1));
            assertThrows(IllegalArgumentException.class, () -> new Factors(1, 1, wrong));
        }
        assertTrue(new Factors(1, 1, 1).isUsual());
        assertFalse(new Factors(1, 1, 4).isUsual());
    }

    @Test
    void leavesOutParts() {
        Factors factors = new Factors(2, 3, 4);
        assertEquals(List.of(2.0, 3.0, 4.0), List.of(Part.values()).stream().map(factors::of).toList());
        assertEquals(factors, factors.without(List.of()));
        assertEquals(new Factors(1, 3, 1), factors.without(List.of(Part.CLIMATE, Part.CONTINENTS)));
        assertEquals(new Factors(2, 1, 4), factors.without(List.of(Part.MOUNTAINS)));
        assertEquals("mountains", Part.MOUNTAINS.id());
    }

    @Test
    void aSharedNoiseBelongsToTheLand() {
        assertEquals(
                Map.of("t", Part.CLIMATE, "e", Part.MOUNTAINS, "c", Part.CONTINENTS, "ct", Part.CONTINENTS, "et", Part.MOUNTAINS),
                NoiseParts.divide(Set.of("c", "ct"), Set.of("e", "c", "et"), Set.of("t", "ct", "et")));
    }
}
