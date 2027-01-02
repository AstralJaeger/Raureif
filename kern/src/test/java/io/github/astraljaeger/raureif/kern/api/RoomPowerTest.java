package io.github.astraljaeger.raureif.kern.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RoomPowerTest {
    private record Box(boolean covered, int size, int loss) {
        static Box of(int width, int height, int depth) {
            return new Box(true, width * height * depth, 2 * (width * height + width * depth + height * depth));
        }

        double perDegree() {
            return RoomPower.perDegree(covered, size, loss);
        }
    }

    private static double kilowatts(Box room, double outside) {
        return RoomPower.needed(room.perDegree(), outside, 20) / 1_000;
    }

    /** About what a heating engineer would say. */
    @Test
    void aHouseNeedsSomeKilowatts() {
        assertEquals(4.9, kilowatts(Box.of(7, 4, 7), 0), 0.1, "a small house at 0 degrees");
        assertEquals(9.7, kilowatts(Box.of(7, 4, 7), -20), 0.1, "twice the difference needs twice as much");
        assertEquals(14.6, kilowatts(new Box(false, 1, 0), 0), 0.1, "three times as much outdoors");
        assertTrue(kilowatts(Box.of(16, 5, 10), 0) > 2 * kilowatts(Box.of(7, 4, 7), 0), "a barn");
        assertEquals(0, kilowatts(Box.of(7, 4, 7), 20));
    }

    @Test
    void aWeakDeviceDoesNotReachItsTarget() {
        double perDegree = Box.of(7, 4, 7).perDegree();
        double enough = RoomPower.needed(perDegree, -20, 20);
        assertEquals(20, RoomPower.reached(perDegree, -20, 20, enough), 1e-9);
        assertEquals(20, RoomPower.reached(perDegree, -20, 20, 5 * enough), 1e-9, "never more than wanted");
        assertEquals(0, RoomPower.reached(perDegree, -20, 20, enough / 2), 1e-9);
        assertEquals(-20, RoomPower.reached(perDegree, -20, 20, 0), 1e-9);
        assertEquals(36, RoomPower.reached(perDegree, 48, 24, enough * 12 / 40), 1e-9, "for cooling too");
    }
}
