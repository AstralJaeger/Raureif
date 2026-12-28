package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.EasedValue;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * The temperature the server last sent to this client. Only used on the client thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientClimate {
    /** Nine seconds, so that nightfall or a cold spell does not change everything at once. */
    static final int EASING_TICKS = 180;

    private static final EasedValue OFFSET = new EasedValue(EASING_TICKS);

    /** Null until something has arrived. */
    @Nullable
    private static ResourceKey<Level> dimension;

    private static boolean altitudeCooling;

    private ClientClimate() {}

    static void accept(TemperaturePayload payload) {
        if (payload.dimension() == dimension) {
            OFFSET.moveTo(payload.offset());
        } else {
            dimension = payload.dimension();
            OFFSET.jumpTo(payload.offset());
        }
        altitudeCooling = payload.altitudeCooling();
    }

    static void tick() {
        OFFSET.tick();
    }

    static void clear() {
        dimension = null;
    }

    /** Degrees Celsius, or NaN if nothing is known about this dimension. */
    static float temperature(Level level, BlockPos pos) {
        if (level.dimension() != dimension) {
            return Float.NaN;
        }
        return LocalClimate.temperature(
                BiomeClimate.yearlyAverage(level.getBiome(pos)), OFFSET.value(), false, pos.getY(), altitudeCooling);
    }
}
