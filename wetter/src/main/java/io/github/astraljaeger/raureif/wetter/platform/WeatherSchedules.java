package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartResult;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.PastWeather;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.PlannedWeather;
import io.github.astraljaeger.raureif.wetter.domain.RainPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps the plan of weather events and rain in each dimension up to date, lets it rain, snow and hail in the game, and tells
 * players and other mods which event is coming.
 */
final class WeatherSchedules {
    static final WeatherSchedules INSTANCE = new WeatherSchedules(ClimateApi.get());

    private static final Predicate<WeatherEvent> SWITCHED_ON = type -> WetterConfig.maximum(type) > 0;
    private static final Predicate<WeatherEvent> SWITCHED_ON_WITHOUT_OWN_SKY =
            type -> !type.needsSky() && SWITCHED_ON.test(type);

    /** Ticks that an event must last after a warning. Less would be a warning of nothing. */
    private static final int LEAST_AFTER_WARNING = 1_200;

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
            EventSync.INSTANCE.tick(event.getServer().getPlayerList().getPlayers(), this::notice);
            WeatherEventTrigger.INSTANCE.onServerTick(event.getServer());
        }
    }

    void tick(ServerLevel level) {
        SeasonSchedule schedule = current(level).orElse(null);
        if (schedule == null) {
            return;
        }
        long time = climate.calendarTime(level);
        if (hasOwnSky(level)) {
            bringToTheSky(level, schedule, time);
            if (callOffBlizzard(level, schedule, time)) {
                data(level).setDirty();
            }
        }
        // After the sky, because a thunderstorm or a blizzard only counts if it is there.
        tellOtherMods(level, schedule, time);
        HailStorm.INSTANCE.tick(
                level,
                schedule.current(time)
                        .filter(event -> event.type() == WeatherEvent.HAIL
                                && event.phase(time) == PlannedEvent.Phase.ACTIVE)
                        .orElse(null),
                time);
    }

    private static void bringToTheSky(ServerLevel level, SeasonSchedule schedule, long time) {
        WeatherData data = data(level);
        VanillaSky sky = data.vanillaSky();
        ServerLevelData game = (ServerLevelData) level.getLevelData();
        if (!WetterConfig.RAIN.getAsBoolean()) {
            sky.release();
        } else if (!level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
            sky.pause(game);
        } else if (sky.follow(game, schedule, time)) {
            data.setDirty();
        }
    }

    /**
     * A blizzard that is not in the sky for a moment, or that nobody can be warned of, is over for good. If it came back,
     * the cold would hit players who believe that they are safe.
     */
    private static boolean callOffBlizzard(ServerLevel level, SeasonSchedule schedule, long time) {
        PlannedEvent event = schedule.current(time).orElse(null);
        return event != null
                && event.type() == WeatherEvent.BLIZZARD
                && !isInTheSky(level, event, time)
                && schedule.stop(time).isPresent();
    }

    private static void tellOtherMods(ServerLevel level, SeasonSchedule schedule, long time) {
        WeatherData data = data(level);
        PlannedEvent event = visible(level, schedule, time);
        EventReport.Result result = data.report().update(level, event, time);
        if (result == EventReport.Result.CANCELLED && schedule.current(time).filter(event::equals).isPresent()) {
            schedule.stop(time);
        }
        if (result != EventReport.Result.SAME) {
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
        long calendarStart = climate.calendarStart(level);
        WeatherData data = data(level);
        SeasonSchedule schedule = data.schedule();
        boolean ownSky = hasOwnSky(level);
        // Also after a command, a new season length, or a file that was damaged.
        if (schedule == null
                || !schedule.covers(time, date.seasonLength())
                || data.calendarStart() != calendarStart) {
            schedule = addRain(
                    level,
                    plan(level, time / (date.seasonLength() * SeasonSchedule.TICKS_PER_DAY), date.seasonLength()));
            data.setSchedule(schedule);
            data.setCalendarStart(calendarStart);
        } else if (data.isRainMissing()) {
            schedule = addRain(level, schedule);
            data.setSchedule(schedule);
        }
        if (schedule.update(time, ownSky ? SWITCHED_ON : SWITCHED_ON_WITHOUT_OWN_SKY)) {
            data.setDirty();
        }
        return Optional.of(schedule);
    }

    /** The events of any season, with the settings of now. */
    private SeasonSchedule plan(ServerLevel level, long seasonIndex, int seasonLength) {
        return SeasonPlanner.plan(
                level.getSeed(),
                dimension(level),
                seasonIndex,
                seasonLength,
                climate.calendarStart(level),
                WetterConfig.warningTicks(),
                hasOwnSky(level) ? WetterConfig::maximum : WeatherSchedules::maximumWithoutOwnSky);
    }

    /**
     * Everything that is running, announced, or announced until a time. Also of the next season, which has no plan of its own yet. It
     * will be this one, unless somebody changes a setting.
     *
     * @return in the order of their start, or null in a dimension without weather
     */
    @Nullable
    List<PlannedEvent> upcoming(ServerLevel level, long until) {
        SeasonSchedule schedule = current(level).orElse(null);
        if (schedule == null) {
            return null;
        }
        long time = climate.calendarTime(level);
        List<PlannedEvent> upcoming = new ArrayList<>();
        addUpcoming(upcoming, level, schedule, time, until);
        if (until >= schedule.end()) {
            addUpcoming(
                    upcoming, level, plan(level, schedule.seasonIndex() + 1, schedule.seasonLength()), time, until);
        }
        return upcoming;
    }

    private static void addUpcoming(
            List<PlannedEvent> upcoming, ServerLevel level, SeasonSchedule schedule, long time, long until) {
        for (PlannedEvent event : schedule.events()) {
            PlannedEvent.Phase phase = event.phase(time);
            if (phase != PlannedEvent.Phase.OVER
                    && phase != PlannedEvent.Phase.SKIPPED
                    && event.warning() <= until
                    && isInTheSky(level, event, time)) {
                upcoming.add(event);
            }
        }
    }

    /** What players in a dimension are told about, or null. */
    @Nullable
    EventNotice notice(ServerLevel level) {
        PlannedEvent event = shownEvent(level);
        if (event == null) {
            return null;
        }
        // Both clocks run and stop together while a player is online. If one of them jumps, this is a new notice.
        long difference = level.getGameTime() - climate.calendarTime(level);
        return new EventNotice(event.type(), event.start() + difference, event.end() + difference);
    }

    /** The event that players in a dimension can see, announced or running, or null. */
    @Nullable
    PlannedEvent shownEvent(ServerLevel level) {
        PlannedEvent own = visibleEvent(level);
        if (own != null || hasOwnSky(level) || !climate.isActive() || !hasWeather(level)) {
            return own;
        }
        // Players here also see the thunderstorms of the Overworld.
        PlannedEvent overworld = visibleEvent(level.getServer().overworld());
        return overworld != null && overworld.type() == WeatherEvent.THUNDERSTORM ? overworld : null;
    }

    /** The event of this dimension that is announced or running and that players can notice, or null. */
    @Nullable
    PlannedEvent visibleEvent(ServerLevel level) {
        SeasonSchedule schedule = current(level).orElse(null);
        return schedule == null ? null : visible(level, schedule, climate.calendarTime(level));
    }

    @Nullable
    private static PlannedEvent visible(ServerLevel level, SeasonSchedule schedule, long time) {
        PlannedEvent event = schedule.current(time).orElse(null);
        return event == null || !isInTheSky(level, event, time) ? null : event;
    }

    /** The next event of this season that is not announced yet, or null. */
    @Nullable
    PlannedEvent nextEvent(ServerLevel level) {
        return current(level)
                .flatMap(schedule -> schedule.next(climate.calendarTime(level)))
                .orElse(null);
    }

    /** Whether an event is running now, and not only announced or kept away. */
    boolean isRunning(ServerLevel level, WeatherEvent type) {
        long time = climate.calendarTime(level);
        return current(level)
                .flatMap(schedule -> schedule.current(time))
                .filter(event -> event.type() == type
                        && event.phase(time) == PlannedEvent.Phase.ACTIVE
                        && isInTheSky(level, event, time))
                .isPresent();
    }

    /**
     * Whether an event takes place, if it needs the sky for that. The game rule, a command or another
     * mod can keep a thunderstorm or a blizzard away.
     */
    private static boolean isInTheSky(ServerLevel level, PlannedEvent event, long time) {
        if (!event.type().needsSky()) {
            return true;
        }
        boolean changes = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        if (event.phase(time) != PlannedEvent.Phase.ACTIVE) {
            // A thunderstorm can still begin later, but a blizzard only at the time that players have been told.
            long latest = event.type() == WeatherEvent.THUNDERSTORM ? event.end() : event.start();
            return changes
                    && !data(level)
                            .vanillaSky()
                            .keepsAway(event.type(), (ServerLevelData) level.getLevelData(), latest - time);
        }
        if (event.type() == WeatherEvent.THUNDERSTORM) {
            return level.getLevelData().isRaining() && level.getLevelData().isThundering();
        }
        // Without the game rule, nobody has been warned of a blizzard, even if it happens to rain.
        return changes && level.getLevelData().isRaining();
    }

    /**
     * What a start has done.
     *
     * @param removed planned events that would have been too close
     */
    record Start(WeatherStartResult result, int removed) {}

    /**
     * Starts an event, for commands and other mods by the same rules. See {@link SeasonSchedule#start}.
     *
     * @param warn whether players are warned first
     */
    Start start(ServerLevel level, WeatherEvent type, boolean warn) {
        SeasonSchedule schedule = current(level).orElse(null);
        int warning = warn ? WetterConfig.warningTicks() : 0;
        WeatherStartResult refusal = refusal(level, schedule, type, warning);
        if (refusal != null) {
            return new Start(refusal, 0);
        }
        long time = climate.calendarTime(level);
        WeatherData data = data(level);
        if (!data.report().accepts(level, schedule.manual(type, time, warning))) {
            return new Start(WeatherStartResult.CANCELLED, 0);
        }
        data.setDirty();
        return new Start(WeatherStartResult.STARTED, schedule.start(type, time, warning));
    }

    /** Why an event cannot be started, or null. */
    @Nullable
    private WeatherStartResult refusal(
            ServerLevel level, @Nullable SeasonSchedule schedule, WeatherEvent type, int warning) {
        if (schedule == null) {
            return WeatherStartResult.NO_WEATHER;
        }
        if (WetterConfig.maximum(type) == 0) {
            return WeatherStartResult.SWITCHED_OFF;
        }
        if (type.needsSky() && !hasOwnSky(level)) {
            return WeatherStartResult.NO_OWN_SKY;
        }
        if (type == WeatherEvent.BLIZZARD && isSkyHeld(level)) {
            // It would be called off at once, but the events that it replaces would be gone.
            return WeatherStartResult.SKY_HELD;
        }
        if (warning > 0 && climate.calendarTime(level) + warning + LEAST_AFTER_WARNING > schedule.end()) {
            return WeatherStartResult.SEASON_ENDS;
        }
        return data(level).report().isBusy() ? WeatherStartResult.BUSY : null;
    }

    /** Ends the active event or cancels the announced one. */
    Optional<PlannedEvent> stop(ServerLevel level) {
        Optional<PlannedEvent> stopped =
                current(level).flatMap(schedule -> schedule.stop(climate.calendarTime(level)));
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

    /** The weather as it would be planned for any time, for when nobody has written it down. */
    PastWeather planned(ServerLevel level, int seasonLength) {
        // Without an own sky, the game shows the rain of the Overworld.
        ServerLevel sky = hasOwnSky(level) ? level : level.getServer().overworld();
        PastWeather planned = new PlannedWeather(
                sky.getSeed(),
                dimension(sky),
                seasonLength,
                climate.calendarStart(sky),
                WetterConfig.warningTicks(),
                WetterConfig::maximum);
        if (hasWeather(level) && sky != level) {
            // The snow of its blizzards arrives here as usual snowfall.
            return (from, to, visitor) -> planned.visit(
                    from,
                    to,
                    (start, end, night, falling) -> visitor.accept(
                            start, end, night, falling == Falling.HEAVY ? Falling.USUAL : falling));
        }
        return hasWeather(level)
                ? planned
                : (from, to, visitor) -> planned.visit(
                        from, to, (start, end, night, falling) -> visitor.accept(start, end, night, Falling.NOTHING));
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

    /** Whether a command, another mod or the game rule keeps the sky clear now, so that no blizzard can begin. */
    static boolean isSkyHeld(ServerLevel level) {
        return !level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)
                || ((ServerLevelData) level.getLevelData()).getClearWeatherTime() > 1;
    }

    /** The game itself has rain in the same dimensions. */
    private boolean hasWeather(ServerLevel level) {
        return climate.hasSeasons(level)
                && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling();
    }
}
