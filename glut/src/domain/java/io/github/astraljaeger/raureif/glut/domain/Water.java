package io.github.astraljaeger.raureif.glut.domain;

/** How much water a reservoir holds and collects, in thousandths of a bucket. */
public final class Water {
    public static final int BUCKET = 1_000;

    /** In one block. */
    public static final int MOST = 12 * BUCKET;

    /** For each block of the top, and each tick. */
    private static final int RAIN = 1;

    /** Snow has less water in it. */
    private static final int SNOW_PART = 4;

    private Water() {}

    /** What one block of the top collects, if rain or snow reaches it. */
    public static int collected(int ticks, boolean snow) {
        return ticks * RAIN / (snow ? SNOW_PART : 1);
    }

    /**
     * The water of blocks that belong together. It lies at the bottom, and as high in all blocks of a layer.
     *
     * @param total not more than all of them can hold
     * @param layers the layer of each block
     * @return the water of each block. Together, it is always the total.
     */
    public static int[] share(int total, int[] layers) {
        int[] shares = new int[layers.length];
        int left = total;
        for (int layer = 0; layer < Joining.HIGHEST; layer++) {
            int blocks = 0;
            for (int each : layers) {
                blocks += each == layer ? 1 : 0;
            }
            int here = Math.min(left, blocks * MOST);
            left -= here;
            for (int i = 0; i < layers.length; i++) {
                if (layers[i] == layer) {
                    shares[i] = (here + blocks - 1) / blocks; // the first ones get what cannot be divided
                    here -= shares[i];
                    blocks--;
                }
            }
        }
        if (left > 0) {
            throw new IllegalArgumentException("No room for " + left + " of " + total);
        }
        return shares;
    }
}
