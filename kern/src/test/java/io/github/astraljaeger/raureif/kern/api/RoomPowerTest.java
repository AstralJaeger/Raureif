package io.github.astraljaeger.raureif.kern.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RoomPowerTest {
    private static final int RANGE = 8;

    private static double ofBox(boolean covered, int width, int height, int depth) {
        int loss = 2 * (width * height + width * depth + height * depth);
        return RoomPower.perDegree(covered, width * height * depth, loss, RANGE);
    }

    private static double kilowatts(double perDegree, double outside) {
        return RoomPower.needed(perDegree, outside, 20) / 1_000;
    }

    /** About what a heating engineer would say. */
    @Test
    void aHouseNeedsSomeKilowatts() {
        double house = ofBox(true, 7, 4, 7);
        assertEquals(4.9, kilowatts(house, 0), 0.1, "a small house at 0 degrees");
        assertEquals(9.7, kilowatts(house, -20), 0.1, "twice the difference needs twice as much");
        assertTrue(kilowatts(ofBox(true, 16, 5, 10), 0) > 2 * kilowatts(house, 0), "a barn");
        assertEquals(0, kilowatts(house, 20));
    }

    /** Otherwise everybody would leave a hole in the roof. */
    @Test
    void openIsNeverCheaper() {
        double reach = ofBox(true, 2 * RANGE, 4, 2 * RANGE);
        assertEquals(3 * reach, ofBox(false, 1, 1, 1), 1e-9);
        assertEquals(3 * ofBox(true, 30, 9, 31), ofBox(false, 30, 9, 31), 1e-9, "a large hall");
        // A hall of 32 x 32 needs at least four devices that reach 8 blocks.
        assertTrue(4 * 3 * reach > ofBox(true, 32, 8, 32));
    }

    @Test
    void aWeakDeviceDoesNotReachItsTarget() {
        double perDegree = ofBox(true, 7, 4, 7);
        double enough = RoomPower.needed(perDegree, -20, 20);
        assertEquals(20, RoomPower.reached(perDegree, -20, enough), 1e-9);
        assertEquals(0, RoomPower.reached(perDegree, -20, enough / 2), 1e-9);
        assertEquals(-20, RoomPower.reached(perDegree, -20, 0), 1e-9);
        assertEquals(36, RoomPower.reached(perDegree, 48, -enough * 12 / 40), 1e-9, "for cooling too");
        assertEquals(5, RoomPower.reached(0, 0, 5), 1e-9, "a device that is walled in");
    }
}
