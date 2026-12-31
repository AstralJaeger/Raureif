package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.pictures.Taste.Kind;
import io.github.astraljaeger.raureif.pictures.Taste.Sample;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class TasteTest {
    private static final int COLUMNS = 8;
    private static final Taste TASTE = new Taste(4, 0.5, 0.2, 0, sample -> 0);

    /** Two lines of sky above two lines of land. */
    private static Sample land(double distance) {
        Kind[] kinds = new Kind[4 * COLUMNS];
        double[] distances = new double[kinds.length];
        Arrays.fill(kinds, 0, 2 * COLUMNS, Kind.SKY);
        Arrays.fill(kinds, 2 * COLUMNS, kinds.length, Kind.LAND);
        Arrays.fill(distances, distance);
        return new Sample(COLUMNS, kinds, distances);
    }

    private static double withTrunk(int column, double distance) {
        Sample sample = land(20);
        for (int row = 0; row < 4; row++) {
            sample.kinds()[row * COLUMNS + column] = Kind.LOG;
            sample.distances()[row * COLUMNS + column] = distance;
        }
        return TASTE.score(sample);
    }

    @Test
    void aTrunkInTheMiddleIsWorst() {
        assertTrue(withTrunk(4, 8) < withTrunk(0, 8), "at the edge");
        assertTrue(withTrunk(4, 8) < withTrunk(4, 40), "far away");
        assertTrue(withTrunk(4, 8) < TASTE.score(land(20)), "none");
    }

    @Test
    void nothingMayBeTooClose() {
        assertEquals(Double.NEGATIVE_INFINITY, TASTE.score(land(3)));
        assertEquals(0, TASTE.score(land(20)), 1e-9, "as wished");
        assertTrue(TASTE.score(land(50)) < 0, "nothing in front");
    }

    @Test
    void hillsMakeASkyline() {
        assertEquals(0, land(20).skyline(), 1e-9);
        Sample hills = land(20);
        hills.kinds()[COLUMNS + 2] = Kind.LAND;
        assertTrue(hills.skyline() > 0.1);
    }
}
