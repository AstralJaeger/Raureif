package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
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
    /** Ticks in which the temperature of Kern follows a change on a client. */
    private static final int EASING_TICKS = 180;

    @Nullable
    private static ResourceKey<Level> dimension;

    /**
     * Degrees that a blizzard makes other places colder than the one of the player, 0 or less. Kern only knows the
     * temperature at the player, and in a desert that is without the cold. But there can be snow behind its border.
     */
    private static float coldElsewhere;

    private static float coldTarget;
    private static int ticksLeft;

    /** Null until the first tick in a world. */
    @Nullable
    private static ResourceKey<Level> easedIn;

    private ClientSnow() {}

    static void accept(SnowPayload payload) {
        dimension = payload.byTemperature() ? payload.dimension() : null;
    }

    static boolean isByTemperature(Level level) {
        return level.dimension() == dimension;
    }

    static void clear() {
        dimension = null;
        easedIn = null;
        coldElsewhere = 0f;
    }

    /**
     * Must be called once per tick. It changes in the same way as the temperature of Kern, so that both together stay the
     * same while the player walks across a border. In a new dimension, both jump.
     *
     * @param blizzard whether there is one now in the dimension of the player
     */
    static void tick(Level level, BlockPos player, boolean blizzard) {
        float target = blizzard && !level.getBiome(player).value().hasPrecipitation() ? WeatherEvent.COLD : 0f;
        if (level.dimension() != easedIn) {
            easedIn = level.dimension();
            coldElsewhere = target;
            ticksLeft = 0;
        } else if (target != coldTarget) {
            ticksLeft = EASING_TICKS;
        }
        coldTarget = target;
        if (ticksLeft > 0) {
            coldElsewhere += (target - coldElsewhere) / ticksLeft;
            ticksLeft--;
        }
    }

    /** See {@link #coldElsewhere}. */
    static float coldElsewhere() {
        return coldElsewhere;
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
        float temperature = climate.clientTemperature(level, pos) + coldElsewhere;
        if (Float.isNaN(temperature)) {
            return otherwise;
        }
        return SnowRule.isSnow(temperature + shift) ? Precipitation.SNOW : Precipitation.RAIN;
    }
}
