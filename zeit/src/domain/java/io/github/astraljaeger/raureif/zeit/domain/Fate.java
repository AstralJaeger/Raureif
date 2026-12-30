package io.github.astraljaeger.raureif.zeit.domain;

/**
 * Decides once and for all whether a block in a place can age. It only depends on the seed and the position, so it needs no
 * saved data, and what ages has an end: a place that is not chosen never ages, however long it takes.
 */
public final class Fate {
    /** Blocks between two points of the pattern that brings chosen places closer together. */
    private static final int PATCH = 3;

    private static final long PATTERN = 0x5DEECE66DL;
    private static final double UNIT = 0x1.0p-53;

    private Fate() {}

    /**
     * How large the share of aging blocks must at least be for this place to be among them. So with a larger share, all places
     * that were chosen before still are.
     *
     * <p>Among many places, the part of those that are chosen is that share, as long as it is not above one half. Some areas have
     * more of them and some have fewer, so that they look like patches and not like noise.
     *
     * @return more than 0. It can be more than 1, and then the place is only chosen with a larger amount.
     */
    public static double threshold(long seed, int x, int y, int z) {
        return (uniform(seed, x, y, z) + UNIT) / density(seed ^ PATTERN, x, y, z);
    }

    /** From 0 to 2, and 1 on average. It changes smoothly. */
    private static double density(long seed, int x, int y, int z) {
        int left = Math.floorDiv(x, PATCH);
        int bottom = Math.floorDiv(y, PATCH);
        int back = Math.floorDiv(z, PATCH);
        double right = (double) Math.floorMod(x, PATCH) / PATCH;
        double up = (double) Math.floorMod(y, PATCH) / PATCH;
        double front = (double) Math.floorMod(z, PATCH) / PATCH;
        double sum = 0;
        for (int corner = 0; corner < 8; corner++) {
            int i = corner & 1;
            int j = corner >> 1 & 1;
            int k = corner >> 2;
            sum += uniform(seed, left + i, bottom + j, back + k)
                    * (i == 0 ? 1 - right : right)
                    * (j == 0 ? 1 - up : up)
                    * (k == 0 ? 1 - front : front);
        }
        return 2 * sum;
    }

    /** From 0 to 1, without 1. */
    private static double uniform(long seed, int x, int y, int z) {
        long hash = mix(seed + 0x9E3779B97F4A7C15L * x);
        hash = mix(hash + 0xC2B2AE3D27D4EB4FL * y);
        hash = mix(hash + 0x165667B19E3779F9L * z);
        return (hash >>> 11) * UNIT;
    }

    private static long mix(long value) {
        long hash = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
        hash = (hash ^ hash >>> 27) * 0x94D049BB133111EBL;
        return hash ^ hash >>> 31;
    }
}
