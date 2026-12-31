package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.pictures.FrostCheck.Place;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

class PictureTest {
    private static final int SIZE = 100;
    private static final int SKY = 0x78A7FF;
    private static final int LEAF = 0x2F4A2F;
    private static final int FROST = 0xC8D2DC;

    private static Picture paint(IntBinaryOperator colour) {
        int[] colours = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                colours[y * SIZE + x] = colour.applyAsInt(x, y);
            }
        }
        return new Picture(SIZE, SIZE, colours);
    }

    /** The upper half is sky, the lower half are leaves. */
    private static Picture forest(double frost, int light) {
        Random random = new Random(1);
        return paint((x, y) -> {
            int colour = y < SIZE / 2 ? SKY : random.nextDouble() < frost ? FROST : LEAF;
            return Math.min(255, Picture.red(colour) + light) << 16
                    | Math.min(255, Picture.green(colour) + light) << 8
                    | Math.min(255, Picture.blue(colour) + light);
        });
    }

    private static List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (int x = 0; x < SIZE; x += 2) {
            for (int y = 0; y < SIZE; y += 2) {
                places.add(new Place(x, y, y >= SIZE / 2));
            }
        }
        return places;
    }

    @Test
    void aForestIsFine() {
        assertEquals(List.of(), forest(0, 0).problems());
        assertEquals(List.of(), forest(0.4, 0).problems());
    }

    @Test
    void whatIsNoPictureIsFound() {
        assertEquals(2, paint((x, y) -> 0).problems().size(), "black, and only one colour");
        assertEquals(1, paint((x, y) -> SKY).problems().size(), "only sky");
        assertEquals(1, paint((x, y) -> y < 25 ? LEAF : SKY - x % 2).problems().size(), "almost only sky");
    }

    /** The game paints them in pink and black, here in the shade. */
    @Test
    void missingTexturesAreFound() {
        Picture forest = forest(0, 0);
        Picture broken = paint((x, y) -> x < 8 && y < 8 ? ((x / 4 + y / 4) % 2 == 0 ? 0x940094 : 0) : forest.at(x, y));
        assertEquals(1, broken.problems().size());
        assertTrue(broken.problems().getFirst().contains("missing texture"));
    }

    @Test
    void frostIsFound() {
        FrostCheck frost = FrostCheck.of(forest(0, 0), forest(0.4, 0), places());
        assertTrue(frost.isFrostThere(), frost.toString());
        assertEquals(1_250, frost.leaves());
        assertEquals(0, frost.others(), 1e-9);
        assertEquals(0.4, frost.whiteAfter(), 0.05);
    }

    @Test
    void nothingElseCountsAsFrost() {
        assertFalse(FrostCheck.of(forest(0, 0), forest(0, 0), places()).isFrostThere(), "no change");
        assertFalse(FrostCheck.of(forest(0.4, 0), forest(0, 0), places()).isFrostThere(), "frost that goes");
        assertFalse(FrostCheck.of(forest(0, 0), forest(0, 90), places()).isFrostThere(), "a brighter day");
        assertFalse(FrostCheck.of(forest(0, 0), forest(0.4, 0), List.of()).isFrostThere(), "no leaves");
    }
}
