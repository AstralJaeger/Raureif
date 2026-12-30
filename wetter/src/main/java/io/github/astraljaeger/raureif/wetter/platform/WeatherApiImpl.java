package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartResult;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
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

    @Override
    public WeatherStartResult start(ServerLevel level, WeatherEventType type, boolean warn) {
        return WeatherSchedules.INSTANCE.start(level, WeatherEvent.valueOf(type.name()), warn).result();
    }

    @Override
    @Nullable
    public WeatherEventInfo stop(ServerLevel level) {
        return info(WeatherSchedules.INSTANCE.stop(level).orElse(null));
    }

    @Nullable
    static WeatherEventInfo info(@Nullable PlannedEvent event) {
        return event == null
                ? null
                : new WeatherEventInfo(
                        WeatherEventType.valueOf(event.type().name()), event.warning(), event.start(), event.end());
    }
}
