package io.github.astraljaeger.raureif.wege.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PathShapeTest {
    /** The box of the structure only has room for this much. */
    @Test
    void itStaysNearItsLine() {
        for (long seed = 0; seed < 100; seed++) {
            double angle = seed;
            PathShape path = new PathShape(seed, 10, -20, Math.cos(angle), Math.sin(angle), 40);
            int blocks = 0;
            for (int x = -60; x <= 80; x++) {
                for (int z = -90; z <= 50; z++) {
                    if (path.has(x, z)) {
                        blocks++;
                        assertTrue(
                                x >= Math.min(10, path.endX()) - PathShape.REACH
                                        && x <= Math.max(10, path.endX()) + PathShape.REACH
                                        && z >= Math.min(-20, path.endZ()) - PathShape.REACH
                                        && z <= Math.max(-20, path.endZ()) + PathShape.REACH,
                                x + ", " + z + " with seed " + seed);
                    }
                }
            }
            assertTrue(blocks >= 20 && blocks < 120, blocks + " blocks with seed " + seed);
        }
    }

    @Test
    void theChanceIsEven() {
        int low = 0;
        for (int i = 0; i < 10_000; i++) {
            float chance = Chance.at(42, i % 100, i / 100);
            assertTrue(chance >= 0 && chance < 1);
            low += chance < 0.25f ? 1 : 0;
        }
        assertTrue(low > 2_300 && low < 2_700, "below a quarter: " + low);
        assertFalse(Chance.at(1, 2, 3) == Chance.at(1, 3, 2));
        assertFalse(Chance.at(1, 2, 3) == Chance.at(2, 2, 3));
    }
}
