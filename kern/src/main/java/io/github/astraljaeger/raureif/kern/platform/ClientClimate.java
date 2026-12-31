package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.EasedValue;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

/**
 * The temperature the server last sent to this client. Only used on the client thread, except for {@link #baseTemperature}.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientClimate {
    /** Nine seconds, so that nightfall or a cold spell does not change everything at once. */
    static final int EASING_TICKS = 180;

    private static final EasedValue OFFSET = new EasedValue(EASING_TICKS);

    /** Without what is only so at the position of the player. */
    private static final EasedValue EVERYWHERE = new EasedValue(EASING_TICKS);

    /** Null until something has arrived. */
    @Nullable
    private static volatile ResourceKey<Level> dimension;

    private static volatile boolean altitudeCooling;

    private ClientClimate() {}

    static void accept(TemperaturePayload payload) {
        if (payload.dimension() == dimension) {
            OFFSET.moveTo(payload.offset());
            EVERYWHERE.moveTo(payload.offset() - payload.local());
        } else {
            dimension = payload.dimension();
            OFFSET.jumpTo(payload.offset());
            EVERYWHERE.jumpTo(payload.offset() - payload.local());
        }
        altitudeCooling = payload.altitudeCooling();
    }

    static void tick() {
        OFFSET.tick();
        EVERYWHERE.tick();
    }

    static void clear() {
        dimension = null;
    }

    /** Degrees Celsius, or NaN if nothing is known about this dimension. */
    static float temperature(Level level, BlockPos pos) {
        return baseTemperature(level, level.getBiome(pos), pos.getY()) + OFFSET.value();
    }

    /** What season, night and conditions add, or NaN if nothing is known about this dimension. */
    static float generalOffset(Level level) {
        return level.dimension() == dimension ? EVERYWHERE.value() : Float.NaN;
    }

    /** The same as {@link #temperature} without what changes with time. For any thread of the client. */
    static float baseTemperature(Level level, Holder<Biome> biome, int y) {
        return level.dimension() != dimension
                ? Float.NaN
                : LocalClimate.temperature(BiomeClimate.yearlyAverage(biome), 0f, false, y, altitudeCooling);
    }
}
