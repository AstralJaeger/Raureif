package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Loaded by {@link WeatherApi#get()} through the service file. */
public final class WeatherApiImpl implements WeatherApi {
    @Override
    @Nullable
    public WeatherEventInfo currentEvent(ServerLevel level) {
        return info(WeatherSchedules.INSTANCE.visibleEvent(level));
    }

    @Override
    @Nullable
    public WeatherEventInfo nextEvent(ServerLevel level) {
        return info(WeatherSchedules.INSTANCE.nextEvent(level));
    }

    @Nullable
    static WeatherEventInfo info(@Nullable PlannedEvent event) {
        return event == null
                ? null
                : new WeatherEventInfo(
                        WeatherEventType.valueOf(event.type().name()), event.warning(), event.start(), event.end());
    }
}
