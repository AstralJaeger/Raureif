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
        float fire = Float.POSITIVE_INFINITY;
        assertEquals(15, Comfort.nearHeat(-40, fire));
        assertEquals(15, Comfort.nearHeat(14.9f, fire));
        assertEquals(35, Comfort.nearHeat(35, fire));
        assertEquals(-40, Comfort.nearHeat(-40, Float.NEGATIVE_INFINITY), "nothing warm");
    }

    /** What an electric device reaches, if its power is not enough for more. */
    @Test
    void weakDevicesHelpALittle() {
        assertEquals(-5, Comfort.nearHeat(-20, -5));
        assertEquals(-3, Comfort.nearHeat(-3, -5), "it is warmer already");
        assertEquals(15, Comfort.nearHeat(-20, 22), "nobody has to go closer than they like");
        assertEquals(36, Comfort.nearCooling(48, 36, 0, 32));
        assertEquals(34, Comfort.nearCooling(34, 36, 0, 32), "it is colder already");
        assertEquals(24, Comfort.nearCooling(48, 24, 0, 32));
        assertEquals(20, Comfort.nearCooling(48, 12, 0, 32));
        assertEquals(48, Comfort.nearCooling(48, Float.POSITIVE_INFINITY, 0, 32), "nothing cold");
    }

    @ParameterizedTest
    @CsvSource({"0, 32, 20", "0, 15, 15", "30, 45, 30"})
    void coolingIsAlwaysEnough(float coldest, float hottest, float expected) {
        float felt = Comfort.nearCooling(60, Float.NEGATIVE_INFINITY, coldest, hottest);
        assertEquals(expected, felt);
        assertEquals(0, Comfort.discomfort(felt, coldest, hottest));
    }

    /** Whatever a mod or a datapack says, there is a range, and 15 degrees are always in it. */
    @ParameterizedTest
    @CsvSource({
        "0, 0, 0, 32",
        "12, -4, -12, 28", // four warm linings
        "-4, 12, 4, 44", // four cool ones
        "16, -4, -16, 28", // in leather
        "0.5, 0.25, -0.5, 32.25",
        "36, 28, -36, 60",
        "1000, 1000, -100, 100",
        "-1000, -1000, 15, 15",
        "1e300, -1e300, -100, 15",
    })
    void protectionMovesTheLimits(double cold, double heat, float coldest, float hottest) {
        assertEquals(coldest, Comfort.coldest(cold));
        assertEquals(hottest, Comfort.hottest(heat));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "32, 0", "15, 0", "-0.5, -0.5", "-20, -20", "32.5, 0.5", "48, 16"})
    void bothLimitsAreComfortable(float felt, float expected) {
        assertEquals(expected, Comfort.discomfort(felt, Comfort.COLDEST, Comfort.HOTTEST));
    }
}
