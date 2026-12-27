package io.github.astraljaeger.raureif.kern.domain;

/** The local temperature formula. Uses primitives only, because it runs per block and per player. */
public final class LocalClimate {
    /** Spreads the vanilla biomes from -19 °C in frozen peaks to 35 °C in deserts, as yearly averages. */
    private static final float DEGREES_PER_BIOME_UNIT = 20f;

    /** Puts the yearly average of plains at 11 °C, which is typical for a mild climate with four seasons. */
    private static final float BASE = -5f;

    /** Makes nights in plains freeze from late fall to early spring, and come close to it in the middle of both. */
    private static final float NIGHT_OFFSET = -6f;
    private static final int ALTITUDE_START = 80;
    private static final float BLOCKS_PER_DEGREE = 16f;

    private static final int NIGHT_START = 13_000;
    private static final int NIGHT_END = 23_000;

    private LocalClimate() {}

    /** Yearly average by day in degrees Celsius, from a vanilla biome temperature such as 0.8 for plains. */
    public static float fromVanilla(float biomeTemperature) {
        return DEGREES_PER_BIOME_UNIT * biomeTemperature + BASE;
    }

    /**
     * Temperature in degrees Celsius before other mods add their part.
     *
     * @param yearlyAverage degrees Celsius of the biome by day, without altitude cooling
     * @param seasonOffset from {@link YearCurve#offset}, or 0 without seasons
     * @param night whether it is night
     * @param y block height
     * @param altitudeCooling whether it gets colder high above the ground
     */
    public static float temperature(
            float yearlyAverage, float seasonOffset, boolean night, int y, boolean altitudeCooling) {
        float altitude = altitudeCooling ? Math.max(0, y - ALTITUDE_START) / BLOCKS_PER_DEGREE : 0f;
        return yearlyAverage + seasonOffset + (night ? NIGHT_OFFSET : 0f) - altitude;
    }

    /** Whether a vanilla time of day falls into the night. Unlike vanilla's own check, storms do not count. */
    public static boolean isNight(long dayTime) {
        long time = Math.floorMod(dayTime, (long) WorldCalendar.TICKS_PER_DAY);
        return time >= NIGHT_START && time < NIGHT_END;
    }
}
