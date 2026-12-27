package io.github.astraljaeger.raureif.kern.domain;

/** The local temperature formula. Uses primitives only, because it runs per block and per player. */
public final class LocalClimate {
    private static final float DEGREES_PER_BIOME_UNIT = 20f;
    private static final float BASE = -2f;
    private static final float NIGHT_OFFSET = -4f;
    private static final int ALTITUDE_START = 80;
    private static final float BLOCKS_PER_DEGREE = 16f;

    private static final int NIGHT_START = 13_000;
    private static final int NIGHT_END = 23_000;

    private LocalClimate() {}

    /** Converts a vanilla biome temperature, such as 0.8 for plains, to degrees Celsius. */
    public static float fromVanilla(float biomeTemperature) {
        return DEGREES_PER_BIOME_UNIT * biomeTemperature + BASE;
    }

    /**
     * Temperature in degrees Celsius before other mods add their part.
     *
     * @param baseTemperature degrees Celsius of the biome on a spring day, without altitude cooling
     * @param seasonOffset from {@link WorldCalendar#seasonOffset(int)}, or 0 without seasons
     * @param night whether it is night
     * @param y block height
     * @param altitudeCooling whether it gets colder high above the ground
     */
    public static float temperature(
            float baseTemperature, float seasonOffset, boolean night, int y, boolean altitudeCooling) {
        float altitude = altitudeCooling ? Math.max(0, y - ALTITUDE_START) / BLOCKS_PER_DEGREE : 0f;
        return baseTemperature + seasonOffset + (night ? NIGHT_OFFSET : 0f) - altitude;
    }

    /** Whether a vanilla time of day falls into the night. Unlike vanilla's own check, storms do not count. */
    public static boolean isNight(long dayTime) {
        long time = Math.floorMod(dayTime, (long) WorldCalendar.TICKS_PER_DAY);
        return time >= NIGHT_START && time < NIGHT_END;
    }
}
