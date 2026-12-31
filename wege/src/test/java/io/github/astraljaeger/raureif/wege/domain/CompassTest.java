package io.github.astraljaeger.raureif.wege.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CompassTest {
    @Test
    void northIsWhereZGetsSmaller() {
        assertEquals(Compass.NORTH, Compass.towards(0, -500));
        assertEquals(Compass.SOUTH, Compass.towards(0, 500));
        assertEquals(Compass.EAST, Compass.towards(500, 0));
        assertEquals(Compass.WEST, Compass.towards(-500, 0));
        assertEquals(Compass.NORTH_EAST, Compass.towards(400, -500));
        assertEquals(Compass.NORTH_WEST, Compass.towards(-400, -500));
        assertEquals(Compass.SOUTH_EAST, Compass.towards(400, 500));
        assertEquals(Compass.SOUTH_WEST, Compass.towards(-400, 500));
    }

    /** Whoever walks as far as the sign says, in the direction that it says, is close enough to see a village. */
    @Test
    void itIsRoughButNotWrong() {
        for (int degrees = 0; degrees < 360; degrees++) {
            int dx = (int) (1_000 * Math.sin(Math.toRadians(degrees)));
            int dz = (int) (-1_000 * Math.cos(Math.toRadians(degrees)));
            double said = switch (Compass.towards(dx, dz)) {
                case NORTH -> 0;
                case NORTH_EAST -> 45;
                case EAST -> 90;
                case SOUTH_EAST -> 135;
                case SOUTH -> 180;
                case SOUTH_WEST -> 225;
                case WEST -> 270;
                case NORTH_WEST -> 315;
            };
            double off = Math.abs((said - degrees + 540) % 360 - 180);
            assertTrue(off <= 22.7, degrees + " degrees are not " + said);
        }
    }

    @Test
    void distancesAreRound() {
        assertEquals(100, Distance.rounded(3));
        assertEquals(800, Distance.rounded(849));
        assertEquals(900, Distance.rounded(851));
    }
}
