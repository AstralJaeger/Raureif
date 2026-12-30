package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.api.HailDamageCropEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherAnnouncedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEndedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartResult;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartedEvent;
import java.util.Locale;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Wetter for scripts. Only touched if it is installed. */
final class WetterEvents {
    private WetterEvents() {}

    static void register(Part part) {
        part.listen(WeatherAnnouncedEvent.class, event -> {
            if (RaureifEvents.WEATHER_ANNOUNCED.hasListeners()) {
                Answers.Weather weather = weather(event.getLevel(), event.getEvent());
                RaureifEvents.tell(
                                RaureifEvents.WEATHER_ANNOUNCED,
                                weather.getType(),
                                new KubeEvents.Weather(event.getLevel(), weather))
                        .applyCancel(event);
            }
        });
        part.listen(WeatherStartedEvent.class, event -> {
            if (RaureifEvents.WEATHER_STARTED.hasListeners()) {
                Answers.Weather weather = weather(event.getLevel(), event.getEvent());
                RaureifEvents.tell(
                        RaureifEvents.WEATHER_STARTED, weather.getType(), new KubeEvents.Weather(event.getLevel(), weather));
            }
        });
        part.listen(WeatherEndedEvent.class, event -> {
            if (RaureifEvents.WEATHER_ENDED.hasListeners()) {
                Answers.Weather weather = weather(event.getLevel(), event.getEvent());
                RaureifEvents.tell(
                        RaureifEvents.WEATHER_ENDED,
                        weather.getType(),
                        new KubeEvents.WeatherEnded(event.getLevel(), weather, event.hasStarted()));
            }
        });
        part.listen(HailDamageCropEvent.class, event -> {
            if (RaureifEvents.HAIL_DAMAGES_CROP.hasListeners()) {
                RaureifEvents.ask(
                        RaureifEvents.HAIL_DAMAGES_CROP,
                        new KubeEvents.BlockChange(event.getLevel(), event.getPos(), event.getState(), event.getNewState()),
                        event);
            }
        });
    }

    @Nullable
    private static Answers.Weather weather(ServerLevel level, @Nullable WeatherEventInfo info) {
        if (info == null) {
            return null;
        }
        long now = ClimateApi.get().calendarTime(level);
        return new Answers.Weather(KernEvents.text(info.type()), info.start() - now, info.end() - now);
    }

    @Nullable
    static Answers.Weather current(ServerLevel level) {
        return weather(level, WeatherApi.get().currentEvent(level));
    }

    @Nullable
    static Answers.Weather next(ServerLevel level) {
        return weather(level, WeatherApi.get().nextEvent(level));
    }

    /** @return why it was refused, or null if it has started */
    @Nullable
    static String start(ServerLevel level, String type, boolean warn) {
        WeatherStartResult result =
                WeatherApi.get().start(level, WeatherEventType.valueOf(type.toUpperCase(Locale.ROOT)), warn);
        return result == WeatherStartResult.STARTED ? null : KernEvents.text(result);
    }

    static boolean stop(ServerLevel level) {
        return WeatherApi.get().stop(level) != null;
    }
}
