package io.github.astraljaeger.raureif.wetter.domain;

/**
 * The day temperatures in degrees Celsius at which a plant grows. Below {@code coldest} and above {@code hottest} it does
 * not grow at all, and between {@code bestFrom} and {@code bestTo} it grows fastest. In between, straight lines connect
 * the two, because they are the easiest to explain and to check.
 *
 * @param speed multiplies the result, 1 for an ordinary plant
 */
public record PlantClimate(float coldest, float bestFrom, float bestTo, float hottest, float speed) {
    /**
     * No growth up to here. The first and last day with 6 °C are the borders of the time with frosty nights, which are 6
     * °C colder. This number decides how hard the first days of a new world are: with 0 instead, the first wheat in
     * plains is ripe on day 7 and not on day 15.
     */
    static final float COLDEST = 6f;

    /** Cool, so that spring is the best season in plains, and a cold biome has a short but good summer. */
    static final float BEST_FROM = 10f;

    /** From here on, more heat slows plants down. Plains then reach speed 1 at their hottest, which is 24 °C. */
    static final float BEST_TO = 14f;

    /** No growth from here on, which is the whole summer in a desert. */
    static final float HOTTEST = 44f;

    /** For every plant without an entry in the data map. */
    public static final PlantClimate USUAL = new PlantClimate(COLDEST, BEST_FROM, BEST_TO, HOTTEST, 1f);

    public PlantClimate {
        if (!(coldest <= bestFrom && bestFrom <= bestTo && bestTo <= hottest)) {
            throw new IllegalArgumentException("Temperatures are not in order: " + coldest + ", " + bestFrom + ", "
                    + bestTo + ", " + hottest);
        }
        if (!(speed >= 0)) {
            throw new IllegalArgumentException("Speed must not be negative: " + speed);
        }
    }

    /** With the usual best temperatures, as far as they lie between the given limits. */
    public static PlantClimate withLimits(float coldest, float hottest, float speed) {
        return new PlantClimate(
                coldest,
                Math.clamp(BEST_FROM, coldest, hottest),
                Math.clamp(BEST_TO, coldest, hottest),
                hottest,
                speed);
    }

    /** With the usual limits, which move apart if the best temperatures lie outside of them. */
    public static PlantClimate withBest(float bestFrom, float bestTo, float speed) {
        return new PlantClimate(Math.min(COLDEST, bestFrom), bestFrom, bestTo, Math.max(HOTTEST, bestTo), speed);
    }

    /** How well the temperature suits the plant, from 0 for no growth to 1 for the best temperatures. */
    float suits(float temperature) {
        if (temperature < bestFrom) {
            return temperature <= coldest ? 0f : (temperature - coldest) / (bestFrom - coldest);
        }
        if (temperature <= bestTo) {
            return 1f;
        }
        return temperature >= hottest ? 0f : (hottest - temperature) / (hottest - bestTo);
    }
}
