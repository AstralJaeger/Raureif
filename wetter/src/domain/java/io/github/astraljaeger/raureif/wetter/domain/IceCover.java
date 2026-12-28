package io.github.astraljaeger.raureif.wetter.domain;

/** When water freezes and thaws. Still water follows the temperature by day, flowing water needs a long frost. */
public final class IceCover {
    /** Days in a row with {@link #isHardFrost hard frost} until flowing water freezes. */
    public static final int DAYS_OF_FROST = 3;

    /** Degrees Celsius by day. */
    private static final float STILL = 0f;

    private static final float FLOWING = -5f;

    private IceCover() {}

    /** @param day temperature by day in degrees Celsius */
    public static boolean freezesStill(float day) {
        return day <= STILL;
    }

    /** Cold enough for flowing water, if it lasts. */
    public static boolean isHardFrost(float day) {
        return day <= FLOWING;
    }

    /**
     * Whether ice thaws in this turn of its column, with the same speed as snow.
     *
     * @param flowing whether it was flowing water
     * @param random from 0 to 1, without 1
     */
    public static boolean thaws(float day, boolean flowing, float random) {
        return random < thawing(day, flowing);
    }

    /** Chance per turn that ice thaws, from 0 to 1. */
    static float thawing(float day, boolean flowing) {
        return Math.clamp((day - (flowing ? FLOWING : STILL)) * SnowCover.MELTING, 0f, 1f);
    }

    /** Whether it is cold enough at this moment, without the days that flowing water needs. */
    static boolean isFrost(float day, boolean flowing) {
        return flowing ? isHardFrost(day) : freezesStill(day);
    }
}
