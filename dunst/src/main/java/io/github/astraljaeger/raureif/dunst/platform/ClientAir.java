package io.github.astraljaeger.raureif.dunst.platform;


import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * What the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientAir {
    @Nullable
    private static AirPayload air;

    @Nullable
    private static RainWarning warning;

    private ClientAir() {}

    static void accept(AirPayload payload) {
        air = payload;
    }

    static void accept(RainWarning payload) {
        warning = payload;
    }

    /** The air in this dimension, or null if it is clear, or if the server has not said anything about it yet. */
    @Nullable
    static AirPayload air(ResourceKey<Level> dimension) {
        return air != null && air.dimension() == dimension ? air : null;
    }

    /** The message that nobody has shown yet, or null. */
    @Nullable
    static RainWarning takeWarning() {
        RainWarning next = warning;
        warning = null;
        return next;
    }

    static void clear() {
        air = null;
        warning = null;
    }
}
