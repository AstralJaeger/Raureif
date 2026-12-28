package io.github.astraljaeger.raureif.wetter.domain;

/** Whether rain falls as snow. Creates no objects, because clients ask for hundreds of places in every frame. */
public final class SnowRule {
    /** Degrees Celsius. */
    private static final float WARMEST_SNOW = 0f;

    /** Degrees Celsius. More would be visible as rain where the server has snow. */
    static final float LARGEST_SHIFT = 0.5f;

    private SnowRule() {}

    public static boolean isSnow(float temperature) {
        return temperature <= WARMEST_SNOW;
    }

    /**
     * A small difference in temperature that belongs to a column of blocks and never changes. On screen, rain and snow
     * then mix where it is close to the limit, instead of all changing at once.
     */
    public static float shift(int x, int z) {
        int hash = x * 0x1B873593 ^ z * 0x2545F491;
        hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
        hash = (hash ^ hash >>> 13) * 0x297A2D39;
        hash ^= hash >>> 16;
        return ((hash & 0xFFFF) / 65535f - 0.5f) * 2 * LARGEST_SHIFT;
    }
}
