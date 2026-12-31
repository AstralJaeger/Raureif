package io.github.astraljaeger.raureif.wege.domain;

/**
 * Where the blocks of a piece of path are. It is a slightly winding line, three blocks wide, from which most has gone.
 *
 * @param x where it begins
 * @param z the same
 * @param dx its direction, with a length of 1
 * @param dz the same
 * @param length in blocks
 */
public record PathShape(long seed, int x, int z, double dx, double dz, int length) {
    /** No block is farther away from the straight line. */
    public static final int REACH = 3;

    private static final double HALF_WIDTH = 1.5;
    private static final double WINDING = 1.4;
    private static final int GAP_LENGTH = 7;

    /** Of its length, how much is missing completely. */
    private static final float GAPS = 0.34f;

    /** The first blocks are always there, so that a sign never stands alone. */
    private static final int KEPT = 6;

    private static final float SINGLE_HOLES = 0.12f;

    public boolean has(int blockX, int blockZ) {
        double along = (blockX - x) * dx + (blockZ - z) * dz;
        if (along < 0 || along > length) {
            return false;
        }
        double across = (blockZ - z) * dx - (blockX - x) * dz;
        double winding = (Chance.smooth(seed, 1, along, 12) - 0.5) * 2 * WINDING * Math.min(1, along / KEPT);
        if (Math.abs(across - winding) > HALF_WIDTH || Chance.at(seed, blockX, blockZ) < SINGLE_HOLES) {
            return false;
        }
        return along <= KEPT || Chance.smooth(seed, 2, along, GAP_LENGTH) >= GAPS;
    }

    public int endX() {
        return x + (int) Math.round(dx * length);
    }

    public int endZ() {
        return z + (int) Math.round(dz * length);
    }
}
