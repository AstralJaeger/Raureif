package io.github.astraljaeger.raureif.weite.domain;

/** Where a new player can be expected to begin. */
public final class StartRule {
    /** Of the game: snow falls below this, at normal height. About -2 °C over the year in Raureif: Kern. */
    private static final float COLDEST = 0.15f;

    /** Savannas and deserts are warmer. About 16 °C. */
    private static final float WARMEST = 1.05f;

    /** Blocks between the highest and the lowest place around the start. More is a slope, a cliff or a hole. */
    public static final int GENTLE = 6;

    private StartRule() {}

    /**
     * @param temperature of the biome, as the game counts it
     * @param hasPrecipitation whether rain or snow can fall
     */
    public static boolean isMild(float temperature, boolean hasPrecipitation) {
        return hasPrecipitation && temperature >= COLDEST && temperature <= WARMEST;
    }

    /**
     * @param heights of the ground at some places close to each other, below any water
     * @param seaLevel the first block above the sea
     */
    public static boolean isGentle(int[] heights, int seaLevel) {
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int height : heights) {
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
        }
        return lowest >= seaLevel && highest - lowest <= GENTLE;
    }
}
