package io.github.astraljaeger.raureif.zeit.domain;

/** How fast a chosen block ages. All results are changes per hour with a player nearby, so 0.02 means 50 hours on average. */
public final class Weathering {
    /** Moss in constant warmth and full humidity, without rain. */
    private static final double MOSSY_HOURS = 17;

    private static final float COLDEST = 2;
    private static final float WARM = 10;
    private static final float HOT = 28;
    private static final float HOTTEST = 40;
    private static final double RAIN = 3;
    private static final double HUMIDITY_AT_WATER = 0.8;

    /** While it freezes every night and thaws every day. */
    private static final double FROST_HOURS = 16;

    /** In great heat. */
    private static final double HEAT_HOURS = 48;

    private static final float GREAT_HEAT = 35;
    private static final double ACID = 3;

    private Weathering() {}

    /**
     * @param temperature degrees Celsius by day
     * @param humidity of the biome, from 0 to 1
     * @param water whether the block touches water
     * @param rain whether rain falls on it
     * @param acid whether that rain is acid, in which moss does not grow
     */
    public static double mossy(float temperature, double humidity, boolean water, boolean rain, boolean acid) {
        if (acid || temperature <= COLDEST || temperature >= HOTTEST) {
            return 0;
        }
        double warmth = temperature < WARM
                ? (temperature - COLDEST) / (WARM - COLDEST)
                : temperature <= HOT ? 1 : (HOTTEST - temperature) / (HOTTEST - HOT);
        double damp = Math.max(Math.min(Math.max(humidity, 0), 1), water ? HUMIDITY_AT_WATER : 0);
        return warmth * damp * (rain ? RAIN : 1) / MOSSY_HOURS;
    }

    /**
     * @param day degrees Celsius by day
     * @param night the same at night
     * @param wet whether rain or snow ever falls there. Dry stone does not mind frost.
     * @param acid whether acid rain falls on it
     */
    public static double cracked(float day, float night, boolean wet, boolean acid) {
        double frost = wet && day > 0 && night <= 0 ? 1 / FROST_HOURS : 0;
        double heat = day >= GREAT_HEAT ? 1 / HEAT_HOURS : 0;
        return Math.max(frost, heat) * (acid ? ACID : 1);
    }
}
