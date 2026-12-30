package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherAnnouncedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEndedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartResult;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartedEvent;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import io.github.astraljaeger.raureif.wetter.example.WeatherExample;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The public API of Wetter, as another mod sees it. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class WeatherApiGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "weather_api";
    private static final int WARNING = EventSession.WARNING;

    private WeatherApiGameTests() {}

    /** What a mod hears, with the ticks since the plan was installed. */
    private static final class Listener {
        private final EventSession session;
        private final List<String> heard = new ArrayList<>();
        private Predicate<WeatherEventInfo> cancels = event -> false;
        private long base;

        Listener(EventSession session) {
            this.session = session;
            base = session.time();
            session.listen(WeatherAnnouncedEvent.class, event -> {
                boolean cancelled = cancels.test(event.getEvent());
                add(event.getLevel(), cancelled ? "cancelled" : "announced", event.getEvent());
                event.setCanceled(cancelled);
            });
            session.listen(WeatherStartedEvent.class, event -> add(event.getLevel(), "started", event.getEvent()));
            session.listen(
                    WeatherEndedEvent.class,
                    event -> add(event.getLevel(), event.hasStarted() ? "ended" : "called off", event.getEvent()));
        }

        private void add(ServerLevel level, String what, WeatherEventInfo event) {
            session.helper.assertTrue(level == session.level, "dimension of the event");
            heard.add((session.time() - base) + " " + what + " " + event.type().name().toLowerCase(Locale.ROOT));
        }

        void assertHeard(String when, String... expected) {
            session.helper.assertValueEqual(heard, List.of(expected), "heard " + when);
            heard.clear();
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eventsComeInOrder(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            PlannedEvent hail = session.event(WeatherEvent.HAIL, 10, 3_000);
            PlannedEvent frost = session.event(WeatherEvent.LATE_FROST, 6_000, 1_000);
            PlannedEvent storm = session.event(WeatherEvent.THUNDERSTORM, 10_000, 1_000);
            session.install(hail, frost, storm);
            WeatherApi api = WeatherApi.get();
            assertEvent(helper, api.currentEvent(session.level), null, "current event before the warning");
            assertEvent(helper, api.nextEvent(session.level), hail, "next event before the warning");
            session.step(10);
            mod.assertHeard("with the warning", "10 announced hail");
            assertEvent(helper, api.currentEvent(session.level), hail, "current event with the warning");
            assertEvent(helper, api.nextEvent(session.level), frost, "next event with the warning");
            helper.assertFalse(api.currentEvent(session.level).isRunning(session.time()), "running before the start");
            session.step(WARNING);
            mod.assertHeard("at the start", "2410 started hail");
            helper.assertTrue(api.currentEvent(session.level).isRunning(session.time()), "running at the start");
            session.step(3_000);
            mod.assertHeard("at the end", "5410 ended hail");
            assertEvent(helper, api.currentEvent(session.level), null, "current event at the end");
            session.step(15_000);
            mod.assertHeard(
                    "later",
                    "6000 announced late_frost",
                    "8400 started late_frost",
                    "9400 ended late_frost",
                    "10000 announced thunderstorm",
                    "12400 started thunderstorm",
                    "13400 ended thunderstorm");
            assertEvent(helper, api.nextEvent(session.level), null, "next event after the last one");
        }
        helper.succeed();
    }

    private static void assertEvent(GameTestHelper helper, WeatherEventInfo actual, PlannedEvent expected, String name) {
        WeatherEventInfo info = expected == null
                ? null
                : new WeatherEventInfo(
                        WeatherEventType.valueOf(expected.type().name()),
                        expected.warning(),
                        expected.start(),
                        expected.end());
        helper.assertTrue(Objects.equals(actual, info), name + ": expected " + info + ", was " + actual);
    }

    /** With the condition of Kern for a frost, which comes first in the same tick. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostIsColdWhenItStarts(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            session.listen(ConditionChangedEvent.class, event -> {
                if (event.getCondition().equals(Frost.LATE)) {
                    mod.heard.add((session.time() - mod.base) + " condition " + event.isActive());
                }
            });
            session.install(session.event(WeatherEvent.LATE_FROST, 10, 1_000));
            session.step(5_000);
            mod.assertHeard(
                    "in all",
                    "10 announced late_frost",
                    "2410 condition true",
                    "2410 started late_frost",
                    "3410 condition false",
                    "3410 ended late_frost");
        }
        helper.succeed();
    }

    /** It never happens: not in the plan, not for players, and not after a restart. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void cancelledEventIsGone(GameTestHelper helper) {
        for (WeatherEvent type : List.of(WeatherEvent.HAIL, WeatherEvent.LATE_FROST, WeatherEvent.THUNDERSTORM)) {
            try (EventSession session = new EventSession(helper)) {
                BlockPos pos = session.at(3, 0, 3);
                BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
                session.set(pos.below(), Blocks.FARMLAND.defaultBlockState());
                session.set(pos, ripe);
                session.join(session.at(8, 0, 8));
                Listener mod = new Listener(session);
                mod.cancels = event -> event.type().name().equals(type.name());
                PlannedEvent later = session.event(WeatherEvent.EARLY_FROST, 9_000, 1_000);
                session.install(session.event(type, 10, 1_000), later);
                WeatherData data = WeatherData.of(session.level.getDataStorage());
                data.setDirty(false);
                session.step(9);
                helper.assertFalse(data.isDirty(), "nothing has changed before the warning");
                session.step(1);
                mod.assertHeard("with the warning", "10 cancelled " + type.id());
                helper.assertTrue(data.isDirty(), "the plan must be saved");
                helper.assertTrue(
                        WeatherSchedules.INSTANCE.notice(session.level) == null, "no player may be warned of " + type);
                session.restart();
                helper.assertValueEqual(session.schedule().events(), List.of(later), "saved plan");
                session.step(8_000);
                mod.assertHeard("afterwards");
                helper.assertValueEqual(session.level.getBlockState(pos), ripe, "wheat");
                helper.assertFalse(session.level.getLevelData().isRaining(), "rain");
                session.step(1_000);
                mod.assertHeard("of the next event", "9000 announced early_frost");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eventsOfOperatorsCanBeCancelledToo(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            PlannedEvent frost = session.event(WeatherEvent.LATE_FROST, 1, 20_000);
            PlannedEvent later = session.event(WeatherEvent.HAIL, 60_000, 1_000);
            session.install(frost, later);
            session.step(WARNING + 100);
            mod.assertHeard("before the command", "1 announced late_frost", "2401 started late_frost");
            List<PlannedEvent> plan = List.copyOf(session.schedule().events());
            mod.cancels = event -> true;
            helper.assertValueEqual(
                    session.run("raureif event start hail"),
                    List.of(Component.translatable(
                                    "commands.raureif_wetter.event.cancelled", EventTexts.name(WeatherEvent.HAIL))
                            .getString()),
                    "answer to the command");
            helper.assertValueEqual(List.copyOf(session.schedule().events()), plan, "plan after a cancelled command");
            session.step(10);
            mod.assertHeard("of the cancelled command", "2500 cancelled hail");

            mod.cancels = event -> false;
            session.run("raureif event start hail");
            session.step(10);
            mod.assertHeard(
                    "of the command", "2510 announced hail", "2511 ended late_frost", "2511 started hail");
            session.run("raureif event stop");
            session.step(10);
            mod.assertHeard("after a stop", "2521 ended hail");
            // No thunder yet when the command runs, so it is only seen in the next tick.
            session.run("raureif event start thunderstorm");
            session.step(10);
            mod.assertHeard("of a storm", "2530 announced thunderstorm", "2531 started thunderstorm");
            // It replaces the storm, and the sky already has what it needs.
            session.run("raureif event start blizzard");
            session.step(10);
            mod.assertHeard(
                    "of a blizzard", "2540 announced blizzard", "2541 ended thunderstorm", "2541 started blizzard");
        }
        helper.succeed();
    }

    /** Kept away by a command for a while. It counts as a new one when it comes back, and can be prevented then. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void stormThatComesBackIsAnnouncedAgain(GameTestHelper helper) {
        for (boolean cancelled : new boolean[] {false, true}) {
            try (EventSession session = new EventSession(helper)) {
                Listener mod = new Listener(session);
                session.install(session.event(WeatherEvent.THUNDERSTORM, 10, 9_000));
                session.step(10 + WARNING);
                session.run("weather clear 500");
                session.step(100);
                mod.assertHeard(
                        "after the command",
                        "10 announced thunderstorm",
                        "2410 started thunderstorm",
                        "2411 ended thunderstorm");
                mod.cancels = event -> cancelled;
                WeatherData data = WeatherData.of(session.level.getDataStorage());
                data.setDirty(false);
                session.step(500);
                if (cancelled) {
                    mod.assertHeard("when it comes back", "2910 cancelled thunderstorm");
                    helper.assertTrue(data.isDirty(), "the plan must be saved");
                    helper.assertFalse(session.level.getLevelData().isThundering(), "thunder after it was cancelled");
                } else {
                    mod.assertHeard(
                            "when it comes back", "2910 announced thunderstorm", "2910 started thunderstorm");
                }
            }
        }
        helper.succeed();
    }

    /** What a mod has heard before a restart still counts after it, and nothing else does. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void restartWhileAStormIsKeptAway(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            session.install(session.event(WeatherEvent.THUNDERSTORM, 10, 9_000));
            session.step(10 + WARNING);
            session.run("weather clear 1000000");
            session.step(100);
            mod.assertHeard(
                    "before the restart",
                    "10 announced thunderstorm",
                    "2410 started thunderstorm",
                    "2411 ended thunderstorm");
            session.restart();
            session.step(100);
            mod.assertHeard("after a restart under a clear sky");
        }
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            session.install(session.event(WeatherEvent.THUNDERSTORM, 10, 9_000));
            session.run("weather clear 1000000");
            session.step(WARNING + 100);
            mod.assertHeard("of a storm that is kept away from the beginning");
            session.restart();
            session.step(10);
            mod.assertHeard("after a restart");
            session.level.setWeatherParameters(0, 0, false, false);
            session.step(10);
            mod.assertHeard("when it comes", "2512 announced thunderstorm", "2512 started thunderstorm");
        }
        helper.succeed();
    }

    /** Also if several commands come within a tick, or if the storm of a command never comes. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachEventOfAnOperatorHasOneEnd(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            Listener mod = new Listener(session);
            session.rule(GameRules.RULE_WEATHER_CYCLE, false);
            session.run("raureif event start thunderstorm");
            session.step(10);
            mod.assertHeard(
                    "while the sky stays as it is", "0 announced thunderstorm", "1 called off thunderstorm");
            session.rule(GameRules.RULE_WEATHER_CYCLE, true);
            session.run("raureif event stop");
            session.step(1);
            mod.heard.clear();

            session.run("raureif event start hail");
            session.run("raureif event start hail");
            session.run("raureif event start late_frost");
            session.step(1);
            // At the time at which this frost has just been told.
            session.run("raureif event start late_frost");
            session.run("raureif event start blizzard");
            session.step(10);
            mod.assertHeard(
                    "of many commands",
                    "11 announced hail",
                    "11 announced hail",
                    "11 announced late_frost",
                    "12 called off hail",
                    "12 called off hail",
                    "12 started late_frost",
                    "12 announced late_frost",
                    "12 announced blizzard",
                    "13 ended late_frost",
                    "13 called off late_frost",
                    "13 started blizzard");
        }
        try (EventSession session = new EventSession(helper)) {
            // The same kind of event at the same time as the one that has just started.
            Listener mod = new Listener(session);
            session.begin(WeatherEvent.HAIL, 5_000);
            session.run("raureif event start hail");
            session.step(10);
            session.run("raureif event stop");
            session.step(1);
            mod.assertHeard(
                    "of a second hail",
                    "1 announced hail",
                    "2401 started hail",
                    "2401 announced hail",
                    "2402 ended hail",
                    "2402 started hail",
                    "2412 ended hail");
        }
        helper.succeed();
    }

    /** Listeners that start and stop events themselves, at every moment. Nobody must lose track. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void listenersCanStartAndStopEvents(GameTestHelper helper) {
        for (String moment : List.of("announced", "started", "ended", "called off")) {
            for (String command : List.of("start hail", "start late_frost", "stop")) {
                for (String first : List.of("by a command", "as planned", "called off")) {
                    try (EventSession session = new EventSession(helper)) {
                        Listener mod = new Listener(session);
                        int[] open = new int[2];
                        boolean[] done = {false};
                        Consumer<String> react = now -> {
                            if (now.equals(moment) && !done[0]) {
                                done[0] = true;
                                session.run("raureif event " + command);
                            }
                        };
                        session.listen(WeatherAnnouncedEvent.class, event -> {
                            open[0]++;
                            react.accept("announced");
                        });
                        session.listen(WeatherStartedEvent.class, event -> {
                            open[1]++;
                            react.accept("started");
                        });
                        session.listen(WeatherEndedEvent.class, event -> {
                            open[0]--;
                            open[1] -= event.hasStarted() ? 1 : 0;
                            react.accept(event.hasStarted() ? "ended" : "called off");
                        });
                        session.install(session.event(WeatherEvent.LATE_FROST, 10, 1_000));
                        if (first.equals("by a command")) {
                            session.run("raureif event start hail");
                        } else if (first.equals("called off")) {
                            session.step(100);
                            session.run("raureif event stop");
                        }
                        String name = first + ", " + command + " when " + moment + ": ";
                        session.step(5); // what a listener does only counts from the next tick on
                        for (int i = 0; i < 40_000; i += 10) {
                            session.step(10);
                            helper.assertTrue(
                                    open[0] >= 0 && open[0] <= 1 && open[1] >= 0 && open[1] <= open[0],
                                    name + "lost track, " + mod.heard);
                            boolean isThere = WeatherApi.get().currentEvent(session.level) != null;
                            helper.assertValueEqual(open[0] == 1, isThere, name + "an event is there, " + mod.heard);
                        }
                        helper.assertTrue(open[0] == 0 && open[1] == 0, name + "not all ended, " + mod.heard);
                        helper.assertTrue(mod.heard.size() <= 8, name + "too many events, " + mod.heard);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Only what mods have been told is lost then, not the plan. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void damagedReportDoesNotLoseThePlan(GameTestHelper helper) {
        List<Consumer<CompoundTag>> damages = List.of(
                data -> data.getCompound("told").remove("end"),
                data -> data.getCompound("told").putString("type", "tornado"),
                data -> data.putString("told", "damaged"),
                data -> data.remove("told"));
        for (Consumer<CompoundTag> damage : damages) {
            try (EventSession session = new EventSession(helper)) {
                session.begin(WeatherEvent.HAIL, 1_000);
                List<PlannedEvent> plan = List.copyOf(session.schedule().events());
                session.restart(data -> {
                    helper.assertTrue(data.contains("told"), "nothing to damage");
                    damage.accept(data);
                });
                helper.assertValueEqual(session.schedule().events(), plan, "plan");
                session.step(10);
                helper.assertTrue(WeatherApi.get().currentEvent(session.level) != null, "the hail goes on");
            }
        }
        helper.succeed();
    }

    /** Whatever ends an event, exactly one event follows. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachAnnouncementHasOneEnd(GameTestHelper helper) {
        for (boolean running : new boolean[] {false, true}) {
            for (String reason : List.of("stop", "limit", "date ahead", "date back", "season", "length", "clear")) {
                try (EventSession session = new EventSession(helper)) {
                    Listener mod = new Listener(session);
                    session.install(session.event(WeatherEvent.THUNDERSTORM, 10, 9_000));
                    session.step(running ? 10 + WARNING : 100);
                    mod.heard.clear();
                    switch (reason) {
                        case "stop" -> session.run("raureif event stop");
                        case "limit" ->
                            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.THUNDERSTORM), 0);
                        case "date ahead" -> session.setDate("spring", 20);
                        case "date back" -> session.setDate("spring", 2);
                        case "season" -> session.setDate("winter", 1);
                        case "length" -> session.override(KernCalendar.setting("calendar.seasonLengthDays"), 40);
                        case "clear" -> session.run("weather clear 1000000");
                        default -> throw new IllegalArgumentException(reason);
                    }
                    session.step(1);
                    helper.assertValueEqual(mod.heard.size(), 1, reason + ", heard " + mod.heard);
                    helper.assertTrue(
                            mod.heard.get(0).endsWith((running ? "ended" : "called off") + " thunderstorm"),
                            reason + ", heard " + mod.heard);
                    session.step(20);
                    helper.assertValueEqual(mod.heard.size(), 1, reason + " later, heard " + mod.heard);
                }
            }
        }
        helper.succeed();
    }

    /** In every phase, also exactly at the warning, the start and the end. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void restartRepeatsNothing(GameTestHelper helper) {
        for (int ticks : new int[] {9, 10, 11, 1_000, WARNING + 9, WARNING + 10, WARNING + 11, WARNING + 509, WARNING + 510}) {
            try (EventSession session = new EventSession(helper)) {
                Listener mod = new Listener(session);
                session.install(session.event(WeatherEvent.HAIL, 10, 500));
                session.step(ticks);
                session.restart();
                // The first ticks can pass while the calendar still stands still.
                session.freeze(true);
                session.step(5);
                session.freeze(false);
                session.step(2);
                session.restart();
                session.step(4_000);
                mod.assertHeard(
                        "with a restart after " + ticks, "10 announced hail", "2410 started hail", "2910 ended hail");
            }
        }
        helper.succeed();
    }

    /** A mod is refused whenever an operator is, and with a reason. Then nothing has changed. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void modsStartEventsByTheRulesOfTheCommand(GameTestHelper helper) {
        for (WeatherEventType type : WeatherEventType.values()) {
            for (String reason : List.of("", "switched_off", "sky_held", "cancelled")) {
                try (EventSession session = new EventSession(helper)) {
                    Listener mod = new Listener(session);
                    WeatherEvent own = WeatherEvent.valueOf(type.name());
                    PlannedEvent later = session.event(WeatherEvent.THUNDERSTORM, 100_000, 1_000);
                    session.install(later);
                    WeatherStartResult expected = WeatherStartResult.STARTED;
                    if (reason.equals("switched_off")) {
                        session.override(WetterConfig.MAXIMUM.get(own), 0);
                        // That also ends what is planned.
                        session.install(own == WeatherEvent.THUNDERSTORM ? new PlannedEvent[0] : new PlannedEvent[] {later});
                        expected = WeatherStartResult.SWITCHED_OFF;
                    } else if (reason.equals("sky_held")) {
                        session.run("weather clear 100000");
                        expected = own == WeatherEvent.BLIZZARD ? WeatherStartResult.SKY_HELD : expected;
                    } else if (reason.equals("cancelled")) {
                        mod.cancels = event -> true;
                        expected = WeatherStartResult.CANCELLED;
                    }
                    String name = type + " " + reason + ": ";
                    List<PlannedEvent> plan = List.copyOf(session.schedule().events());
                    List<String> answer = session.run("raureif event start " + own.id());
                    boolean isRefused = !session.schedule().events().stream().anyMatch(PlannedEvent::isManual);
                    helper.assertValueEqual(isRefused, expected != WeatherStartResult.STARTED, name + "refused to operators, " + answer);
                    session.run("raureif event stop");
                    session.step(1);
                    session.install(plan.toArray(PlannedEvent[]::new));
                    mod.heard.clear();
                    helper.assertValueEqual(WeatherApi.get().start(session.level, type, false), expected, name + "result");
                    if (isRefused) {
                        helper.assertValueEqual(List.copyOf(session.schedule().events()), plan, name + "plan");
                    } else {
                        long now = session.time();
                        helper.assertValueEqual(
                                session.schedule().current(now).orElseThrow(),
                                new PlannedEvent(own, now, now, now + own.averageTicks(EventSession.LENGTH), true, true),
                                name + "event");
                    }
                }
            }
        }
        try (EventSession session = new EventSession(helper)) {
            for (var key : List.of(Level.NETHER, Level.END)) {
                helper.assertValueEqual(
                        WeatherApi.get().start(session.server.getLevel(key), WeatherEventType.HAIL, true),
                        WeatherStartResult.NO_WEATHER,
                        "in " + key.location());
                helper.assertTrue(WeatherApi.get().stop(session.server.getLevel(key)) == null, "stopped in " + key.location());
            }
        }
        helper.succeed();
    }

    /** Players get the same warning as for a planned event, but it counts for nothing, also after a restart. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void modsCanWarnFirst(GameTestHelper helper) {
        for (WeatherEventType type : WeatherEventType.values()) {
            try (EventSession session = new EventSession(helper)) {
                session.setBiome(Biomes.PLAINS);
                TestClimate.fix(type == WeatherEventType.BLIZZARD ? -5f : 15f);
                ServerPlayer player = session.join(session.at(8, 0, 8));
                Listener mod = new Listener(session);
                String id = type.name().toLowerCase(Locale.ROOT);
                long now = session.time();
                helper.assertValueEqual(
                        WeatherApi.get().start(session.level, type, true), WeatherStartResult.STARTED, "start of " + type);
                mod.assertHeard("at once", "0 announced " + id);
                EventNotice notice = WeatherSchedules.INSTANCE.notice(session.level);
                helper.assertTrue(notice != null && !notice.isRunning(session.level.getGameTime()), "warning of " + type);
                WeatherEventInfo info = WeatherApi.get().currentEvent(session.level);
                helper.assertTrue(info.warning() == now && info.start() == now + WARNING, "times of " + info);
                session.step(100);
                session.restart();
                session.step(WARNING - 101);
                mod.assertHeard("during the warning");
                session.step(200);
                helper.assertTrue(WeatherSchedules.INSTANCE.isRunning(session.level, WeatherEvent.valueOf(type.name())), "running " + type);
                helper.assertValueEqual(mod.heard.size(), 1, "heard at the start: " + mod.heard);
                helper.assertTrue(
                        TestAdvancements.done(player).stream().noneMatch(name -> name.startsWith("wetter ")),
                        "advancements by " + type + ": " + TestAdvancements.done(player));
                WeatherEventInfo stopped = WeatherApi.get().stop(session.level);
                helper.assertTrue(stopped != null && stopped.type() == type, "stopped " + stopped);
                helper.assertTrue(WeatherApi.get().stop(session.level) == null, "stopped twice");
            }
        }
        try (EventSession session = new EventSession(helper)) {
            // Called off during the warning.
            Listener mod = new Listener(session);
            WeatherApi.get().start(session.level, WeatherEventType.HAIL, true);
            session.step(10);
            WeatherApi.get().stop(session.level);
            session.step(WARNING);
            mod.assertHeard("of a warning that is called off", "0 announced hail", "11 called off hail");

            // The season must have room for both.
            session.setDate("spring", EventSession.LENGTH);
            session.step((int) EventSession.DAY - WARNING - 1_200);
            helper.assertValueEqual(
                    WeatherApi.get().start(session.level, WeatherEventType.HAIL, true), WeatherStartResult.STARTED, "just in time");
            WeatherApi.get().stop(session.level);
            session.step(1);
            helper.assertValueEqual(
                    WeatherApi.get().start(session.level, WeatherEventType.HAIL, true), WeatherStartResult.SEASON_ENDS, "a tick too late");
            helper.assertValueEqual(
                    WeatherApi.get().start(session.level, WeatherEventType.HAIL, false), WeatherStartResult.STARTED, "without a warning");
        }
        helper.succeed();
    }

    /** Files from before an event could be started with a warning. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void oldFilesKnowWhatOperatorsHaveStarted(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.install(session.event(WeatherEvent.THUNDERSTORM, 100_000, 1_000));
            WeatherApi.get().start(session.level, WeatherEventType.HAIL, false);
            session.step(1);
            session.restart(data -> data.getList("events", Tag.TAG_COMPOUND).forEach(event -> ((CompoundTag) event).remove("manual")));
            helper.assertValueEqual(
                    session.schedule().events().stream().map(PlannedEvent::isManual).toList(), List.of(true, false), "started by somebody");
        }
        helper.succeed();
    }

    /** A listener that always starts something, whatever it hears. It must not go on for ever. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void listenersCannotStartEventsForEver(GameTestHelper helper) {
        for (WeatherEventType type : List.of(WeatherEventType.HAIL, WeatherEventType.THUNDERSTORM)) {
            for (boolean warn : new boolean[] {false, true}) {
                try (EventSession session = new EventSession(helper)) {
                    int[] started = new int[1];
                    int[] calls = new int[1];
                    Consumer<Event> start = event -> {
                        calls[0]++;
                        started[0] += WeatherApi.get().start(session.level, type, warn) == WeatherStartResult.STARTED ? 1 : 0;
                    };
                    session.listen(WeatherAnnouncedEvent.class, start::accept);
                    session.listen(WeatherStartedEvent.class, start::accept);
                    session.listen(WeatherEndedEvent.class, start::accept);
                    session.run("weather clear 1000000"); // so a thunderstorm never comes
                    WeatherApi.get().start(session.level, type, warn);
                    session.step(3_000);
                    // Each start is an answer to one that has begun, and that takes a tick.
                    helper.assertTrue(calls[0] <= 4 * 3_000, "calls for " + type + ": " + calls[0]);
                    session.level.setWeatherParameters(0, 0, false, false);
                    int before = started[0];
                    session.step(10);
                    helper.assertTrue(started[0] - before <= 10, "started in 10 ticks: " + (started[0] - before));
                }
            }
        }
        helper.succeed();
    }

    /** A command inside of a command waits for its end, so the listener is no longer being told then. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void listenersCannotStartEventsForEverByCommand(GameTestHelper helper) {
        for (boolean cancel : new boolean[] {false, true}) {
            try (EventSession session = new EventSession(helper)) {
                int[] calls = new int[1];
                session.listen(WeatherAnnouncedEvent.class, event -> {
                    calls[0]++;
                    session.run("raureif event start hail");
                    event.setCanceled(cancel);
                });
                session.run("raureif event start hail");
                helper.assertTrue(calls[0] > 1 && calls[0] <= 8, "calls in one command: " + calls[0]);
                calls[0] = 0;
                session.step(10);
                helper.assertTrue(calls[0] <= 10 * 9, "calls in 10 ticks: " + calls[0]);
            }
        }
        try (EventSession session = new EventSession(helper)) {
            // Only within one tick.
            for (int i = 0; i < 8; i++) {
                helper.assertValueEqual(
                        WeatherApi.get().start(session.level, WeatherEventType.HAIL, false), WeatherStartResult.STARTED, "start " + i);
            }
            helper.assertValueEqual(
                    WeatherApi.get().start(session.level, WeatherEventType.HAIL, false), WeatherStartResult.BUSY, "one more");
            session.step(1);
            helper.assertValueEqual(
                    WeatherApi.get().start(session.level, WeatherEventType.HAIL, false), WeatherStartResult.STARTED, "in the next tick");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingInDimensionsWithoutWeather(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.begin(WeatherEvent.THUNDERSTORM, 1_000);
            helper.assertTrue(WeatherApi.get().currentEvent(session.level) != null, "event in the Overworld");
            for (var key : List.of(Level.NETHER, Level.END)) {
                ServerLevel other = session.server.getLevel(key);
                helper.assertTrue(WeatherApi.get().currentEvent(other) == null, "current event in " + key.location());
                helper.assertTrue(WeatherApi.get().nextEvent(other) == null, "next event in " + key.location());
            }
        }
        helper.succeed();
    }

    /** API-9: the example in the wiki works. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void exampleWorks(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            BlockPos safe = session.at(3, 0, 3);
            BlockPos hit = session.at(5, 0, 3);
            BlockState ripe = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
            for (BlockPos pos : List.of(safe, hit)) {
                session.set(pos.below(), Blocks.FARMLAND.defaultBlockState());
                session.set(pos, ripe);
            }
            session.set(safe.below(2), Blocks.MOSS_BLOCK.defaultBlockState());
            session.join(session.at(8, 0, 8));
            NeoForge.EVENT_BUS.register(WeatherExample.class);
            session.later(() -> NeoForge.EVENT_BUS.unregister(WeatherExample.class));

            session.install(session.event(WeatherEvent.HAIL, 30_000, 300));
            helper.assertValueEqual(WeatherExample.signal(session.level), 0, "more than a day ahead");
            session.step(30_000 + WARNING - 24_000);
            helper.assertValueEqual(WeatherExample.signal(session.level), 7, "a day ahead");
            session.step(24_000 - WARNING);
            helper.assertValueEqual(WeatherExample.signal(session.level), 15, "with the warning");
            session.step(WARNING + 300);
            helper.assertValueEqual(WeatherExample.signal(session.level), 0, "afterwards");
            helper.assertValueEqual(session.level.getBlockState(safe), ripe, "above moss");
            helper.assertValueEqual(
                    session.level.getBlockState(hit), ripe.setValue(CropBlock.AGE, 6), "without moss");

            session.setDate("fall", 17);
            boolean firstYear = ClimateApi.get().season(session.level).year() == 1;
            session.begin(WeatherEvent.EARLY_FROST, 100);
            helper.assertValueEqual(
                    WeatherApi.get().currentEvent(session.level) == null, firstYear, "early frost cancelled");
        }
        helper.succeed();
    }
}
