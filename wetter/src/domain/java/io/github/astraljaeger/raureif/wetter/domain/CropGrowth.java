package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How fast crops grow. Speeds are relative to an ordinary summer day, and a chance is the share of growth attempts that
 * are let through. Uses primitives only, because it runs for every growth attempt.
 */
public final class CropGrowth {
    /** How far a heat source warms a sheltered crop, in blocks. */
    public static final int HEAT_RADIUS = 8;

    private static final float RAIN_BONUS = 1.25f;
    private static final float SHELTERED_WINTER = 0.5f;
    private static final float HEATED_WINTER = 1f;

    private CropGrowth() {}

    /**
     * Speed while rain falls on the crop.
     *
     * @param outdoor speed of this crop under the open sky
     */
    public static float inRain(float outdoor) {
        return outdoor * RAIN_BONUS;
    }

    /** Whether a roof or a heat source can make a difference. */
    public static boolean needsProtection(Season season) {
        return season == Season.WINTER;
    }

    /**
     * Speed below a roof. Never slower than outside, so a hardy crop loses nothing.
     *
     * @param outdoor speed of this crop under the open sky
     */
    public static float sheltered(Season season, float outdoor) {
        return needsProtection(season) ? Math.max(outdoor, SHELTERED_WINTER) : outdoor;
    }

    /**
     * Speed below a roof with a heat source nearby.
     *
     * @param outdoor speed of this crop under the open sky
     */
    public static float heated(Season season, float outdoor) {
        return needsProtection(season) ? Math.max(outdoor, HEATED_WINTER) : outdoor;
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
}
