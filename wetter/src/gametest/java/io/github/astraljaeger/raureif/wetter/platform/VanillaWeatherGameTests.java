package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainPlanner;
import io.github.astraljaeger.raureif.wetter.domain.RainSpell;
import io.github.astraljaeger.raureif.wetter.domain.SeasonPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Each test runs within one tick of the server, and undoes its changes through {@link Session}. It records every change
 * of the two weather flags, so a test also fails if they change back and forth in between.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class VanillaWeatherGameTests {
    private static final String TEMPLATE = "empty";
    private static final long DAY = 24_000;
    private static final int WARNING = 2_400;
    private static final int LONGEST_TIMER = 180_000;
    private static final String PREFIX = "commands.raureif_wetter.event.";

    private VanillaWeatherGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void rainFollowsThePlan(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            helper.assertTrue(WetterConfig.RAIN.getDefault(), "seasonal rain must be on by default");
            session.install(session.rain(10, 4_010));
            session.step(1);
            session.assertTimers(9, 10 * DAY - 1);
            session.step(9);
            helper.assertFalse(session.level.isRaining(), "the game fades the rain in");
            session.assertTimers(4_000, 10 * DAY - 10);
            session.step(100);
            helper.assertTrue(session.level.getRainLevel(1f) > 0.99f, "full rain after 5 seconds");
            helper.assertTrue(ClimateApi.get().conditions(session.level).contains(ClimateApi.RAIN), "rain in Kern");
            helper.assertFalse(session.level.isThundering(), "no thunder in rain");
            session.step(4_000);
            helper.assertTrue(session.level.getRainLevel(1f) < 0.01f, "no rain at the end");
            session.assertTimers(10 * DAY - 4_110, 10 * DAY - 4_110);
            session.assertFlips("10 rain", "4010 dry");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void stormsThunderAndOtherEventsAreDry(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            long now = session.time();
            session.install(
                    List.of(new PlannedEvent(
                            WeatherEvent.THUNDERSTORM, now + 10, now + 10 + WARNING, now + 10 + WARNING + 6_000, false)),
                    session.rain(20_000, 30_000));
            session.step(10);
            session.assertTimers(WARNING, WARNING);
            session.step(WARNING + 190);
            session.assertTimers(5_810, 5_810);
            helper.assertTrue(session.level.isThundering(), "thunder in the game");
            helper.assertTrue(
                    ClimateApi.get().conditions(session.level).contains(ClimateApi.THUNDER), "thunder in Kern");
            session.step(20_000);
            session.assertFlips("2410 thunder", "8410 dry", "20000 rain");

            // A command starts events while it rains. Each takes over the sky, and gives it back.
            for (WeatherEvent type : WeatherEvent.values()) {
                session.flips.clear();
                session.install(session.rain(0, 60_000));
                session.step(2);
                session.run(session.level, "raureif event start " + type.id());
                session.step(200);
                session.run(session.level, "raureif event stop");
                session.step(200);
                if (type == WeatherEvent.HAIL || type == WeatherEvent.BLIZZARD) {
                    session.assertFlips(); // they come with rain or snow of their own
                    continue;
                }
                boolean storm = type == WeatherEvent.THUNDERSTORM;
                session.assertFlips("3 " + (storm ? "thunder" : "dry"), "203 rain");
            }
        }
        helper.succeed();
    }

    /** The last or only tick of a change can be planned right next to each other after commands. */
    @GameTest(template = TEMPLATE)
    public static void shortChangesAreLeftOut(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.install(session.rain(10, 500), session.rain(503, 1_000), session.rain(2_000, 2_050));
            session.step(3_000);
            session.assertFlips("10 rain", "1000 dry");

            // Rain that ends 3 ticks after a frost, and a frost that ends 3 ticks before rain.
            session.flips.clear();
            session.install(session.rain(-10, 24_003));
            session.step(1);
            session.run(session.level, "raureif event start late_frost");
            session.step(25_000);
            session.assertFlips("1 rain", "2 dry");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void jumpsOfTheDate(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            // Seen from the start of day 3: days 4 and 5 start in rain, day 6 with 3 ticks of it, and day 7 is dry
            // until rain in 3 ticks.
            session.install(
                    session.rain(DAY - 100, DAY + 5_000),
                    session.rain(2 * DAY - 100, 2 * DAY + 5_000),
                    session.rain(3 * DAY - 5_000, 3 * DAY + 3),
                    session.rain(4 * DAY + 3, 4 * DAY + 5_000));
            session.step(5);
            session.setDate("spring", 4);
            session.step(5);
            session.setDate("spring", 5);
            session.step(5);
            session.setDate("spring", 7); // stays wet for the 3 dry ticks
            session.step(10);
            session.setDate("spring", 3);
            session.step(10);
            session.setDate("spring", 6); // stays dry for the 3 wet ticks
            session.step(10);
            session.setDate("winter", 1); // always starts with five dry minutes
            session.step(10);
            session.assertFlips("6 rain", "26 dry");
        }
        helper.succeed();
    }

    /** Weather from a command lasts as long as in the game itself, and then the plan goes on. */
    @GameTest(template = TEMPLATE)
    public static void weatherCommandLastsForItsOwnTime(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.assertWeatherCommand("dry plan, rain", "rain 600", 5, null, "5 rain", "604 dry");
            session.assertWeatherCommand("dry plan, thunder", "thunder 600", 5, null, "5 thunder", "604 dry");
            session.assertWeatherCommand("dry plan, clear", "clear 600", 5, null);

            session.setDate("spring", 3); // each case starts from there
            RainSpell rain = session.rain(10, 2_010);
            session.assertWeatherCommand("rain, clear", "clear 600", 100, rain, "10 rain", "100 dry", "700 rain", "2010 dry");
            session.assertWeatherCommand("rain, long clear", "clear 5000", 100, rain, "10 rain", "100 dry");
            session.assertWeatherCommand(
                    "rain, thunder", "thunder 600", 100, rain, "10 rain", "100 thunder", "699 rain", "2010 dry");
            session.assertWeatherCommand(
                    "rain, longer thunder", "thunder 5000", 100, rain, "10 rain", "100 thunder", "5099 dry");
            // The same as the plan wants, for a shorter, equal and longer time.
            session.assertWeatherCommand("rain, short rain", "rain 600", 100, rain, "10 rain", "2010 dry");
            session.assertWeatherCommand("rain, equal rain", "rain 1911", 100, rain, "10 rain", "2010 dry");
            session.assertWeatherCommand("rain, long rain", "rain 5000", 100, rain, "10 rain", "5099 dry");

            session.assertWeatherCommand("tick before, clear", "clear 600", 9, rain, "609 rain", "2010 dry");
            session.assertWeatherCommand("tick before, rain", "rain 600", 9, rain, "9 rain", "2010 dry");
            session.assertWeatherCommand(
                    "first tick, clear", "clear 600", 10, rain, "10 rain", "10 dry", "610 rain", "2010 dry");
            session.assertWeatherCommand("first tick, rain", "rain 5000", 10, rain, "10 rain", "5009 dry");
            session.assertWeatherCommand(
                    "first tick, thunder", "thunder 600", 10, rain, "10 rain", "10 thunder", "609 rain", "2010 dry");
            session.assertWeatherCommand("last tick, clear", "clear 600", 2_009, rain, "10 rain", "2009 dry");
            session.assertWeatherCommand("last tick, rain", "rain 600", 2_009, rain, "10 rain", "2608 dry");
            session.assertWeatherCommand("last tick, thunder", "thunder 600", 2_009, rain, "10 rain", "2009 thunder", "2608 dry");
            session.assertWeatherCommand("tick after, rain", "rain 600", 2_010, rain, "10 rain", "2010 dry", "2010 rain", "2609 dry");

            // Without a duration, the game rolls one.
            for (String weather : List.of("rain", "thunder", "clear")) {
                session.install();
                session.step(5);
                session.run(session.level, "weather " + weather);
                int time = Math.max(session.data.getRainTime(), session.data.getClearWeatherTime());
                session.step(50);
                helper.assertValueEqual(
                        Math.max(session.data.getRainTime(), session.data.getClearWeatherTime()),
                        time - 50,
                        "timer of " + weather);
                helper.assertValueEqual(session.data.isRaining(), !weather.equals("clear"), "rain after " + weather);
            }
        }
        helper.succeed();
    }

    /** The game itself clears the weather after sleeping. Only the current rain or storm is over then. */
    @GameTest(template = TEMPLATE)
    public static void sleepingEndsOnlyTheCurrentRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.install(session.rain(10, 2_010), session.rain(5_000, 6_000));
            session.step(100);
            WeatherData data = WeatherData.of(session.level.getDataStorage());
            data.setDirty(false);
            session.sleep();
            helper.assertTrue(data.isDirty(), "the shorter rain must be saved");
            data.setDirty(false);
            session.step(6_000);
            helper.assertFalse(data.isDirty(), "nothing else has changed");
            session.assertFlips("10 rain", "101 dry", "5000 rain", "6000 dry");

            session.flips.clear();
            session.install();
            session.run(session.level, "raureif event start thunderstorm");
            session.step(150);
            session.sleep();
            session.step(10_000);
            session.assertFlips("1 thunder", "151 dry");
            helper.assertValueEqual(
                    data.schedule().events().get(0).phase(session.time()), PlannedEvent.Phase.OVER, "storm in the plan");

            // Rain from a command, with planned rain below it.
            session.flips.clear();
            session.install(session.rain(10, 2_010));
            session.step(50);
            session.run(session.level, "weather thunder 1000");
            session.step(50);
            session.sleep();
            session.step(3_000);
            session.assertFlips("10 rain", "50 thunder", "101 dry");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void gameRuleKeepsTheWeather(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            GameRules.BooleanValue rule = session.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            session.install(session.rain(10, 1_000), session.rain(3_000, 4_000), session.rain(6_000, 9_000));
            session.step(100);
            rule.set(false, session.server);
            session.step(1_900);
            session.assertFlips("10 rain");
            rule.set(true, session.server);
            session.step(500);
            session.assertFlips("10 rain", "2001 dry");
            rule.set(false, session.server);
            session.step(1_000);
            rule.set(true, session.server);
            session.step(1);
            session.assertFlips("10 rain", "2001 dry", "3501 rain");
            // Weather from a command stays while the rule is off, and then for its own time.
            rule.set(false, session.server);
            session.run(session.level, "weather clear 600");
            session.step(3_000);
            rule.set(true, session.server);
            session.step(700);
            session.assertFlips("10 rain", "2001 dry", "3501 rain", "3501 dry", "7101 rain");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void frozenGameAndPausedCalendar(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.install(session.rain(10, 1_010));
            session.step(1_009);
            int timer = session.data.getRainTime();
            // Frozen: the game does not count down either.
            session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), true);
            for (int i = 0; i < 50; i++) {
                EventHooks.fireServerTickPost(() -> true, session.server);
                session.recordFlip();
            }
            helper.assertValueEqual(session.data.getRainTime(), timer, "timer while frozen");
            // Paused without players: only the calendar stands still, one tick before the end of the rain.
            session.step(500);
            session.assertFlips("10 rain");
            session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
            session.step(1);
            session.assertFlips("10 rain", "1510 dry");

            // A command must still work while the game is frozen.
            session.install(session.rain(0, 1_000));
            session.flips.clear();
            session.step(5);
            session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), true);
            EventHooks.fireServerTickPost(() -> true, session.server);
            session.run(session.level, "raureif event start late_frost");
            EventHooks.fireServerTickPost(() -> true, session.server);
            session.recordFlip();
            session.assertFlips("1 rain", "5 dry");
        }
        helper.succeed();
    }

    /** From the next tick on, the game has its own weather back, and nothing in it is unusual. */
    @GameTest(template = TEMPLATE)
    public static void switchedOffRainLeavesTheGameAlone(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.install(session.rain(10, 2_010), session.rain(5_000, 6_000));
            session.step(500);
            session.override(WetterConfig.RAIN, false);
            session.step(1_000);
            helper.assertValueEqual(session.data.getRainTime(), 511, "the game counts down alone");
            // Never written to again: the game rolls the time until the next rain, which the plan does not know.
            session.data.setRainTime(1);
            session.step(2);
            session.assertFlips("10 rain", "1501 dry");
            int next = session.data.getRainTime();
            helper.assertTrue(next >= 12_000 - 1 && next <= LONGEST_TIMER, "time until rain: " + next);
            session.step(5_000);
            session.assertFlips("10 rain", "1501 dry");

            // Switched on again. The rest of the planned rain falls at once.
            session.install(session.rain(-100, 1_000));
            session.override(WetterConfig.RAIN, true);
            session.flips.clear();
            session.step(1_100);
            session.assertFlips("2 rain", "1000 dry");

            // A thunderstorm needs the rain of Wetter.
            session.flips.clear();
            session.install();
            session.run(session.level, "raureif event start thunderstorm");
            session.step(10);
            session.override(WetterConfig.RAIN, false);
            session.step(1);
            helper.assertValueEqual(session.schedule().events(), List.of(), "storm after switching off");
            session.assertCommand(
                    "event start thunderstorm",
                    text("switched_off", Component.translatable("weather_event.raureif_wetter.thunderstorm")));
            int storm = session.data.getThunderTime();
            helper.assertTrue(storm > 0 && storm < 9_100, "the storm ends in the game by itself: " + storm);
            session.step(storm + 5);
            session.assertFlips("1 thunder", (11 + storm) + " dry");
        }
        helper.succeed();
    }

    /** The date and the plan are both different then, and nothing of the old plan may go on. */
    @GameTest(template = TEMPLATE)
    public static void newSeasonLengthReplacesThePlanAndTheWeather(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ModConfigSpec.ConfigValue<Integer> length = KernCalendar.setting("calendar.seasonLengthDays");
            session.override(length, 12);
            // Days 1 to 24 of the year are in spring or summer with all of these lengths, some of them in another season.
            for (int[] change : new int[][] {{12, 36}, {36, 12}, {12, 5}, {5, 1000}, {1000, 12}}) {
                for (boolean storm : new boolean[] {true, false}) {
                    length.set(change[0]);
                    session.setDate("spring", 5);
                    long now = session.time();
                    long season = now / (change[0] * DAY);
                    long end = (season + 1) * change[0] * DAY;
                    List<PlannedEvent> events = storm
                            ? List.of(new PlannedEvent(WeatherEvent.THUNDERSTORM, now, now, end, true))
                            : List.of();
                    WeatherData data = WeatherData.of(session.level.getDataStorage());
                    data.setSchedule(new SeasonSchedule(season, change[0], events, List.of(new RainSpell(now, end))));
                    session.step(200);
                    helper.assertTrue(session.data.isRaining(), "rain before");
                    helper.assertValueEqual(session.data.isThundering(), storm, "thunder before");
                    data.setDirty(false);

                    length.set(change[1]);
                    session.step(1);
                    String name = " after changing " + change[0] + " to " + change[1] + " days";
                    SeasonSchedule plan = session.schedule();
                    SeasonSchedule fresh = SeasonPlanner.plan(
                            session.level.getSeed(),
                            "minecraft:overworld",
                            session.time() / (change[1] * DAY),
                            change[1],
                            0,
                            WARNING,
                            WeatherEvent::defaultMaximum);
                    helper.assertTrue(plan.covers(session.time(), change[1]), "the plan must fit the date" + name);
                    helper.assertValueEqual(plan.events(), fresh.events(), "events" + name);
                    helper.assertValueEqual(
                            plan.rain(),
                            RainPlanner.plan(session.level.getSeed(), "minecraft:overworld", fresh),
                            "rain" + name);
                    helper.assertTrue(data.isDirty(), "the new plan must be saved" + name);
                    helper.assertTrue(plan.current(session.time()).isEmpty(), "no event without a warning" + name);
                    // At most a few seconds later, if the new plan changes right now.
                    session.step(200);
                    helper.assertValueEqual(
                            session.data.isRaining(), session.schedule().sky(session.time()).isRaining(), "rain" + name);
                    helper.assertFalse(session.data.isThundering(), "old thunder" + name);
                }
            }
        }
        helper.succeed();
    }

    /** In a dry season nothing is planned for days. Without Wetter, it must rain again as soon as in the game. */
    @GameTest(template = TEMPLATE)
    public static void timersStayWithinTheLimitsOfTheGame(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDate("winter", 1);
            session.install();
            session.step(5);
            helper.assertValueEqual(session.data.getRainTime(), LONGEST_TIMER, "time until rain");
            helper.assertValueEqual(session.data.getThunderTime(), LONGEST_TIMER, "time until thunder");
            session.assertFlips();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void maximumOfThunderstormsKeepsTheRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.THUNDERSTORM), 0);
            session.install(session.rain(10, 300));
            session.step(400);
            session.assertFlips("10 rain", "300 dry");
        }
        helper.succeed();
    }

    /**
     * Another mod that sets the weather in every tick always wins, and the flags do not change back and forth. If it only
     * writes the flag for rain, that is noticed when planned rain starts, which then ends after a single tick.
     */
    @GameTest(template = TEMPLATE)
    public static void otherModSetsTheWeatherInEveryTick(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            List<Consumer<ServerLevel>> dryMods = List.of(
                    level -> level.setWeatherParameters(6_000, 0, false, false), ServerLevel::resetWeatherCycle);
            List<Consumer<ServerLevel>> wetMods = List.of(
                    level -> level.setWeatherParameters(0, 6_000, true, false),
                    level -> {
                        level.getLevelData().setRaining(true);
                        ((ServerLevelData) level.getLevelData()).setRainTime(100);
                    });
            for (boolean beforeTheGame : new boolean[] {true, false}) {
                for (Consumer<ServerLevel> mod : dryMods) {
                    session.assertOtherMod(mod, beforeTheGame);
                }
                for (Consumer<ServerLevel> mod : wetMods) {
                    session.assertOtherMod(mod, beforeTheGame, "1 rain");
                }
                // Only keeps the thunder of the game away, which changes nothing about the rain.
                session.assertOtherMod(
                        level -> ((ServerLevelData) level.getLevelData()).setThunderTime(12_000),
                        beforeTheGame,
                        "100 rain",
                        "700 dry",
                        "900 rain",
                        "1500 dry");
                session.assertOtherMod(
                        level -> level.getLevelData().setRaining(false), beforeTheGame, "100 rain", "101 dry", "900 rain", "901 dry");
                helper.assertFalse(session.level.isRaining(), "it never rains");
            }
        }
        helper.succeed();
    }

    /** The mod does not touch the rain, so it must not hold on to it either. */
    @GameTest(template = TEMPLATE)
    public static void planCanChangeWhileAnotherModKeepsThunderAway(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Runnable mod = () -> session.data.setThunderTime(12_000);
            session.install(session.rain(10, 2_010));
            for (int i = 0; i < 100; i++) {
                session.step(mod);
            }
            session.run(session.level, "raureif event start late_frost");
            for (int i = 0; i < 100; i++) {
                session.step(mod);
            }
            session.assertFlips("10 rain", "101 dry");
        }
        helper.succeed();
    }

    /** The game saves its weather, Wetter saves the plan, and what is running goes on after loading. */
    @GameTest(template = TEMPLATE)
    public static void weatherGoesOnAfterARestart(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            session.install(session.rain(10, 2_010));
            session.step(100);
            session.restart();
            session.step(2_000);
            session.assertFlips("10 rain", "2010 dry");

            session.install(session.rain(10, 2_010));
            session.flips.clear();
            session.step(100);
            session.run(session.level, "weather clear 500");
            session.step(100);
            session.restart();
            session.step(2_000);
            session.assertFlips("10 rain", "100 dry", "600 rain", "2010 dry");

            session.install(session.rain(10, 2_010));
            session.flips.clear();
            session.step(100);
            session.run(session.level, "weather rain 5000");
            session.step(100);
            session.restart();
            session.step(5_000);
            session.assertFlips("10 rain", "5099 dry");

            // A rain that was ended by sleeping does not come back.
            session.install(session.rain(10, 2_010));
            session.flips.clear();
            session.step(100);
            session.sleep();
            session.restart();
            session.step(100);
            session.assertFlips("10 rain", "101 dry");

            // Loaded while the game rule is off, and turned on again when the plan is dry.
            session.install(session.rain(10, 2_010));
            session.flips.clear();
            GameRules.BooleanValue rule = session.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            session.step(100);
            rule.set(false, session.server);
            session.step(100);
            session.restart();
            session.step(3_000);
            rule.set(true, session.server);
            session.step(5);
            session.assertFlips("10 rain", "3201 dry");

            // Rain of the game itself, in a world that gets Wetter now.
            session.install();
            session.flips.clear();
            session.level.setWeatherParameters(0, 700, true, false);
            session.step(1_000);
            session.assertFlips("1 rain", "699 dry");
        }
        helper.succeed();
    }

    /** Files from before there was rain have the same format without it. */
    @GameTest(template = TEMPLATE)
    public static void oldPlanGetsItsRainOnce(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            long now = session.time();
            long season = now / (12 * DAY); // the world can be in any year
            PlannedEvent hail = new PlannedEvent(
                    WeatherEvent.HAIL, now + DAY, now + DAY + WARNING, now + DAY + WARNING + 3_000, false);
            session.install(List.of(hail));
            CompoundTag old = session.save();
            old.remove("rain");
            helper.assertValueEqual(old.getInt("format"), 1, "format");
            WeatherData loaded = session.load(old);
            helper.assertTrue(loaded.isRainMissing(), "rain must be missing");
            helper.assertFalse(session.saveOf(loaded).contains("rain"), "still missing if it is saved before a tick");
            session.replace(loaded);
            session.step(1);
            List<RainSpell> rain = session.schedule().rain();
            helper.assertValueEqual(session.schedule().events(), List.of(hail), "events");
            helper.assertValueEqual(
                    rain,
                    RainPlanner.plan(
                            session.level.getSeed(), "minecraft:overworld", new SeasonSchedule(season, 12, List.of(hail))),
                    "rain");
            helper.assertTrue(rain.size() >= 4, "a spring with rain");
            helper.assertTrue(loaded.isDirty(), "the rain must be saved");

            // It stays, also when another algorithm would plan it differently, or when there is none.
            for (List<RainSpell> kept : List.of(rain, List.of(session.rain(50, 60)), List.<RainSpell>of())) {
                session.replace(new WeatherData());
                WeatherData.of(session.level.getDataStorage()).setSchedule(new SeasonSchedule(season, 12, List.of(hail), kept));
                WeatherData again = session.load(session.save());
                helper.assertFalse(again.isRainMissing(), "rain is known");
                session.replace(again);
                session.step(1);
                helper.assertValueEqual(session.schedule().rain(), kept, "rain after loading");
                helper.assertFalse(again.isDirty(), "nothing has changed");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void damagedRainIsReplaced(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            session.install(session.rain(100, 200));
            CompoundTag good = session.save();
            helper.assertTrue(session.load(good).schedule() != null, "the file itself is fine");
            long now = session.time();
            for (long[] damage : new long[][] {
                {now}, {now, now}, {now + 5, now}, {now, now + 10, now + 5, now + 20}, {-5, 5}, {now, now + 100 * DAY}
            }) {
                CompoundTag damaged = good.copy();
                damaged.putLongArray("rain", damage);
                helper.assertTrue(
                        session.load(damaged).schedule() == null, "must be planned again: " + Arrays.toString(damage));
            }
            CompoundTag otherType = good.copy();
            otherType.putString("rain", "a lot");
            helper.assertTrue(session.load(otherType).schedule() == null, "must be planned again: text");
        }
        helper.succeed();
    }

    /**
     * The server of the tests only has the three dimensions of the game, so this creates another one with seasons. The
     * game shows the rain of the Overworld there.
     */
    @GameTest(template = TEMPLATE)
    public static void otherDimensionsFollowTheOverworld(GameTestHelper helper) throws Exception {
        try (Session session = new Session(helper)) {
            ServerLevel other = session.createDimension();
            session.setDate("summer", 1);
            session.install(session.rain(10, 500));
            for (int i = 0; i < 100; i++) {
                session.step(1);
                WeatherSchedules.INSTANCE.tick(other);
                session.recordFlip();
                Session.ADVANCE_WEATHER.invoke(other);
            }
            helper.assertTrue(other.isRaining(), "the rain of the Overworld");
            session.assertFlips("10 rain");
            SeasonSchedule plan = WeatherSchedules.INSTANCE.current(other).orElseThrow();
            helper.assertValueEqual(plan.rain(), List.of(), "own rain");
            helper.assertTrue(
                    plan.events().stream().anyMatch(event -> event.type() == WeatherEvent.HEATWAVE),
                    "own events, as in every summer");
            helper.assertTrue(
                    plan.events().stream().noneMatch(event -> event.type() == WeatherEvent.THUNDERSTORM),
                    "no own thunderstorms, which every summer in the Overworld has");
            helper.assertValueEqual(
                    session.run(other, "raureif event start thunderstorm").stream()
                            .map(Component::getString)
                            .toList(),
                    List.of(text("no_own_sky", Component.translatable("weather_event.raureif_wetter.thunderstorm"))
                            .getString()),
                    "answer in the other dimension");
            // From a plan of an older version.
            long now = session.time();
            WeatherData.of(other.getDataStorage())
                    .setSchedule(new SeasonSchedule(now / (12 * DAY), 12, List.of(new PlannedEvent(
                            WeatherEvent.THUNDERSTORM, now + 10, now + WARNING, now + WARNING + 6_000, false))));
            helper.assertValueEqual(
                    WeatherSchedules.INSTANCE.current(other).orElseThrow().events(), List.of(), "old thunderstorm");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) throws ReflectiveOperationException {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            session.install(session.rain(-10, 1_000));
            WeatherSchedules off = new WeatherSchedules(switchedOff);
            session.level.setWeatherParameters(0, 5_000, false, false);
            for (int i = 0; i < 100; i++) {
                Session.ADVANCE_WEATHER.invoke(session.level);
                off.onServerTick(new ServerTickEvent.Post(() -> true, session.server));
            }
            helper.assertFalse(session.data.isRaining(), "rain while off");
            helper.assertValueEqual(session.data.getRainTime(), 4_900, "timer while off");
            // The same with the real climate, to prove that the checks above can fail.
            session.step(5);
            helper.assertTrue(session.data.isRaining(), "rain while on");
        }
        helper.succeed();
    }

    /** One line, however many spells there are. */
    @GameTest(template = TEMPLATE)
    public static void commandShowsTheRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Component none = text("none", 3L, 12);
            session.install(session.rain(-500, -100), session.rain(1_200, 3_600), session.rain(DAY, DAY + 1_200));
            session.assertCommand("event", none, text("rain.planned", 2, 3L, text("minutes", 1L)));
            session.step(1_200);
            session.assertCommand("event", none, text("rain.active", text("minutes", 2L), 1));
            // The rain of hail does not count, and the rest of this rain is kept away.
            session.run(session.level, "raureif event start hail");
            session.assertCommand(
                    "event",
                    text("list", 3L, 12),
                    text("phase.active", Component.translatable("weather_event.raureif_wetter.hail"), 3L, text("minutes", 3L)),
                    text("rain.planned", 1, 4L, text("minutes", 19L)));
            session.install(session.rain(-500, 0));
            session.assertCommand("event", none, text("rain.over"));
            session.install();
            session.assertCommand("event", none);
            session.install(session.rain(100, 200));
            session.override(WetterConfig.RAIN, false);
            session.assertCommand("event", none);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) throws IOException {
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                String setting = "raureif_wetter.configuration.rain";
                for (String key : List.of(
                        PREFIX + "rain.planned",
                        PREFIX + "rain.active",
                        PREFIX + "rain.over",
                        PREFIX + "no_own_sky",
                        setting,
                        setting + ".enabled",
                        setting + ".enabled.tooltip")) {
                    helper.assertTrue(texts.has(key), key + " in " + language);
                }
                helper.assertValueEqual(
                        ((ModConfigSpec.ValueSpec) WetterConfig.SPEC.getSpec().get("rain.enabled")).getTranslationKey(),
                        setting + ".enabled",
                        "text of the setting");
            }
        }
        helper.succeed();
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /**
     * Day 3 of spring with clear weather that is allowed to change, and a calendar that runs without players, with
     * default settings whatever the config files say. On close, also after a failure, it undoes all changes, including
     * the weather, its timers and the game rule.
     */
    private static final class Session implements AutoCloseable {
        private static final Method ADVANCE_WEATHER =
                ObfuscationReflectionHelper.findMethod(ServerLevel.class, "advanceWeatherCycle");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final ServerLevelData data;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        /** Each change of the flags, with the number of ticks since the plan was installed. */
        private final List<String> flips = new ArrayList<>();

        private String state = "dry";
        private int tick;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            data = (ServerLevelData) level.getLevelData();
            DimensionDataStorage storage = level.getDataStorage();
            WeatherData plan = WeatherData.of(storage);
            restore.push(() -> storage.set(WeatherData.FILE, plan));
            storage.set(WeatherData.FILE, new WeatherData());

            restore.push(KernCalendar.rememberDay(level));
            restoreWeather();
            // Kern notices the end of a frost or blizzard at the end of a tick. Runs after everything else is undone.
            restore.addLast(() -> EventHooks.fireServerTickPost(() -> true, server));
            override(KernCalendar.setting("calendar.seasonLengthDays"), 12);
            override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
            override(WetterConfig.WARNING_MINUTES, 2);
            override(WetterConfig.RAIN, true);
            WetterConfig.MAXIMUM.forEach((type, setting) -> override(setting, setting.getDefault()));
            clearWeather();
            setDate("spring", 3);
        }

        private void restoreWeather() {
            GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            boolean cycle = rule.get();
            int clear = data.getClearWeatherTime();
            int rain = data.getRainTime();
            int thunder = data.getThunderTime();
            boolean raining = data.isRaining();
            boolean thundering = data.isThundering();
            float rainLevel = level.getRainLevel(1f);
            // The getter would multiply it with the rain.
            float thunderLevel = ObfuscationReflectionHelper.getPrivateValue(Level.class, level, "thunderLevel");
            restore.push(() -> {
                rule.set(cycle, server);
                level.setWeatherParameters(clear, rain, raining, thundering);
                data.setThunderTime(thunder);
                level.setRainLevel(rainLevel);
                level.setThunderLevel(thunderLevel);
            });
            rule.set(true, server);
        }

        private void clearWeather() {
            level.setWeatherParameters(0, 0, false, false);
            level.setRainLevel(0f);
            level.setThunderLevel(0f);
            replace(new WeatherData());
            state = "dry";
            tick = 0;
            flips.clear();
        }

        private <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void setDate(String season, int day) {
            runSeasonCommand(season + " " + day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(),
                    season + " " + day,
                    "date");
        }

        private void runSeasonCommand(String arguments) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + arguments.strip());
        }

        long time() {
            return ClimateApi.get().calendarTime(level);
        }

        /** Relative to now. */
        RainSpell rain(long start, long end) {
            return new RainSpell(time() + start, time() + end);
        }

        void install(RainSpell... rain) {
            install(List.of(), rain);
        }

        /** Replaces the plan of the current season. The ticks count from here. */
        void install(List<PlannedEvent> events, RainSpell... rain) {
            WeatherData.of(level.getDataStorage())
                    .setSchedule(new SeasonSchedule(time() / (12 * DAY), 12, events, List.of(rain)));
            tick = 0;
        }

        SeasonSchedule schedule() {
            return WeatherData.of(level.getDataStorage()).schedule();
        }

        /** Runs the weather of the game and then the end of the tick, as the server does. */
        void step(int count) {
            for (int i = 0; i < count; i++) {
                step(() -> {});
            }
        }

        private void step(Runnable afterTheWeather) {
            tick++;
            advanceWeather();
            recordFlip();
            afterTheWeather.run();
            EventHooks.fireServerTickPost(() -> true, server);
            recordFlip();
        }

        /** What the game does in a tick in which all players have slept enough. */
        void sleep() {
            helper.assertTrue(level.isRaining(), "the game only clears the weather if it rains");
            step(level::resetWeatherCycle);
        }

        private void advanceWeather() {
            try {
                ADVANCE_WEATHER.invoke(level);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        void recordFlip() {
            String now = !data.isRaining() ? "dry" : data.isThundering() ? "thunder" : "rain";
            if (!now.equals(state)) {
                flips.add(tick + " " + now);
                state = now;
            }
        }

        void assertFlips(String... expected) {
            helper.assertValueEqual(flips, List.of(expected), "changes of the weather");
        }

        void assertTimers(long rain, long thunder) {
            // One more, so that Wetter comes before the game. And never longer than in the game.
            helper.assertValueEqual(
                    (long) data.getRainTime(), Math.min(rain + 1, LONGEST_TIMER), "time until rain changes");
            helper.assertValueEqual(
                    (long) data.getThunderTime(), Math.min(thunder + 1, LONGEST_TIMER), "time until thunder changes");
            helper.assertValueEqual(data.getClearWeatherTime(), 0, "clear time");
        }

        /** Gives the command after some ticks, and then waits until everything is over. */
        void assertWeatherCommand(String name, String command, int at, RainSpell rain, String... expected) {
            setDate("spring", 3);
            clearWeather();
            if (rain == null) {
                install();
            } else {
                install(rain);
            }
            step(at);
            run(level, "weather " + command);
            step(9_000);
            helper.assertValueEqual(flips, List.of(expected), name);
        }

        /** With rain planned from tick 100 to 700 and from 900 to 1500. */
        void assertOtherMod(Consumer<ServerLevel> mod, boolean beforeTheGame, String... expected) {
            setDate("spring", 3);
            clearWeather();
            install(rain(100, 700), rain(900, 1_500));
            for (int i = 0; i < 2_000; i++) {
                if (beforeTheGame) {
                    tick++;
                    mod.accept(level);
                    advanceWeather();
                    EventHooks.fireServerTickPost(() -> true, server);
                    recordFlip();
                } else {
                    step(() -> mod.accept(level));
                }
            }
            assertFlips(expected);
        }

        CompoundTag save() {
            return saveOf(WeatherData.of(level.getDataStorage()));
        }

        CompoundTag saveOf(WeatherData weather) {
            return weather.save(new CompoundTag(), level.registryAccess());
        }

        void replace(WeatherData weather) {
            level.getDataStorage().set(WeatherData.FILE, weather);
        }

        /** Loads the plan from a file, while the game keeps its own weather as in its own file. */
        void restart() throws IOException {
            replace(load(save()));
        }

        /** Loads a file through the storage of the game, from a folder of its own that is deleted afterwards. */
        WeatherData load(CompoundTag saved) throws IOException {
            Path folder = server.getWorldPath(LevelResource.ROOT).resolve("raureif_wetter_rain_gametest");
            Path path = folder.resolve(WeatherData.FILE + ".dat");
            Files.createDirectory(folder);
            try {
                CompoundTag file = new CompoundTag();
                file.put("data", saved);
                NbtIo.writeCompressed(file, path);
                return WeatherData.of(
                        new DimensionDataStorage(folder.toFile(), server.getFixerUpper(), level.registryAccess()));
            } finally {
                IOUtilities.waitUntilIOWorkerComplete(); // it still looks into the folder
                Files.deleteIfExists(path);
                Files.delete(folder);
            }
        }

        /** Not known to the server, so nothing else ticks it. Its folder is deleted afterwards. */
        ServerLevel createDimension() {
            ResourceKey<Level> key = ResourceKey.create(
                    Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("raureif_wetter_gametest", "other"));
            LevelStorageSource.LevelStorageAccess storage =
                    ObfuscationReflectionHelper.getPrivateValue(MinecraftServer.class, server, "storageSource");
            Path folder = storage.getDimensionPath(key).getParent();
            helper.assertFalse(Files.exists(folder), "left behind by another test: " + folder);
            // The folder for all dimensions of mods may not exist yet either.
            Path created = Files.exists(folder.getParent()) ? folder : folder.getParent();
            restore.push(() -> deleteFolder(created));
            ServerLevel other = new ServerLevel(
                    server,
                    Util.backgroundExecutor(),
                    storage,
                    new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
                    key,
                    new LevelStem(level.dimensionTypeRegistration(), level.getChunkSource().getGenerator()),
                    LoggerChunkProgressListener.createCompleted(),
                    false,
                    0,
                    List.of(),
                    false,
                    null);
            restore.push(() -> {
                try {
                    other.close();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
            return other;
        }

        private static void deleteFolder(Path folder) {
            if (!Files.exists(folder)) {
                return;
            }
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.sorted((a, b) -> b.compareTo(a)).toList()) {
                    Files.delete(file);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        List<Component> run(ServerLevel where, String command) {
            List<Component> answers = new ArrayList<>();
            CommandSource console = new CommandSource() {
                @Override
                public void sendSystemMessage(Component message) {
                    answers.add(message);
                }

                @Override
                public boolean acceptsSuccess() {
                    return true;
                }

                @Override
                public boolean acceptsFailure() {
                    return true;
                }

                @Override
                public boolean shouldInformAdmins() {
                    return false;
                }
            };
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSource(console).withLevel(where), command);
            recordFlip();
            return answers;
        }

        void assertCommand(String command, Component... expected) {
            // Errors are packed into another component and coloured, so this compares the text.
            helper.assertValueEqual(
                    run(level, "raureif " + command).stream().map(Component::getString).toList(),
                    Arrays.stream(expected).map(Component::getString).toList(),
                    "answer to " + command);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
