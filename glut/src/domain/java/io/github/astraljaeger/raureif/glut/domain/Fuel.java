package io.github.astraljaeger.raureif.glut.domain;

/**
 * How long fuel lasts. A device only runs while it is needed, so a stack of coal is enough for a whole season in a closed room:
 * 64 pieces for 36 days.
 */
public final class Fuel {
    /** Times as long as in a furnace. So a piece of coal lasts a little more than 11 minutes, and everything else in proportion. */
    private static final double FACTOR = 8.5;

    private static final double TICKS_PER_DAY = 24_000;

    private Fuel() {}

    /** @param furnaceTicks how long one item burns in a furnace */
    public static int ticks(int furnaceTicks) {
        return (int) (furnaceTicks * FACTOR);
    }

    /**
     * @param left ticks that are left of the last item
     * @param furnaceTicks of each other item
     */
    public static double days(int left, int furnaceTicks, int items) {
        return (left + (double) ticks(furnaceTicks) * items) / TICKS_PER_DAY;
    }
}
