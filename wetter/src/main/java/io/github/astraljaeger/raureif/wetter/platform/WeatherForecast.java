package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.kern.api.ForecastSource;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.jetbrains.annotations.Nullable;

/** Tells Kern which events are planned, for mods that let players earn a forecast. */
record WeatherForecast(ClimateApi climate) implements ForecastSource {
    @Override
    @Nullable
    public List<Forecast> upcoming(ServerLevel level, BlockPos pos, long until) {
        List<PlannedEvent> events = WeatherSchedules.INSTANCE.upcoming(level, until);
        return events == null ? null : events.stream().map(event -> forecast(level, pos, event)).toList();
    }

    private Forecast forecast(ServerLevel level, BlockPos pos, PlannedEvent event) {
        WeatherEvent type = event.type();
        return new Forecast(
                ResourceLocation.fromNamespaceAndPath(WetterMod.ID, type.id()),
                EventTexts.name(type),
                kind(type),
                reaches(level, pos, event),
                type.isHarmful(),
                event.warning(),
                event.start(),
                event.end());
    }

    private static Forecast.Kind kind(WeatherEvent type) {
        return switch (type) {
            case LATE_FROST, EARLY_FROST, BLIZZARD -> Forecast.Kind.COLD;
            case HEATWAVE -> Forecast.Kind.HEAT;
            case HAIL, THUNDERSTORM -> Forecast.Kind.STORM;
        };
    }

    /** As far as the biome and the season tell. Nobody knows whether it will be a cold night. */
    private boolean reaches(ServerLevel level, BlockPos pos, PlannedEvent event) {
        return switch (event.type()) {
            case LATE_FROST, EARLY_FROST, HEATWAVE -> true;
            case BLIZZARD, THUNDERSTORM -> Blizzard.reaches(level, pos);
            case HAIL -> Blizzard.reaches(level, pos) && isRainy(level, pos, event.start());
        };
    }

    /** Hail is the ice in rain. Where it snows, there is none. */
    private boolean isRainy(ServerLevel level, BlockPos pos, long time) {
        return Snowfall.INSTANCE.isByTemperature(level)
                ? !SnowRule.isSnow(climate.usualDayTemperature(level, pos, time))
                : level.getBiome(pos).value().getPrecipitationAt(pos) == Precipitation.RAIN;
    }
}
