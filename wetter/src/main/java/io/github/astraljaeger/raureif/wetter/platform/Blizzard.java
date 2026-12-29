package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * A blizzard as a condition of Kern. It is a danger for players, which only matters with Hitze. The game shows its snow,
 * and it only exists as long as that falls: nobody must freeze under a clear sky.
 */
final class Blizzard implements ClimateCondition {
    static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(WetterMod.ID, WeatherEvent.BLIZZARD.id());

    private Blizzard() {}

    static void register(ClimateApi climate) {
        climate.registerCondition(ID, new Blizzard());
    }

    @Override
    public boolean isActive(ServerLevel level) {
        return WeatherSchedules.INSTANCE.isRunning(level, WeatherEvent.BLIZZARD);
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return WeatherEvent.COLD;
    }

    @Override
    public boolean isDangerous() {
        return true;
    }

    /** Whether there is a blizzard, at the same moment as in the temperatures of Kern. */
    static boolean isRaging(ClimateApi climate, ServerLevel level) {
        return climate.conditions(level).contains(ID);
    }

    /** What falls in a dimension, wherever its sky is open and its biomes are not too dry. */
    static Falling falling(ClimateApi climate, ServerLevel level) {
        if (!level.isRaining()) {
            return Falling.NOTHING;
        }
        return isRaging(climate, level) ? Falling.HEAVY : Falling.USUAL;
    }
}
