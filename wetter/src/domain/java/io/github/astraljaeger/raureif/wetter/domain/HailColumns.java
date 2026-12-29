package io.github.astraljaeger.raureif.wetter.domain;

/**
 * In which order hail hits the 256 columns of a chunk. Over a whole storm, each of them gets its turn exactly once.
 * Everything follows from the time, so nothing has to be saved, and a restart in the middle hits nothing twice.
 */
public final class HailColumns {
    public static final int COLUMNS = 256;

    private HailColumns() {}

    /** @param start first tick of the storm, so that the next one has another order */
    public static long seed(long start, int chunkX, int chunkZ) {
        return mix(mix(start) ^ mix(chunkX * 0x9E3779B97F4A7C15L + chunkZ));
    }

    /**
     * How many columns have had their turn. Chunks are shifted against each other, so not all are due in the same tick.
     *
     * @param elapsed ticks of the storm that are over, from 0 to its duration
     * @return 0 at the start and {@link #COLUMNS} at the end
     */
    public static int reached(long seed, long elapsed, long duration) {
        return (int) ((elapsed * COLUMNS + Long.remainderUnsigned(seed, duration)) / duration);
    }

    /**
     * The column with a turn, as {@code x + 16 * z} within the chunk.
     *
     * @param turn from 0 to 255. Each has another column.
     */
    public static int column(long seed, int turn) {
        // Each step can be undone, so no two turns lead to the same column.
        int column = turn * ((int) (seed >>> 8) | 1) + (int) (seed >>> 40) & 0xFF;
        column ^= column >> 4;
        return column * ((int) (seed >>> 16) | 1) & 0xFF;
    }

    /** Spreads neighbouring numbers over all bits. The last steps of SplitMix64. */
    private static long mix(long value) {
        long mixed = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return mixed ^ mixed >>> 31;
    }
}
