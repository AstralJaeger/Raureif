package io.github.astraljaeger.raureif.wasser.domain;

/**
 * How much water a chunk can renew, and how fast that comes back.
 *
 * @param most sources that can form in a full chunk
 * @param perTick sources that come back per tick without rain
 * @param perTickOfRain the same while it rains or snows
 */
public record Supply(float most, float perTick, float perTickOfRain) {
    private static final float TICKS_PER_MINUTE = 1_200f;

    /** Rain never makes it slower, also where it does not reach the ground. */
    public static Supply perMinute(float most, float usual, float inRain) {
        return new Supply(most, usual / TICKS_PER_MINUTE, Math.max(usual, inRain) / TICKS_PER_MINUTE);
    }
}
