package io.github.astraljaeger.raureif.wetter.domain;

/** How the slower growth of a sapling is spread over its stages. */
public final class SaplingGrowth {
    /** Trees never stop completely, not even in the coldest winter or in the heat of a desert. */
    private static final float SLOWEST = 0.25f;

    private SaplingGrowth() {}

    /**
     * Speed of a sapling. It follows the same temperatures as a crop, but a roof or a heat source make no difference.
     *
     * @param outdoor speed of a crop with these temperatures under the open sky
     */
    public static float speed(PlantClimate sapling, float outdoor) {
        return Math.max(outdoor, sapling.speed() * SLOWEST);
    }

    /**
     * Chance that the last of two equally long stages is let through, if the first one cannot be slowed down. The
     * average time of both together is then the same as if each were let through with the given chance.
     *
     * <p>In units of one stage at full speed, both should take {@code 2 / chance}. The first takes 1, which leaves
     * {@code 2 / chance - 1} for the last.
     */
    public static float lastStageChance(float chance) {
        return chance / (2f - chance);
    }
}
