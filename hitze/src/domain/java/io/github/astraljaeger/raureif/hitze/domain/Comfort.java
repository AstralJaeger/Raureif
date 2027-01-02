package io.github.astraljaeger.raureif.hitze.domain;

/** How warm a place feels to a player or an animal, in degrees Celsius. Uses primitives only, because it runs often. */
public final class Comfort {
    /** The range that a player without gear can stand. */
    public static final float COLDEST = 0f;

    public static final float HOTTEST = 32f;

    /** A roof brings the temperature halfway to this. So it is comfortable below one from -15 to 49 °C outside. */
    private static final float INDOORS = 15f;

    /** Below a roof and below this height, it is the same all year. */
    private static final int UNDERGROUND_BELOW = 40;

    private static final float UNDERGROUND = 12f;

    /** It never feels colder than this near a heat source. */
    private static final float HEATED = 15f;

    /** It never feels hotter than this near something that cools. */
    private static final float COOLED = 20f;

    /**
     * Neither limit of what a player can stand goes further than this from 0. Beyond every temperature of the seasons, so
     * that it only stops numbers without a meaning.
     */
    private static final double FARTHEST = 100;

    private Comfort() {}

    /**
     * The coldest that a player can stand. Never above {@link #HEATED}, so whatever somebody wears, there is always a range,
     * and a heat source is always enough.
     *
     * @param protection degrees against cold from everything that the player wears, below 0 if it does harm
     */
    public static float coldest(double protection) {
        return (float) Math.clamp(COLDEST - protection, -FARTHEST, HEATED);
    }

    /** The same for heat. Never below {@link #INDOORS}, to which every roof leads. */
    public static float hottest(double protection) {
        return (float) Math.clamp(HOTTEST + protection, INDOORS, FARTHEST);
    }

    /**
     * @param outside temperature under the open sky
     * @param roof whether there is a roof that counts
     * @param y height of the place
     */
    public static float felt(float outside, boolean roof, int y) {
        if (!roof) {
            return outside;
        }
        return y < UNDERGROUND_BELOW ? UNDERGROUND : (outside + INDOORS) / 2;
    }

    /** @param warmth degrees that the heat reaches at least, or infinity for a fire, to which one can go as close as needed */
    public static float nearHeat(float felt, float warmth) {
        return Math.max(felt, Math.min(warmth, HEATED));
    }

    /**
     * What it feels like where it is too hot and something cools. Never too cold, because nobody goes too close.
     *
     * @param coolness degrees that are left at most, or negative infinity if it is always enough
     */
    public static float nearCooling(float felt, float coolness, float coldest, float hottest) {
        return Math.min(felt, Math.max(coolness, Math.clamp(COOLED, coldest, hottest)));
    }

    /** Degrees outside of a range: below 0 if it is too cold, above 0 if it is too hot, and 0 within it. */
    public static float discomfort(float felt, float coldest, float hottest) {
        if (felt < coldest) {
            return felt - coldest;
        }
        return felt > hottest ? felt - hottest : 0f;
    }
}
