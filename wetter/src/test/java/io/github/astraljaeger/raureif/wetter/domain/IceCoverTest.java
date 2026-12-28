package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IceCoverTest {
    @ParameterizedTest
    @CsvSource({"0.1, false, false", "0, true, false", "-4.9, true, false", "-5, true, true", "-30, true, true"})
    void limits(float day, boolean still, boolean hardFrost) {
        assertEquals(still, IceCover.freezesStill(day));
        assertEquals(hardFrost, IceCover.isHardFrost(day));
    }

    /** In percent of all turns. Water never freezes and thaws at the same temperature. */
    @ParameterizedTest
    @CsvSource({
        "-1, false, 0", "0, false, 0", "1, false, 15", "5, false, 75", "10, false, 100", // still
        "-6, true, 0", "-5, true, 0", "-4, true, 15", "0, true, 75", "10, true, 100" // flowing
    })
    void thawsTheFasterTheWarmerItIs(float day, boolean flowing, int percent) {
        Random random = new Random(1);
        int thawed = 0;
        for (int i = 0; i < 100_000; i++) {
            thawed += IceCover.thaws(day, flowing, random.nextFloat()) ? 1 : 0;
        }
        assertEquals(percent, thawed / 1_000.0, 0.6);
    }
}
