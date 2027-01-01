package io.github.astraljaeger.raureif.zeit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MarkedCubeTest {
    private static final int RADIUS = 6;

    /** Also with boxes that are partly or completely outside of the cube, or larger than it. */
    @Test
    void sameAsLookingAtEachBox() {
        Random random = new Random(1);
        int marked = 0;
        int all = 0;
        for (int round = 0; round < 50; round++) {
            int[] middle = {random.nextInt(-100, 100), random.nextInt(-100, 100), random.nextInt(-100, 100)};
            MarkedCube cube = new MarkedCube(middle[0], middle[1], middle[2], RADIUS);
            List<int[]> boxes = new ArrayList<>();
            for (int i = random.nextInt(6); i > 0; i--) {
                int[] box = new int[6];
                for (int axis = 0; axis < 3; axis++) {
                    box[axis] = middle[axis] + random.nextInt(-12, 9);
                    box[axis + 3] = box[axis] + random.nextInt(0, 30);
                }
                boxes.add(box);
                cube.add(box[0], box[1], box[2], box[3], box[4], box[5]);
            }
            for (int x = middle[0] - RADIUS; x <= middle[0] + RADIUS; x++) {
                for (int y = middle[1] - RADIUS; y <= middle[1] + RADIUS; y++) {
                    for (int z = middle[2] - RADIUS; z <= middle[2] + RADIUS; z++) {
                        boolean expected = false;
                        for (int[] box : boxes) {
                            expected |= x >= box[0] && x <= box[3] && y >= box[1] && y <= box[4] && z >= box[2] && z <= box[5];
                        }
                        assertEquals(expected, cube.contains(x, y, z), x + ", " + y + ", " + z);
                        marked += expected ? 1 : 0;
                        all++;
                    }
                }
            }
        }
        assertTrue(marked > all / 10 && marked < all * 9 / 10, "marked: " + marked + " of " + all);
    }

    @Test
    void distanceCountsInEachDirection() {
        MarkedCube cube = new MarkedCube(0, 64, 0, RADIUS);
        cube.add(5, 64, 0, 3);
        assertTrue(cube.contains(2, 67, -3));
        assertEquals(false, cube.contains(1, 64, 0));
        assertEquals(false, cube.contains(5, 68, 0));
    }
}
