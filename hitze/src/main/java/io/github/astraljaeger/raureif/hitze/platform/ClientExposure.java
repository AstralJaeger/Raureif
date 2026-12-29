package io.github.astraljaeger.raureif.hitze.platform;

/**
 * The exposure that the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientExposure {
    /** Points per tick. A step of 5 takes a quarter of a second, and a cure at once 5 seconds at most. */
    private static final float EASING = 1f;

    private static ExposurePayload current = ExposurePayload.NONE;
    private static float eased;

    private ClientExposure() {}

    static void accept(ExposurePayload payload) {
        current = payload;
    }

    static ExposurePayload current() {
        return current;
    }

    /** Called once per tick while the game is not paused. */
    static void tick() {
        eased += Math.clamp(current.value() - eased, -EASING, EASING);
    }

    /** Follows {@link #current} without jumps, for what is drawn. */
    static float eased() {
        return eased;
    }

    static void clear() {
        current = ExposurePayload.NONE;
        eased = 0;
    }
}
