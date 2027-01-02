package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What Kern can tell a weather station about the plan of Wetter. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class ForecastGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "weather_forecast";
    private static final long DAY = EventSession.DAY;

    private ForecastGameTests() {}

    private static List<Forecast> ask(EventSession session, long ahead) {
        return ClimateApi.get().forecast(session.level, session.at(8, 0, 8), session.time() + ahead);
    }

    private static List<String> names(List<Forecast> forecasts) {
        return forecasts.stream().map(each -> each.id().getPath()).toList();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itShowsWhatIsToCome(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            helper.assertTrue(ClimateApi.get().hasForecast(), "Wetter knows the weather");
            PlannedEvent frost = session.event(WeatherEvent.LATE_FROST, 1_000, 2_000);
            PlannedEvent storm = session.event(WeatherEvent.THUNDERSTORM, DAY, 3_000);
            session.install(frost, storm);
            helper.assertValueEqual(ask(session, 999), List.of(), "before any warning");
            Forecast first = ask(session, 1_000).getFirst();
            helper.assertValueEqual(first.warning(), frost.warning(), "warning");
            helper.assertValueEqual(first.start(), frost.start(), "start");
            helper.assertValueEqual(first.end(), frost.end(), "end");
            helper.assertTrue(first.kind() == Forecast.Kind.COLD && first.isHarmful() && first.reachesHere(), "a frost: " + first);
            Forecast second = ask(session, DAY).get(1);
            helper.assertTrue(second.kind() == Forecast.Kind.STORM && !second.isHarmful() && second.reachesHere(), "a thunderstorm: " + second);
            session.step(1_000 + EventSession.WARNING);
            helper.assertValueEqual(names(ask(session, 0)), List.of("late_frost"), "while it runs");
            session.step(2_000);
            helper.assertValueEqual(ask(session, 0), List.of(), "when it is over");
            session.run("raureif event start hail");
            helper.assertValueEqual(names(ask(session, 0)), List.of("hail"), "what an operator has started");
            session.run("raureif event stop");
            helper.assertValueEqual(ask(session, 0), List.of(), "what an operator has ended");
        }
        helper.succeed();
    }

    /** Nobody may be warned of something that cannot come. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatTheSkyIsKeptFromIsLeftOut(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.install(
                    session.event(WeatherEvent.BLIZZARD, 5_000, 2_000),
                    session.event(WeatherEvent.LATE_FROST, 2 * DAY, 2_000),
                    session.event(WeatherEvent.THUNDERSTORM, 4 * DAY, 2_000));
            List<String> all = List.of("blizzard", "late_frost", "thunderstorm");
            helper.assertValueEqual(names(ask(session, 5 * DAY)), all, "usually");
            session.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, session.server);
            helper.assertValueEqual(names(ask(session, 5 * DAY)), List.of("late_frost"), "without doWeatherCycle");
            session.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, session.server);
            session.run("weather clear 20000t");
            session.step(2);
            helper.assertValueEqual(names(ask(session, 5 * DAY)), List.of("late_frost", "thunderstorm"), "while a command keeps it clear");
            session.run("weather clear 3000t");
            session.step(2);
            helper.assertValueEqual(names(ask(session, 5 * DAY)), all, "if it is over before the blizzard");
            session.override(WetterConfig.RAIN, false);
            helper.assertValueEqual(names(ask(session, 5 * DAY)), List.of("late_frost"), "without the rain of Wetter");
        }
        helper.succeed();
    }

    private static List<WeatherEvent> reaching(EventSession session, ResourceKey<Biome> biome, String season) {
        List<WeatherEvent> reaching = new ArrayList<>();
        session.setBiome(biome);
        session.setDate(season, 18);
        for (WeatherEvent type : WeatherEvent.values()) {
            session.install(session.event(type, 100, 1_000));
            if (ask(session, 100).getFirst().reachesHere()) {
                reaching.add(type);
            }
        }
        return reaching;
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itKnowsWhatReachesAPlace(GameTestHelper helper) {
        List<WeatherEvent> everywhere = List.of(WeatherEvent.LATE_FROST, WeatherEvent.EARLY_FROST, WeatherEvent.HEATWAVE);
        try (EventSession session = new EventSession(helper)) {
            helper.assertValueEqual(reaching(session, Biomes.DESERT, "spring"), everywhere, "in a desert");
            helper.assertValueEqual(reaching(session, Biomes.PLAINS, "spring"), List.of(WeatherEvent.values()), "in plains");
            helper.assertFalse(reaching(session, Biomes.PLAINS, "winter").contains(WeatherEvent.HAIL), "hail in snow");
            helper.assertFalse(reaching(session, Biomes.FROZEN_PEAKS, "spring").contains(WeatherEvent.HAIL), "hail on frozen peaks");
        }
        helper.succeed();
    }

    /** What the station says about the next season must be what that season then brings. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itLooksIntoTheNextSeason(GameTestHelper helper) {
        for (int length : new int[] {3, 12, 36}) {
            try (EventSession session = new EventSession(helper)) {
                session.override(KernCalendar.setting("calendar.seasonLengthDays"), length);
                for (String[] seasons : new String[][] {{"spring", "summer"}, {"summer", "fall"}, {"fall", "winter"}}) {
                    session.setDate(seasons[0], length);
                    List<Forecast> early = ask(session, (length + 1) * DAY).stream()
                            .filter(each -> each.warning() >= session.time() + DAY)
                            .toList();
                    session.step(1);
                    long end = session.time() - 1 + DAY;
                    session.setDate(seasons[1], 1);
                    helper.assertValueEqual(session.time(), end, "the next season begins right after this one");
                    helper.assertValueEqual(ask(session, length * DAY), early, seasons[1] + " of " + length + " days");
                    helper.assertTrue(length < 36 || !early.isEmpty(), "the test needs events in " + seasons[1]);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dimensionsWithoutWeatherHaveNone(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                ServerLevel level = session.server.getLevel(dimension);
                helper.assertTrue(
                        ClimateApi.get().forecast(level, session.at(8, 0, 8), Long.MAX_VALUE) == null, "in " + dimension.location());
            }
        }
        helper.succeed();
    }
}
