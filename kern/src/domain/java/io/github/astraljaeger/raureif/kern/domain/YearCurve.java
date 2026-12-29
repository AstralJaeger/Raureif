package io.github.astraljaeger.raureif.kern.domain;

/**
 * How the temperature changes over the year: a cosine that is warmest in the middle of summer, coldest in the middle of
 * winter, and at the yearly average in the middle of spring and fall. It depends on the date alone and is smooth
 * everywhere, also from one year to the next.
 */
public final class YearCurve {
    /**
     * Degrees Celsius between the yearly average and the warmest or coldest day. It takes plains, with an average of
     * 11 °C, up to a comfortable 24 °C, and down to -2 °C, so that snow falls there in midwinter by day as well.
     */
    private static final float SWING = 13f;

    /**
     * The middle of summer, as a part of the year. Real climates are warmest about a month after the solstice, which is
     * near the middle of summer too. A later peak would move the first frost out of fall.
     */
    private static final double WARMEST = 1.5 / Season.COUNT;

    private YearCurve() {}

    /**
     * Degrees Celsius to add to the yearly average.
     *
     * @param elapsedTicks calendar ticks since day 1 of the first spring, or negative for a time before that
     */
    public static float offset(long elapsedTicks, int seasonLength) {
        long year = (long) Season.COUNT * seasonLength * WorldCalendar.TICKS_PER_DAY;
        // The remainder is exact, so late years are as precise as the first one.
        double partOfYear = (double) (elapsedTicks % year) / year;
        // StrictMath gives the same result on every platform, which Math does not promise.
        return (float) (SWING * StrictMath.cos(2 * Math.PI * (partOfYear - WARMEST)));
    }
}
