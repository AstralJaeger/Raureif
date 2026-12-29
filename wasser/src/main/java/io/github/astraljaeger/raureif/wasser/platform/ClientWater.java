package io.github.astraljaeger.raureif.wasser.platform;

import org.jetbrains.annotations.Nullable;

/**
 * What the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientWater {
    private static boolean drought;

    @Nullable
    private static BucketHint hint;

    private ClientWater() {}

    static void accept(DroughtPayload payload) {
        drought = payload.active();
    }

    static void accept(BucketHint payload) {
        hint = payload;
    }

    static boolean isDrought() {
        return drought;
    }

    /** The message that nobody has shown yet, or null. */
    @Nullable
    static BucketHint takeHint() {
        BucketHint next = hint;
        hint = null;
        return next;
    }

    static void clear() {
        drought = false;
        hint = null;
    }
}
