package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * A late or early frost as a condition of Kern. The temperature does almost everything: crops stop, bees fly home and
 * still water can freeze.
 */
record Frost(WeatherEvent type) implements ClimateCondition {
    static final ResourceLocation LATE = id(WeatherEvent.LATE_FROST);
    static final ResourceLocation EARLY = id(WeatherEvent.EARLY_FROST);

    static void register(ClimateApi climate) {
        climate.registerCondition(LATE, new Frost(WeatherEvent.LATE_FROST));
        climate.registerCondition(EARLY, new Frost(WeatherEvent.EARLY_FROST));
    }

    private static ResourceLocation id(WeatherEvent type) {
        return ResourceLocation.fromNamespaceAndPath(WetterMod.ID, type.id());
    }

    @Override
    public boolean isActive(ServerLevel level) {
        return WeatherSchedules.INSTANCE.isRunning(level, type);
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return WeatherEvent.FROST;
    }

    /**
     * Whether a roof protects crops from the cold, and not only from the heat. During a frost it does not, only together
     * with a heat source.
     */
    static boolean roofKeepsOutCold(ClimateApi climate, ServerLevel level) {
        Set<ResourceLocation> conditions = climate.conditions(level);
        return !conditions.contains(LATE) && !conditions.contains(EARLY);
    }
}
