package io.github.astraljaeger.raureif.hitze.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ComfortTest {
    @ParameterizedTest
    @CsvSource({
        "-8, false, 70, -8", // open sky
        "-8, true, 70, 3.5", // halfway to 15
        "48, true, 70, 31.5",
        "15, true, 70, 15",
        "-15, true, 40, 0", // the coldest place where a roof is enough
        "49, true, 40, 32", // and the hottest
        "-30, true, 39, 12", // underground
        "48, true, -60, 12",
        "-30, false, 39, -30", // an open pit is not underground
        "48, false, -60, 48",
    })
    void placesFeelDifferent(float outside, boolean roof, int y, float expected) {
        assertEquals(expected, Comfort.felt(outside, roof, y));
    }

    @Test
    void heatOnlyHelpsAgainstCold() {
        assertEquals(15, Comfort.nearHeat(-40));
        assertEquals(15, Comfort.nearHeat(14.9f));
        assertEquals(35, Comfort.nearHeat(35));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "32, 0", "15, 0", "-0.5, -0.5", "-20, -20", "32.5, 0.5", "48, 16"})
    void bothLimitsAreComfortable(float felt, float expected) {
        assertEquals(expected, Comfort.discomfort(felt, Comfort.COLDEST, Comfort.HOTTEST));
    }
}
