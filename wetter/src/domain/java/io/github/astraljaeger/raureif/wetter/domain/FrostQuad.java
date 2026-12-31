package io.github.astraljaeger.raureif.wetter.domain;

/** Turns one side of a block, as the game draws it, into the frost on top of it. */
public final class FrostQuad {
    /** Of a corner: its place, its colour, its place on the texture, its light, and its direction. */
    private static final int X = 0;

    private static final int COLOUR = 3;
    private static final int U = 4;
    private static final int V = 5;

    /** Blocks. Enough to be above the leaves, and too little to be seen. */
    private static final float ABOVE = 0.002f;

    private static final int WHITE = -1;

    /** Where a texture is on the large picture with all of them. */
    public record Area(float u0, float u1, float v0, float v1) {}

    private FrostQuad() {}

    /**
     * @param corners all four, with the same number of values each
     * @return new ones, in the same order
     */
    public static int[] above(int[] corners, Area leaves, Area frost) {
        int size = corners.length / 4;
        float[] out = outwards(corners, size);
        int[] result = corners.clone();
        for (int corner = 0; corner < 4; corner++) {
            int start = corner * size;
            for (int axis = 0; axis < 3; axis++) {
                float place = Float.intBitsToFloat(corners[start + X + axis]) + out[axis] * ABOVE;
                result[start + X + axis] = Float.floatToRawIntBits(place);
            }
            result[start + COLOUR] = WHITE;
            float u = part(Float.intBitsToFloat(corners[start + U]), leaves.u0, leaves.u1);
            float v = part(Float.intBitsToFloat(corners[start + V]), leaves.v0, leaves.v1);
            result[start + U] = Float.floatToRawIntBits(frost.u0 + (frost.u1 - frost.u0) * u);
            result[start + V] = Float.floatToRawIntBits(frost.v0 + (frost.v1 - frost.v0) * v);
        }
        return result;
    }

    private static float part(float value, float from, float to) {
        return Math.clamp((value - from) / (to - from), 0f, 1f);
    }

    /** Where the side looks, with a length of 1. It can be at any angle, as in packs with bushy leaves. */
    private static float[] outwards(int[] corners, int size) {
        float[] a = new float[3];
        float[] b = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            a[axis] = Float.intBitsToFloat(corners[2 * size + axis]) - Float.intBitsToFloat(corners[axis]);
            b[axis] = Float.intBitsToFloat(corners[3 * size + axis]) - Float.intBitsToFloat(corners[size + axis]);
        }
        float[] out = {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
        float length = (float) Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
        for (int axis = 0; axis < 3 && length > 0; axis++) {
            out[axis] /= length;
        }
        return out;
    }
}
