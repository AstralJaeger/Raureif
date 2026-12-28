package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.jetbrains.annotations.Nullable;

/**
 * Where the server lets rain fall as snow by temperature, and what that means for a client. Only used on the client
 * thread.
 *
 * <p>Must not use client classes, because the server loads this class too.
 */
final class ClientSnow {
    @Nullable
    private static ResourceKey<Level> dimension;

    private ClientSnow() {}

    static void accept(SnowPayload payload) {
        dimension = payload.byTemperature() ? payload.dimension() : null;
    }

    static boolean isByTemperature(Level level) {
        return level.dimension() == dimension;
    }

    static void clear() {
        dimension = null;
    }

    /** What to draw and play. Close to the limit, rain and snow mix. */
    static Precipitation onScreen(ClimateApi climate, Level level, BlockPos pos, Precipitation vanilla) {
        return rainOrSnow(climate, level, pos, vanilla, SnowRule.shift(pos.getX(), pos.getZ()));
    }

    /**
     * What counts for the rules of the game that a client works out itself, such as a trident with Riptide. It does not
     * mix, so that it only differs from the server while the temperature is being eased, or within 0.25 degrees of the limit.
     *
     * @param shown the answer of the biome, which may be the one for the screen
     */
    static Precipitation inRules(ClimateApi climate, Level level, BlockPos pos, Precipitation shown) {
        return rainOrSnow(climate, level, pos, shown, 0f);
    }

    private static Precipitation rainOrSnow(
            ClimateApi climate, Level level, BlockPos pos, Precipitation otherwise, float shift) {
        if (otherwise == Precipitation.NONE || !isByTemperature(level)) {
            return otherwise;
        }
        float temperature = climate.clientTemperature(level, pos);
        if (Float.isNaN(temperature)) {
            return otherwise;
        }
        return SnowRule.isSnow(temperature + shift) ? Precipitation.SNOW : Precipitation.RAIN;
    }
}
