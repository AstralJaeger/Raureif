package io.github.astraljaeger.raureif.zeit.domain;

/**
 * Decides in which tick a chunk has its turn. It only depends on the position of the chunk, so it stays the same while
 * players move, and nobody has to keep a list of all chunks.
 */
public final class ChunkRound {
    /** Chunks with the same turn are this far apart, so there are never more than two of them around a player in a tick. */
    private static final int WEST_TO_EAST = 20;

    private static final int NORTH_TO_SOUTH = 16;

    public static final int TICKS = WEST_TO_EAST * NORTH_TO_SOUTH;

    /** Chunks from the middle in each direction. */
    public static final int MOST_REACH = 8;

    private ChunkRound() {}

    @FunctionalInterface
    public interface Visitor {
        void visit(int chunkX, int chunkZ);
    }

    /**
     * Visits the chunks in a square whose turn it is. Over {@link #TICKS} ticks in a row, each of them has exactly one.
     *
     * @param reach chunks from the middle to the edge, up to {@link #MOST_REACH}
     * @param tick any count of ticks
     */
    public static void visit(int middleX, int middleZ, int reach, long tick, Visitor visitor) {
        int turn = (int) Math.floorMod(tick, (long) TICKS);
        for (int x = first(middleX - reach, turn % WEST_TO_EAST, WEST_TO_EAST); x <= middleX + reach; x += WEST_TO_EAST) {
            for (int z = first(middleZ - reach, turn / WEST_TO_EAST, NORTH_TO_SOUTH);
                    z <= middleZ + reach;
                    z += NORTH_TO_SOUTH) {
                visitor.visit(x, z);
            }
        }
    }

    /** The first number from here on with this remainder. */
    private static int first(int from, int remainder, int step) {
        return from + Math.floorMod(remainder - from, step);
    }
}
