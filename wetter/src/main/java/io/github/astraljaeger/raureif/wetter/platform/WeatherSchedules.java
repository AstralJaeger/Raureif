package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Keeps the plan of weather events and rain in each dimension up to date, and lets it rain in the game. Hail, frosts,
 * heatwaves and blizzards have no effect yet.
 */
final class WeatherSchedules {
    static final WeatherSchedules INSTANCE = new WeatherSchedules(ClimateApi.get());

    private static final Predicate<WeatherEvent> SWITCHED_ON = type -> WetterConfig.maximum(type) > 0;
    private static final Predicate<WeatherEvent> SWITCHED_ON_WITHOUT_OWN_SKY =
            type -> type != WeatherEvent.THUNDERSTORM && SWITCHED_ON.test(type);

    private final ClimateApi climate;

    WeatherSchedules(ClimateApi climate) {
        this.climate = climate;
    }

    /** Must run after Kern has moved the calendar. */
    void onServerTick(ServerTickEvent.Post event) {
        if (climate.isActive()) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                tick(level);
            }
        }
    }

    void tick(ServerLevel level) {
        Optional<SeasonSchedule> schedule = current(level);
        if (schedule.isEmpty() || !hasOwnSky(level)) {
            return;
        }
        WeatherData data = data(level);
        VanillaSky sky = data.vanillaSky();
        ServerLevelData game = (ServerLevelData) level.getLevelData();
        if (!WetterConfig.RAIN.getAsBoolean()) {
            sky.release();
        } else if (!level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
            sky.pause(game);
        } else if (sky.follow(game, schedule.get(), climate.calendarTime(level))) {
            data.setDirty();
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
        boolean ownSky = hasOwnSky(level);
        // Also after a command, a new season length, or a file that was damaged.
        if (schedule == null || !schedule.covers(time, date.seasonLength())) {
            schedule = SeasonPlanner.plan(
                    level.getSeed(),
                    dimension(level),
                    time / (date.seasonLength() * SeasonSchedule.TICKS_PER_DAY),
                    date.seasonLength(),
                    WetterConfig.warningTicks(),
                    ownSky ? WetterConfig::maximum : WeatherSchedules::maximumWithoutOwnSky);
            schedule = addRain(level, schedule);
            data.setSchedule(schedule);
        } else if (data.isRainMissing()) {
            schedule = addRain(level, schedule);
            data.setSchedule(schedule);
        }
        if (schedule.update(time, ownSky ? SWITCHED_ON : SWITCHED_ON_WITHOUT_OWN_SKY)) {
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

    private static SeasonSchedule addRain(ServerLevel level, SeasonSchedule schedule) {
        return hasOwnSky(level)
                ? schedule.withRain(RainPlanner.plan(level.getSeed(), dimension(level), schedule))
                : schedule.withRain(List.of());
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static int maximumWithoutOwnSky(WeatherEvent type) {
        return SWITCHED_ON_WITHOUT_OWN_SKY.test(type) ? WetterConfig.maximum(type) : 0;
    }

    /**
     * Whether rain and thunder can be set for this dimension alone. Usually only in the Overworld, because the game shows
     * its rain in all other dimensions and ignores what is set there.
     */
    static boolean hasOwnSky(ServerLevel level) {
        return level.getLevelData() instanceof ServerLevelData data && !(data instanceof DerivedLevelData);
    }

    /** The game itself has rain in the same dimensions. */
    private boolean hasWeather(ServerLevel level) {
        return climate.hasSeasons(level)
                && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling();
    }
}
