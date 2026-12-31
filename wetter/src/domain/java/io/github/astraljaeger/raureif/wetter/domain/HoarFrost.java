package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How much hoarfrost a place shows. It only depends on what the place always has, its biome and height, and on one number for
 * everything around the player. So neighbouring places always fit to each other, whenever each of them was drawn.
 */
public final class HoarFrost {
    /** Heights in which it is the same, so that a mountain does not have to be drawn again for each tenth of a degree. */
    public static final int BAND = 8;

    /**
     * It comes this much below the limits below and goes this much above them. Without it, leaves would flicker while the temperature
     * is close to a limit.
     */
    static final float SLACK = 1f;

    /** A tenth of a degree per second. So the frost of a night comes and goes within a minute, also after sleeping. */
    static final float SLOWNESS = 0.005f;

    private static final float FIRST = 0f;
    private static final float SECOND = -2f;
    private static final float ROUNDED_TO = 0.5f;

    private float shift = Float.NaN;

    /**
     * Must be called once per tick.
     *
     * @param target what season, night and weather add to the temperature now, or NaN if nobody knows
     */
    public void tick(float target) {
        if (Float.isNaN(target) || Float.isNaN(shift)) {
            shift = target;
            return;
        }
        float wanted = Math.clamp(shift, target - SLACK, target + SLACK);
        shift += Math.clamp(wanted - shift, -SLOWNESS, SLOWNESS);
    }

    /** At once, as after a journey to another dimension. */
    public void forget() {
        shift = Float.NaN;
    }

    /** What to use for {@link #step}, or NaN for no frost at all. Rounded, so that it does not change with every tick. */
    public float shift() {
        return Math.round(shift / ROUNDED_TO) * ROUNDED_TO + (Float.isNaN(shift) ? Float.NaN : 0f);
    }

    /**
     * @param base temperature of the place without season, night and weather
     * @param shift from {@link #shift()}
     * @return 0 for none, 1 for a little, 2 for much
     */
    public static int step(float base, float shift) {
        float temperature = base + shift;
        // Comparing with NaN is false, so unknown means none.
        return temperature <= SECOND ? 2 : temperature <= FIRST ? 1 : 0;
    }
}
