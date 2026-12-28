package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SnowRuleTest {
    @ParameterizedTest
    @CsvSource({"-100, true", "-0.01, true", "-0.0, true", "0, true", "0.01, false", "50, false"})
    void snowsAtZeroOrBelow(float temperature, boolean snow) {
        assertEquals(snow, SnowRule.isSnow(temperature));
    }

    /** On screen, rain and snow must mix evenly near the limit, without lines or large patches. */
    @Test
    void shiftIsSmallEvenAndFixed() {
        double sum = 0;
        int below = 0;
        int sameAsNext = 0;
        int number = 0;
        float least = 1;
        float most = -1;
        for (int x = -200; x < 200; x++) {
            for (int z = -200; z < 200; z++) {
                float shift = SnowRule.shift(x, z);
                assertTrue(Math.abs(shift) <= 0.5f, "too large: " + shift);
                assertEquals(shift, SnowRule.shift(x, z));
                least = Math.min(least, shift);
                most = Math.max(most, shift);
                sum += shift;
                below += shift < 0 ? 1 : 0;
                sameAsNext += shift < 0 == SnowRule.shift(x + 1, z) < 0 ? 1 : 0;
                sameAsNext += shift < 0 == SnowRule.shift(x, z + 1) < 0 ? 1 : 0;
                number++;
            }
        }
        assertEquals(0, sum / number, 0.01);
        assertEquals(0.5, below / (double) number, 0.01);
        assertEquals(1, sameAsNext / (double) number, 0.02, "neighbours must be independent");
        assertTrue(least < -0.49f && most > 0.49f);
        assertFalse(SnowRule.isSnow(0.51f + least));
        assertTrue(SnowRule.isSnow(-0.51f + most));
    }
}
