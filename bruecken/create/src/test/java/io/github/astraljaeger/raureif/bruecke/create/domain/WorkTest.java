package io.github.astraljaeger.raureif.bruecke.create.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkTest {
    private static final int HEATER = 16;

    /** Whoever takes the way through a motor and an electric heater without any loss gets the same. */
    @Test
    void asMuchAsTheSameWorkInElectricity() {
        assertEquals(480 * 200, Work.watts(64, 256));
        assertEquals(24_000, Work.watts(HEATER, 256));
        assertEquals(3_000, Work.watts(HEATER, 32), "a small house in plains, and one large water wheel");
        assertEquals(512, Work.stress(3_000));
    }

    @Test
    void theDirectionDoesNotMatter() {
        assertEquals(Work.watts(HEATER, 64), Work.watts(HEATER, -64));
        assertEquals(0, Work.watts(HEATER, 0));
    }

    @Test
    void aFasterShaftThanUsualGivesNothingMore() {
        assertEquals(Work.watts(HEATER, 256), Work.watts(HEATER, 1_000));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 93, 94, 2_999, 3_000, 7_421, 24_000})
    void theSpeedThatItAsksForIsEnough(int watts) {
        int speed = Work.speed(HEATER, watts);
        assertTrue(Work.watts(HEATER, speed) >= watts - 1, "enough");
        assertTrue(Work.watts(HEATER, speed - 1) < watts, "not more than it takes");
    }
}
