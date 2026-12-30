package io.github.astraljaeger.raureif.zeit.domain;

/**
 * What is around a block that has at least one side outside.
 *
 * @param damp whether it touches soil, plants or water, or stands right beside them
 * @param aboveDamp the same for the block below it
 * @param leaves whether leaves are above it
 * @param top whether nothing is on it
 * @param water whether it touches water
 */
public record Exposure(boolean damp, boolean aboveDamp, boolean leaves, boolean top, boolean water) {
    private static final double DAMP = 0.3;
    private static final double LEAVES = 0.15;
    private static final double ABOVE_DAMP = 0.12;
    private static final double TOP = 0.04;
    private static final double WALL = 0.015;
    private static final double CRACKED_TOP = 0.03;
    private static final double CRACKED = 0.02;

    /** The most that {@link #mossy} returns. */
    public static final double MOST_MOSSY = DAMP;

    /** The most that {@link #cracked} returns. */
    public static final double MOST_CRACKED = CRACKED_TOP;

    /** The share of such blocks that turn mossy in the end. */
    public double mossy() {
        return damp ? DAMP : leaves ? LEAVES : aboveDamp ? ABOVE_DAMP : top ? TOP : WALL;
    }

    /** The share of such blocks that crack in the end. */
    public double cracked() {
        return top ? CRACKED_TOP : CRACKED;
    }
}
