package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LensTest {
    @Test
    void aPointIsFoundWhereItWasSeen() {
        Lens lens = new Lens(130, 25, 60, 16.0 / 9);
        for (double[] point : new double[][] {{0.5, 0.5}, {0.02, 0.9}, {0.97, 0.1}}) {
            assertArrayEquals(point, lens.find(lens.at(point[0], point[1])), 1e-9);
        }
    }

    /** As in the game: south is where z gets larger, and west is on the right then. */
    @Test
    void directionsAreThoseOfTheGame() {
        Lens south = new Lens(0, 0, 90, 2);
        assertArrayEquals(new double[] {0, 0, 1}, south.at(0.5, 0.5), 1e-9);
        assertTrue(south.at(1, 0.5)[0] < 0, "west is on the right");
        assertTrue(south.at(0.5, 0)[1] > 0, "up is up");
        assertEquals(-1, new Lens(90, 0, 90, 2).at(0.5, 0.5)[0], 1e-9, "a yaw of 90 is west");
        assertTrue(new Lens(0, 30, 90, 2).at(0.5, 0.5)[1] < 0, "a positive pitch is down");
        // 45 degrees up is the upper edge.
        assertEquals(0, south.find(new double[] {0, 1, 1})[1], 1e-9);
        assertNull(south.find(new double[] {0, 0, -1}), "behind the camera");
    }
}
