package io.github.astraljaeger.raureif.hitze.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PlayerExposureTest {
    private static PlayerExposure unprotected(float value) {
        return new PlayerExposure(value, 0);
    }

    /**
     * The table "Everyday heat and cold" in wiki/packs/danger-times.md: temperature by day and at night under the open
     * sky, and the seconds until 25. The other stages take two and three times as long.
     */
    @ParameterizedTest
    @CsvSource({
        // place, day 1, middle of spring and fall, middle of summer, middle of winter: day, seconds, night, seconds
        "plains day 1, 2, 0, -4, 125",
        "plains spring, 11, 0, 5, 0",
        "plains summer, 24, 0, 18, 0",
        "plains winter, -2, 250, -8, 63",
        "taiga day 1, -9, 56, -15, 34",
        "taiga spring, 0, 0, -6, 84",
        "taiga summer, 13, 0, 7, 0",
        "taiga winter, -13, 39, -19, 27",
        "snowy plains day 1, -14, 36, -20, 25",
        "snowy plains spring, -5, 100, -11, 46",
        "snowy plains summer, 8, 0, 2, 0",
        "snowy plains winter, -18, 28, -24, 21",
        "desert day 1, 26, 0, 20, 0",
        "desert spring, 35, 167, 29, 0",
        "desert summer, 48, 32, 42, 50",
        "desert winter, 22, 0, 16, 0",
        "jungle day 1, 5, 0, -1, 500",
        "jungle spring, 14, 0, 8, 0",
        "jungle summer, 27, 0, 21, 0",
        "jungle winter, 1, 0, -5, 100",
        "frozen peaks day 1, -28, 18, -34, 15",
        "frozen peaks spring, -19, 27, -25, 20",
        "frozen peaks summer, -6, 84, -12, 42",
        "frozen peaks winter, -32, 16, -38, 14",
        "nether, 35, 167, 35, 167",
    })
    void tableHolds(String place, float day, int daySeconds, float night, int nightSeconds) {
        assertTimes(place + " by day", day, daySeconds);
        assertTimes(place + " at night", night, nightSeconds);
    }

    private static void assertTimes(String place, float temperature, int seconds) {
        float discomfort = Comfort.discomfort(temperature, Comfort.COLDEST, Comfort.HOTTEST);
        PlayerExposure exposure = unprotected(0);
        if (seconds == 0) {
            for (int second = 0; second < 1_000; second++) {
                exposure.advance(discomfort, 0, 1);
            }
            assertEquals(0, exposure.value(), place);
            return;
        }
        assertEquals(temperature > 0, discomfort > 0, place);
        for (int stage = 1; stage <= 3; stage++) {
            int expected = seconds * stage;
            int needed = secondsUntil(unprotected(0), discomfort, 25 * stage);
            // Each stage can only begin with a whole second.
            assertTrue(needed <= expected + 1 && needed > expected - stage - 1, place + ", stage " + stage + ": " + needed);
        }
        for (int second = 0; second < 5_000; second++) {
            exposure.advance(discomfort, 0, 1);
        }
        assertEquals(75, Math.abs(exposure.value()), place + " without an event");
        assertEquals(Stage.SEVERE, exposure.stage(), place);
    }

    private static int secondsUntil(PlayerExposure exposure, float discomfort, float amount) {
        int seconds = 0;
        while (Math.abs(exposure.value()) < amount) {
            exposure.advance(discomfort, discomfort, 1);
            seconds++;
            assertTrue(seconds < 10_000, "never reaches " + amount);
        }
        return seconds;
    }

    /** With an event: blizzard and heatwave in plains, desert and snowy plains, open and below a roof. */
    @ParameterizedTest
    @CsvSource({"-14, 143", "-20, 100", "-2.5, 800", "-30, 67", "-7.5, 267", "36, 500", "60, 72", "37.5, 364"})
    void harmBeginsAt100(float temperature, int seconds) {
        float discomfort = Comfort.discomfort(temperature, Comfort.COLDEST, Comfort.HOTTEST);
        PlayerExposure exposure = unprotected(0);
        assertEquals(seconds, secondsUntil(exposure, discomfort, 100), 1.0);
        assertEquals(Stage.HARMFUL, exposure.stage());
        assertFalse(exposure.isHarmDue(), "not at once");
        List<Integer> hits = new ArrayList<>();
        for (int second = 1; second <= 12; second++) {
            exposure.advance(discomfort, discomfort, 1);
            if (exposure.isHarmDue()) {
                hits.add(second);
            }
        }
        assertEquals(List.of(3, 7, 11), hits, "every 4 seconds from the first at 100 on");
        assertEquals(100, Math.abs(exposure.value()));
    }

    @Test
    void harmEndsWithTheEvent() {
        PlayerExposure exposure = unprotected(-100);
        for (int second = 0; second < 3; second++) {
            exposure.advance(-20, -12, 1);
        }
        assertFalse(exposure.isHarmDue());
        exposure.advance(-20, 0, 1);
        assertFalse(exposure.isHarmDue(), "would have been the next one");
        assertEquals(-98, exposure.value());
        assertEquals(Stage.SEVERE, exposure.stage());
        for (int second = 0; second < 100; second++) {
            exposure.advance(-20, 0, 1);
            assertFalse(exposure.isHarmDue());
        }
        assertEquals(-75, exposure.value(), "everyday cold");
    }

    /** A heatwave does not make the cold night in a snowy biome deadly, and a blizzard not the heat of the Nether. */
    @ParameterizedTest
    @CsvSource({"-10, 12, -75", "10, -12, 75", "-10, -12, -100", "10, 12, 100", "-10, 0, -75"})
    void eventOnlyCountsInItsDirection(float discomfort, float danger, float expected) {
        PlayerExposure exposure = unprotected(0);
        for (int second = 0; second < 1_000; second++) {
            exposure.advance(discomfort, danger, 1);
        }
        assertEquals(expected, exposure.value());
    }

    @Test
    void comfortTakesAwayTwoPerSecond() {
        PlayerExposure exposure = unprotected(-75);
        exposure.advance(0, 0, 10);
        assertEquals(-73, exposure.value(), "whatever the rate is");
        assertEquals(-1, exposure.trend());
        for (int second = 0; second < 37; second++) {
            exposure.advance(0, 0, 1);
        }
        assertEquals(0, exposure.value());
        assertEquals(Stage.COMFORTABLE, exposure.stage());
        exposure.advance(0, 0, 1);
        assertTrue(exposure.isClear());
        assertEquals("0.0", String.valueOf(exposure.value()), "not -0.0");
    }

    /** Cold is gone first. It never jumps to the other side. */
    @Test
    void heatFirstWarmsUp() {
        PlayerExposure exposure = unprotected(-5);
        float last = -5;
        for (int second = 0; second < 3; second++) {
            exposure.advance(20, 12, 1);
            assertTrue(exposure.value() > last && exposure.value() <= 0);
            last = exposure.value();
        }
        assertEquals(0, exposure.value());
        exposure.advance(20, 12, 1);
        assertEquals(1, exposure.value());
        assertTrue(exposure.isHot());
    }

    @ParameterizedTest
    @ValueSource(floats = {0.1f, 1, 10})
    void rateChangesTheRise(float rate) {
        PlayerExposure exposure = unprotected(0);
        exposure.advance(-10, 0, rate);
        assertEquals(-0.5f * rate, exposure.value(), 1e-6);
    }

    @Test
    void newPlayersHaveFiveMinutes() {
        PlayerExposure exposure = new PlayerExposure();
        for (int second = 0; second < 300; second++) {
            exposure.advance(-20, -12, 10);
            assertEquals(0, exposure.value(), "after " + second);
        }
        assertEquals(0, exposure.protectedTicks());
        exposure.advance(-20, -12, 1);
        assertEquals(-1, exposure.value());
    }

    @Test
    void waterOnlyHelpsAgainstHeat() {
        PlayerExposure hot = unprotected(80);
        hot.coolDown(25);
        assertEquals(55, hot.value());
        assertEquals(Stage.STRONG, hot.stage());
        hot.coolDown(25);
        hot.coolDown(25);
        hot.coolDown(25);
        assertEquals(0, hot.value());
        PlayerExposure cold = unprotected(-60);
        cold.coolDown(25);
        assertEquals(-60, cold.value());
    }

    @Test
    void clearLeavesNothingButTheFirstMinutes() {
        PlayerExposure exposure = new PlayerExposure(-100, 400);
        exposure.clear();
        assertTrue(exposure.isClear());
        assertEquals(Stage.COMFORTABLE, exposure.stage());
        assertEquals(400, exposure.protectedTicks());
        assertFalse(exposure.isHarmDue());
    }

    @ParameterizedTest
    @CsvSource({"24.9, 20", "25, 25", "-24.9, -20", "-75, -75", "4.9, 0", "-4.9, 0", "100, 100", "-99.9, -95"})
    void othersSeeStepsOfFive(float value, int expected) {
        assertEquals(expected, unprotected(value).shown());
    }

    @Test
    void savedDataCanBeAnything() {
        assertEquals(0, new PlayerExposure(Float.NaN, 0).value());
        assertEquals(100, new PlayerExposure(Float.POSITIVE_INFINITY, 0).value());
        assertEquals(-100, new PlayerExposure(-5_000, 0).value());
        assertEquals(0, new PlayerExposure(0, -1).protectedTicks());
        assertEquals(PlayerExposure.PROTECTED_TICKS, new PlayerExposure(0, Integer.MAX_VALUE).protectedTicks());
        assertEquals(Stage.SEVERE, new PlayerExposure(-80, 0).stage());
    }

    /** The rules of the spec for PlayerExposure, whatever happens. */
    @Test
    void valueStaysWithinItsLimits() {
        Random random = new Random(14);
        PlayerExposure exposure = unprotected(0);
        for (int second = 0; second < 200_000; second++) {
            float before = Math.abs(exposure.value());
            float discomfort = random.nextInt(4) == 0 ? 0 : (random.nextFloat() - 0.5f) * 200;
            float danger = random.nextInt(3) == 0 ? (random.nextFloat() - 0.5f) * 30 : 0;
            exposure.advance(discomfort, danger, 0.1f + random.nextFloat() * 9.9f);
            float after = Math.abs(exposure.value());
            assertTrue(after <= 100);
            if (danger == 0) {
                assertTrue(after <= 75 || after < before, "above 75 only with an event: " + before + " to " + after);
            }
            assertEquals(exposure.stage() == Stage.HARMFUL, after >= 100);
            if (random.nextInt(500) == 0) {
                exposure.coolDown(25);
            }
        }
    }
}
