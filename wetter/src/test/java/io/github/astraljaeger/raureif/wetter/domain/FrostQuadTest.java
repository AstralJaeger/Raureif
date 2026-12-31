package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.astraljaeger.raureif.wetter.domain.FrostQuad.Area;
import org.junit.jupiter.api.Test;

class FrostQuadTest {
    private static final Area LEAVES = new Area(0.25f, 0.5f, 0.5f, 0.75f);
    private static final Area FROST = new Area(0.75f, 1f, 0f, 0.25f);

    private static int[] quad(float[][] corners) {
        int[] quad = new int[32];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 3; j++) {
                quad[i * 8 + j] = Float.floatToRawIntBits(corners[i][j]);
            }
            quad[i * 8 + 3] = 0xFF123456;
            quad[i * 8 + 4] = Float.floatToRawIntBits(corners[i][3]);
            quad[i * 8 + 5] = Float.floatToRawIntBits(corners[i][4]);
            quad[i * 8 + 6] = 77;
            quad[i * 8 + 7] = 99;
        }
        return quad;
    }

    private static float value(int[] quad, int corner, int index) {
        return Float.intBitsToFloat(quad[corner * 8 + index]);
    }

    /** The upper side of a block, in the order of the game. */
    @Test
    void itLiesJustAboveAndUsesItsOwnTexture() {
        int[] top = quad(new float[][] {
            {0, 1, 0, 0.25f, 0.5f}, {0, 1, 1, 0.25f, 0.75f}, {1, 1, 1, 0.5f, 0.75f}, {1, 1, 0, 0.5f, 0.5f}
        });
        int[] before = top.clone();
        int[] frost = FrostQuad.above(top, LEAVES, FROST);
        assertArrayEquals(before, top, "the leaves themselves have changed");
        for (int corner = 0; corner < 4; corner++) {
            assertEquals(value(top, corner, 0), value(frost, corner, 0), 1e-6f);
            assertEquals(1.002f, value(frost, corner, 1), 1e-6f);
            assertEquals(value(top, corner, 2), value(frost, corner, 2), 1e-6f);
            assertEquals(-1, frost[corner * 8 + 3], "colour");
            assertEquals(77, frost[corner * 8 + 6], "light");
            assertEquals(99, frost[corner * 8 + 7], "direction");
        }
        assertEquals(0.75f, value(frost, 0, 4), 1e-6f);
        assertEquals(0f, value(frost, 0, 5), 1e-6f);
        assertEquals(1f, value(frost, 2, 4), 1e-6f);
        assertEquals(0.25f, value(frost, 2, 5), 1e-6f);
    }

    /** Leaves of a pack that stand at an angle, and only show a part of their texture. */
    @Test
    void anyAngleWorks() {
        float half = (float) Math.sqrt(0.5);
        int[] side = quad(new float[][] {
            {0, 1, 0, 0.3f, 0.5f}, {0, 0, 0, 0.3f, 0.6f}, {1, 0, 1, 0.4f, 0.6f}, {1, 1, 1, 0.4f, 0.5f}
        });
        int[] frost = FrostQuad.above(side, LEAVES, FROST);
        double x = value(frost, 0, 0);
        double z = value(frost, 0, 2);
        assertEquals(0.002, Math.hypot(x, z), 1e-6);
        assertEquals(0.002 * half, Math.abs(x), 1e-6);
        assertEquals(0.8f, value(frost, 0, 4), 1e-6f);
        assertEquals(0.1f, value(frost, 1, 5), 1e-6f);
    }
}
