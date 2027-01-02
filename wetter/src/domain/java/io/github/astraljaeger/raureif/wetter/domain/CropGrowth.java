package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How fast crops grow. Speed 1 is that of an ordinary crop at 24 °C, the hottest day in plains, and a chance is the share
 * of growth attempts that are let through. Creates no objects, because it runs for every growth attempt.
 *
 * <p>All temperatures are those of the day in degrees Celsius. Otherwise crops would stop and go twice a day, and
 * sleeping would change the harvest.
 */
public final class CropGrowth {
    /** Speed at the best temperatures. Together with them, it gives plains 29 harvests a year. */
    private static final float BEST_SPEED = 1.5f;

    /**
     * How much the season adds in the middle of spring and takes away in the middle of fall. Both have the same
     * temperature, so spring would not be the better one without it.
     */
    private static final float SEASON_SWING = 0.2f;

    /** Middle of spring, as a part of the year. */
    private static final double MID_SPRING = 0.125;

    private static final float RAIN_BONUS = 1.25f;

    /** On wet farmland in a heatwave. Not more than for rain, or a crop could be faster than {@link #fastest}. */
    private static final float HEATWAVE_BONUS = 1.25f;

    /** A roof brings the temperature halfway to this. It is planned to do the same for players. */
    private static final float SHELTERED_TEMPERATURE = 15f;

    /** A roof alone never gives more, so a field under the sky stays the best in good weather. */
    private static final float SHELTERED_LIMIT = 1f;

    /** Below a roof, a crop grows at least this fast in any cold with a heat source, and in any heat with something cold. */
    private static final float TEMPERED = 1f;

    /**
     * The same below greenhouse glass, which is expensive: as on the best day of the year, whatever the season is. This is the only
     * place for the number.
     */
    private static final float GREENHOUSE = 1.5f;

    private CropGrowth() {}

    /**
     * What the season changes in addition to the temperature, without jumps.
     *
     * @param partOfYear from 0 at the start of spring to 1 at the end of winter
     */
    public static float seasonFactor(double partOfYear) {
        return 1f + SEASON_SWING * (float) Math.cos(2 * Math.PI * (partOfYear - MID_SPRING));
    }

    /**
     * Speed under the open sky in dry weather.
     *
     * @param seasonFactor from {@link #seasonFactor}
     */
    public static float outdoor(PlantClimate plant, float temperature, float seasonFactor) {
        return plant.speed() * BEST_SPEED * plant.suits(temperature) * seasonFactor;
    }

    /** Speed in a dimension without seasons. There the temperature does not count, so farms in the Nether work. */
    public static float withoutSeasons(PlantClimate plant) {
        return plant.speed();
    }

    /**
     * Speed while rain falls on the crop.
     *
     * @param outdoor speed of this crop under the open sky
     */
    public static float inRain(float outdoor) {
        return outdoor * RAIN_BONUS;
    }

    /**
     * Speed on wet farmland in a heatwave. The heat does it no harm, and the sun makes it faster. Both speeds are those of the
     * same place with the same protection.
     *
     * @param now with the temperature of the heatwave
     * @param usual without it
     */
    static float onWetSoil(float now, float usual) {
        return Math.max(now, usual) * HEATWAVE_BONUS;
    }

    /**
     * Speed below a roof, which helps against cold and heat. Never slower than outside.
     *
     * @param temperature outside
     * @param outdoor speed of this crop under the open sky
     * @param keepsOutCold false if the roof only gives shade. That is so during a frost.
     */
    public static float sheltered(PlantClimate plant, float temperature, float outdoor, boolean keepsOutCold) {
        return keepsOutCold || !isTooCold(plant, temperature) ? sheltered(plant, temperature, outdoor) : outdoor;
    }

    /** The same below a roof that also keeps out the cold. */
    static float sheltered(PlantClimate plant, float temperature, float outdoor) {
        float speed = BEST_SPEED * plant.suits(sheltered(temperature));
        return Math.max(outdoor, plant.speed() * Math.min(SHELTERED_LIMIT, speed));
    }

    /**
     * Speed below a roof with a heat source nearby. The heat only makes a difference if it is too cold for the crop.
     *
     * @param temperature outside
     * @param sheltered speed of this crop below a roof
     */
    public static float heated(PlantClimate plant, float temperature, float sheltered) {
        return isTooCold(plant, temperature) ? Math.max(sheltered, plant.speed() * TEMPERED) : sheltered;
    }

    /** The same with something cold nearby. It only makes a difference if it is too hot for the crop also in the shade. */
    static float cooled(PlantClimate plant, float temperature, float sheltered) {
        return needsCooling(plant, temperature) ? Math.max(sheltered, plant.speed() * TEMPERED) : sheltered;
    }

    /** Below greenhouse glass, if nothing is left that is too cold or too hot. */
    static float inGreenhouse(PlantClimate plant, float speed) {
        return Math.max(speed, plant.speed() * GREENHOUSE);
    }

    /** So hot that a roof alone is not enough for a crop that grows well. */
    static boolean needsCooling(PlantClimate plant, float temperature) {
        return temperature > plant.bestTo() && BEST_SPEED * plant.suits(sheltered(temperature)) < SHELTERED_LIMIT;
    }

    /** Colder than the plant likes it, so warmth would help. */
    static boolean isTooCold(PlantClimate plant, float temperature) {
        return temperature < plant.bestFrom();
    }

    /** No crop of this kind is ever faster, whatever the weather. */
    public static float fastest(PlantClimate plant) {
        return plant.speed() * Math.max(BEST_SPEED * (1f + SEASON_SWING), GREENHOUSE) * RAIN_BONUS;
    }

    /**
     * Chance that a growth attempt is let through. Attempts can only be rejected, so nothing grows faster than in
     * vanilla.
     *
     * @param slowdown how many times as long a crop takes at speed 1, at least 1
     */
    public static float chance(float speed, float slowdown) {
        return Math.min(1f, speed / slowdown);
    }

    private static float sheltered(float temperature) {
        return (temperature + SHELTERED_TEMPERATURE) / 2f;
    }

    /** What lets a crop grow at a temperature at which it does not grow under the open sky. */
    public enum Remedy {
        /** It grows already. */
        NONE,
        /** Too cold, but a roof is enough. */
        ROOF,
        /** Too cold, also below a roof. */
        HEATED_ROOF,
        /** Too hot, but a roof is enough. */
        SHADE,
        /** Too hot, also below a roof. Only something cold nearby would help. */
        HOPELESS;

        /** @param keepsOutCold as in {@link CropGrowth#sheltered(PlantClimate, float, float, boolean)} */
        public static Remedy of(PlantClimate plant, float temperature, boolean keepsOutCold) {
            if (plant.suits(temperature) > 0) {
                return NONE;
            }
            boolean roofIsEnough = plant.suits(sheltered(temperature)) > 0;
            if (isTooCold(plant, temperature)) {
                return roofIsEnough && keepsOutCold ? ROOF : HEATED_ROOF;
            }
            return roofIsEnough ? SHADE : HOPELESS;
        }
    }
}
