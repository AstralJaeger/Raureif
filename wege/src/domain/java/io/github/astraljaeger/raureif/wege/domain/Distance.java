package io.github.astraljaeger.raureif.wege.domain;

/** Distances as somebody would carve them into a sign. */
public final class Distance {
    private static final int STEP = 100;

    private Distance() {}

    public static double between(int x, int z, int otherX, int otherZ) {
        return Math.hypot((double) otherX - x, (double) otherZ - z);
    }

    /** To the next hundred, and never 0. */
    public static int rounded(double blocks) {
        return Math.max(STEP, (int) Math.round(blocks / STEP) * STEP);
    }
}
