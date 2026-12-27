package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SeasonPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Keeps the plan of weather events in each dimension up to date. The events have no effect yet. */
final class WeatherSchedules {
    static final WeatherSchedules INSTANCE = new WeatherSchedules(ClimateApi.get());

    private static final Predicate<WeatherEvent> SWITCHED_ON = type -> WetterConfig.maximum(type) > 0;

    private final ClimateApi climate;

    WeatherSchedules(ClimateApi climate) {
        this.climate = climate;
    }

    /** Must run after Kern has moved the calendar. */
    void onServerTick(ServerTickEvent.Post event) {
        if (climate.isActive()) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                current(level);
            }
        }
    }

    /** The plan of the current season, or empty in a dimension without weather or while Raureif is switched off. */
    Optional<SeasonSchedule> current(ServerLevel level) {
        if (!climate.isActive() || !hasWeather(level)) {
            return Optional.empty();
        }
        SeasonInfo date = climate.season(level);
        long time = climate.calendarTime(level);
        WeatherData data = data(level);
        SeasonSchedule schedule = data.schedule();
        // Also after a command, a new season length, or a file that was damaged.
        if (schedule == null || !schedule.covers(time, date.seasonLength())) {
            schedule = SeasonPlanner.plan(
                    level.getSeed(),
                    level.dimension().location().toString(),
                    time / (date.seasonLength() * SeasonSchedule.TICKS_PER_DAY),
                    date.seasonLength(),
                    WetterConfig.warningTicks(),
                    WetterConfig::maximum);
            data.setSchedule(schedule);
        }
        if (schedule.update(time, SWITCHED_ON)) {
            data.setDirty();
        }
        return Optional.of(schedule);
    }

    /** Starts an event at once. See {@link SeasonSchedule#start}. */
    int start(ServerLevel level, SeasonSchedule schedule, WeatherEvent type) {
        int removed = schedule.start(type, climate.calendarTime(level));
        data(level).setDirty();
        return removed;
    }

    /** Ends the active event or cancels the announced one. */
    Optional<PlannedEvent> stop(ServerLevel level, SeasonSchedule schedule) {
        Optional<PlannedEvent> stopped = schedule.stop(climate.calendarTime(level));
        if (stopped.isPresent()) {
            data(level).setDirty();
        }
        return stopped;
    }

    private static WeatherData data(ServerLevel level) {
        return WeatherData.of(level.getDataStorage());
    }

    /** The game itself has rain in the same dimensions. */
    private boolean hasWeather(ServerLevel level) {
        return climate.hasSeasons(level)
                && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling();
    }
}
