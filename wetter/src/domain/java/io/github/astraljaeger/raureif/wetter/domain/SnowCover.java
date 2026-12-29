package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How the snow on a column of blocks builds up and melts. The game gives each column a turn every {@value #TICKS_PER_TURN}
 * ticks on average, and a turn changes one layer at most.
 */
public final class SnowCover {
    /** With the usual speed of random ticks. */
    public static final int TICKS_PER_TURN = 4_096;

    /** The highest limit that can be set. One more layer would be a full block. */
    public static final int MOST_LAYERS = 7;

    /**
     * Chance per turn for each layer after the first, so a single snowfall is visible but four layers take several. A
     * blizzard adds one in every turn.
     */
    private static final float DEEPER = 0.25f;

    /** Chance per turn and degree above freezing. */
    static final float MELTING = 0.15f;

    private SnowCover() {}

    /**
     * One turn.
     *
     * @param layers 0 to 8. More than the limit can only come from a player, and never change.
     * @param limit most layers that snow builds up to
     * @param temperature degrees Celsius right now
     * @param falling what falls there
     * @param random from 0 to 1, without 1
     * @return the new number of layers
     */
    public static int next(int layers, int limit, float temperature, Falling falling, float random) {
        float chance = chance(layers, limit, temperature, falling);
        return random < Math.abs(chance) ? layers + (chance > 0 ? 1 : -1) : layers;
    }

    /** Chance of one layer more in a turn, or of one layer less as a negative number. */
    static float chance(int layers, int limit, float temperature, Falling falling) {
        if (SnowRule.isSnow(temperature)) {
            return falling == Falling.NOTHING || layers >= limit
                    ? 0
                    : layers == 0 || falling == Falling.HEAVY ? 1 : DEEPER;
        }
        return layers > 0 && layers <= limit ? -Math.min(1, temperature * MELTING) : 0;
    }
}
