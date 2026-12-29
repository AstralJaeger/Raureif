package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent.Phase;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SeasonPlanner;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.io.IOException;
import java.io.InputStreamReader;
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
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Each test runs within one tick of the server, and undoes its changes through {@link Session}. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class WeatherScheduleGameTests {
    private static final String TEMPLATE = "empty";
    private static final long DAY = 24_000;
    private static final int WARNING = 2_400;
    private static final String PREFIX = "commands.raureif_wetter.event.";

    private WeatherScheduleGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void everySeasonIsPlannedOnce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (String season : List.of("spring", "summer", "fall", "winter")) {
                session.setDate(season, 1);
                session.tick(1);
                List<PlannedEvent> plan = session.events();
                helper.assertValueEqual(plan, session.freshPlan().events(), "plan for " + season);
                WeatherData data = WeatherData.of(session.level.getDataStorage());
                helper.assertTrue(data.isDirty(), "a new plan must be saved");
                data.setDirty(false);
                session.tick(10);
                helper.assertFalse(data.isDirty(), "nothing has changed since then");
                helper.assertValueEqual(session.events(), plan, "plan after more ticks");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlyDimensionsWithWeatherHaveAPlan(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.tick(1);
            for (ServerLevel level : List.of(session.nether, session.server.getLevel(Level.END))) {
                helper.assertTrue(WeatherSchedules.INSTANCE.current(level).isEmpty(), "plan in " + level.dimension());
                helper.assertTrue(
                        WeatherData.of(level.getDataStorage()).schedule() == null, "data in " + level.dimension());
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void eventsFollowTheCalendar(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDate("summer", 3);
            session.install(session.hail(50));
            WeatherData data = WeatherData.of(session.level.getDataStorage());
            session.tick(49);
            session.assertPhase(Phase.PLANNED, "before the warning");
            data.setDirty(false);
            session.tick(1);
            session.assertPhase(Phase.ANNOUNCED, "at the warning");
            helper.assertTrue(data.isDirty(), "the warning must be saved");

            session.tick(WARNING - 1);
            session.assertPhase(Phase.ANNOUNCED, "one tick before the start");
            // Nothing moves on while the calendar stands still, and sleeping does not count.
            session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), true);
            session.tick(100);
            KernCalendar.setDayTime(session.level, session.level.getDayTime() + 10_000);
            session.tick(100);
            session.assertPhase(Phase.ANNOUNCED, "without players");
            session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);

            session.tick(1);
            session.assertPhase(Phase.ACTIVE, "at the start");
            session.tick(2_999);
            session.assertPhase(Phase.ACTIVE, "in the last tick");
            session.tick(1);
            session.assertPhase(Phase.OVER, "at the end");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void jumpsOfTheDate(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDate("summer", 3);
            session.install(session.hail(50));
            session.tick(50 + WARNING);
            session.assertPhase(Phase.ACTIVE, "at the start");
            session.setDate("summer", 2);
            session.tick(1);
            session.assertPhase(Phase.PLANNED, "after going back");
            session.setDate("summer", 4);
            session.tick(1);
            session.assertPhase(Phase.SKIPPED, "after jumping over it");

            session.setDate("winter", 6);
            session.tick(1);
            List<PlannedEvent> winter = session.events();
            helper.assertValueEqual(winter, session.freshPlan().events(), "plan for another season");
            session.setDate("summer", 1);
            session.tick(1);
            helper.assertValueEqual(session.events(), session.freshPlan().events(), "new plan for the old season");
            session.setDate("winter", 6);
            session.tick(1);
            helper.assertValueEqual(session.events(), winter, "same plan for the same season");

            // The same time is another date with a new season length.
            session.setDate("fall", 5);
            session.install(session.hail(0));
            session.override(KernCalendar.setting("calendar.seasonLengthDays"), 20);
            session.tick(1);
            SeasonSchedule changed = WeatherSchedules.INSTANCE.current(session.level).orElseThrow();
            helper.assertValueEqual(changed.seasonLength(), 20, "season length of the plan");
            helper.assertValueEqual(changed.events(), session.freshPlan().events(), "plan for the new length");
            helper.assertTrue(changed.current(session.time()).isEmpty(), "nothing may be active without a warning");
        }
        helper.succeed();
    }

    /** A plan that this version would not make must stay, because an update may plan differently. */
    @GameTest(template = TEMPLATE)
    public static void savedPlanIsKept(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            session.setDate("winter", 3);
            session.tick(1);
            CompoundTag saved = session.save(session.install(session.hail(0)));
            saved.getList("events", Tag.TAG_COMPOUND).add(eventFromTheFuture(session.time()));
            WeatherData loaded = session.load(path -> write(path, saved));
            helper.assertValueEqual(loaded.schedule().events(), session.events(), "loaded events");
            helper.assertTrue(
                    loaded.schedule().covers(session.time(), 12), "the loaded plan belongs to the current season");
            helper.assertFalse(loaded.isDirty(), "loading changes nothing");
        }
        helper.succeed();
    }

    private static CompoundTag eventFromTheFuture(long time) {
        CompoundTag event = new CompoundTag();
        event.putString("type", "tornado");
        event.putLong("warning", time);
        event.putLong("start", time);
        event.putLong("end", time + 10);
        return event;
    }

    @GameTest(template = TEMPLATE)
    public static void damagedFilesAreReplaced(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            session.setDate("summer", 3);
            session.tick(1);
            CompoundTag good = session.save(session.install(session.hail(100)));
            helper.assertTrue(session.load(path -> write(path, good)).schedule() != null, "the file itself is fine");

            List<Consumer<Path>> damages = new ArrayList<>();
            damages.add(path -> writeBytes(path, new byte[0]));
            damages.add(path -> writeBytes(path, "not a file of the game".getBytes(StandardCharsets.UTF_8)));
            damages.add(path -> {
                write(path, good);
                try {
                    byte[] bytes = Files.readAllBytes(path);
                    writeBytes(path, Arrays.copyOf(bytes, bytes.length / 2));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
            damages.add(path -> write(path, new CompoundTag()));
            damages.add(path -> write(path, with(good, tag -> tag.putInt("format", 2))));
            damages.add(path -> write(path, with(good, tag -> tag.putInt("season_length", 0))));
            damages.add(path -> write(path, with(good, tag -> tag.putLong("season_index", Long.MAX_VALUE))));
            damages.add(path -> write(path, with(good, tag -> firstEvent(tag).putLong("end", 5))));
            damages.add(path -> write(path, with(good, tag -> {
                ListTag events = tag.getList("events", Tag.TAG_COMPOUND);
                events.add(events.get(0).copy()); // overlaps
            })));
            for (int i = 0; i < damages.size(); i++) {
                helper.assertTrue(session.load(damages.get(i)).schedule() == null, "must be planned again: damage " + i);
            }
            helper.assertTrue(session.load(path -> {}).schedule() == null, "missing file");
        }
        helper.succeed();
    }

    private static CompoundTag with(CompoundTag original, Consumer<CompoundTag> change) {
        CompoundTag copy = original.copy();
        change.accept(copy);
        return copy;
    }

    private static CompoundTag firstEvent(CompoundTag tag) {
        return tag.getList("events", Tag.TAG_COMPOUND).getCompound(0);
    }

    private static void write(Path path, CompoundTag data) {
        CompoundTag file = new CompoundTag();
        file.put("data", data);
        try {
            NbtIo.writeCompressed(file, path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void writeBytes(Path path, byte[] bytes) {
        try {
            Files.write(path, bytes);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void settingsLimitEvents(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            WetterConfig.MAXIMUM.forEach((type, setting) ->
                    helper.assertValueEqual(setting.getDefault(), type.defaultMaximum(), "default for " + type));
            int kern = KernCalendar.<Integer>setting("calendar.seasonLengthDays").getDefault();
            helper.assertTrue(
                    kern == WeatherEvent.USUAL_SEASON,
                    "Kern's calendar now has " + kern + " days per season by default, but the limits and numbers of Wetter"
                            + " are made for " + WeatherEvent.USUAL_SEASON + " days. Change USUAL_SEASON and all numbers in"
                            + " WeatherEvent and RainPlanner, the comments and tooltips of the limits, and the README.");
            session.setDate("summer", 3);
            session.install(session.hail(0));
            session.tick(WARNING);
            session.assertPhase(Phase.ACTIVE, "before switching off");
            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.HEATWAVE), 10);
            session.tick(1);
            session.assertPhase(Phase.ACTIVE, "other limits count from the next season");
            WeatherData data = WeatherData.of(session.level.getDataStorage());
            data.setDirty(false);
            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.HAIL), 0);
            session.tick(1);
            helper.assertTrue(data.isDirty(), "switching off must be saved");
            helper.assertValueEqual(session.events(), List.of(), "after switching off");

            session.override(WetterConfig.WARNING_MINUTES, 5);
            session.setDate("winter", 1);
            session.tick(1);
            helper.assertFalse(session.events().isEmpty(), "every winter has a blizzard");
            for (PlannedEvent event : session.events()) {
                helper.assertValueEqual(event.start() - event.warning(), 5 * 1_200L, "warning time");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void commandsShowStartAndStop(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.allowRain();
            session.setDate("summer", 3);
            long now = session.time();
            session.install(
                    session.hail(1_200),
                    new PlannedEvent(WeatherEvent.THUNDERSTORM, now - 9_000, now - 6_600, now - 100, true),
                    new PlannedEvent(WeatherEvent.HEATWAVE, now + 3 * DAY, now + 3 * DAY + WARNING, now + 5 * DAY, false));
            session.assertCommand(
                    session.level,
                    "event",
                    text("list", 3L, 12),
                    text("phase.planned", name("hail"), 3L, text("minutes", 3L)),
                    text("phase.planned", name("heatwave"), 6L, text("hours", 1L, 2L)));
            WeatherData data = WeatherData.of(session.level.getDataStorage());
            data.setDirty(false);
            session.assertCommand(session.level, "event stop", text("nothing_to_stop"));
            helper.assertFalse(data.isDirty(), "nothing was stopped");

            session.assertCommand(
                    session.level,
                    "event start blizzard",
                    text("started", name("blizzard"), text("minutes", 15L)),
                    text("removed", 1));
            helper.assertTrue(data.isDirty(), "a started event must be saved");
            session.tick(1_200);
            session.assertCommand(
                    session.level,
                    "event",
                    text("list", 3L, 12),
                    text("phase.active", name("blizzard"), 3L, text("minutes", 14L)),
                    text("phase.planned", name("heatwave"), 6L, text("hours", 1L, 1L)));
            data.setDirty(false);
            session.assertCommand(session.level, "event stop", text("stopped", name("blizzard")));
            helper.assertTrue(data.isDirty(), "a stopped event must be saved");
            session.assertCommand(session.level, "event stop", text("nothing_to_stop"));

            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.HAIL), 0);
            session.assertCommand(session.level, "event start hail", text("switched_off", name("hail")));
            for (String command : List.of("event", "event start late_frost", "event stop")) {
                session.assertCommand(session.nether, command, text("no_weather"));
            }
            session.install();
            session.assertCommand(session.level, "event", text("none", 3L, 12));
        }
        helper.succeed();
    }

    /** Long seasons have too many events for the chat. */
    @GameTest(template = TEMPLATE)
    public static void commandListsOnlyTheNextEvents(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDate("spring", 1);
            long now = session.time();
            List<PlannedEvent> events = new ArrayList<>();
            for (int day = 1; day <= 8; day++) {
                long start = now + day * DAY;
                events.add(new PlannedEvent(WeatherEvent.HAIL, start - WARNING, start, start + 3_000, false));
            }
            session.install(events.toArray(PlannedEvent[]::new));
            Component[] all = new Component[7];
            all[0] = text("list", 1L, 12);
            for (int day = 1; day <= 5; day++) {
                all[day] = text("phase.planned", name("hail"), day + 1L, WetterCommands.duration(day * DAY));
            }
            all[6] = text("more", 3);
            session.assertCommand(session.level, "event", all);

            // The announced or running one comes on top of the next five. Those that are over are left out.
            session.tick((int) DAY - WARNING);
            all[1] = text("phase.announced", name("hail"), 2L, text("minutes", 2L));
            Component[] more = Arrays.copyOf(all, 8);
            for (int day = 2; day <= 6; day++) {
                more[day] = text(
                        "phase.planned",
                        name("hail"),
                        day + 1L,
                        WetterCommands.duration((day - 1) * DAY + WARNING));
            }
            more[7] = text("more", 2);
            session.assertCommand(session.level, "event", more);
            session.tick(WARNING);
            helper.assertValueEqual(
                    session.run(session.level, "event").get(1).getString(),
                    text("phase.active", name("hail"), 2L, text("minutes", 3L)).getString(),
                    "running event");
            session.tick(3_000);
            helper.assertValueEqual(session.run(session.level, "event").size(), 1 + 5 + 1, "lines after the first event");

            // With five or fewer there is no last line.
            session.install(events.subList(3, 8).toArray(PlannedEvent[]::new));
            helper.assertValueEqual(session.run(session.level, "event").size(), 1 + 5, "lines with five events");
            session.setDate("spring", 12);
            session.assertCommand(session.level, "event", text("none", 12L, 12));
        }
        helper.succeed();
    }

    /** A command right after a change of the date must not see the old season. */
    @GameTest(template = TEMPLATE)
    public static void commandsDoNotNeedATick(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDate("summer", 3);
            session.install(session.hail(0));
            session.setDate("winter", 1);
            session.run(session.level, "event");
            helper.assertValueEqual(session.savedEvents(), session.freshPlan().events(), "plan after the command");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void commandsNeedOperatorsAndCompleteEvents(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            CommandDispatcher<CommandSourceStack> dispatcher =
                    session.server.getCommands().getDispatcher();
            CommandSourceStack operator = session.server.createCommandSourceStack();
            List<String> suggestions = dispatcher
                    .getCompletionSuggestions(dispatcher.parse("raureif event start ", operator))
                    .join()
                    .getList()
                    .stream()
                    .map(Suggestion::getText)
                    .sorted()
                    .toList();
            helper.assertValueEqual(
                    suggestions,
                    List.of("blizzard", "early_frost", "hail", "heatwave", "late_frost", "thunderstorm"),
                    "suggestions");
            // Kern's commands are still there next to ours.
            for (String command : List.of("raureif season", "raureif climate", "raureif event")) {
                helper.assertTrue(isAllowed(dispatcher, command, operator), command + " for operators");
                helper.assertFalse(isAllowed(dispatcher, command, operator.withPermission(1)), command + " for others");
            }
        }
        helper.succeed();
    }

    private static boolean isAllowed(
            CommandDispatcher<CommandSourceStack> dispatcher, String command, CommandSourceStack source) {
        try {
            dispatcher.execute(command, source.withSuppressedOutput());
            return true;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    /**
     * A new world can start in any season, and its players need the same time to prepare. On a server that nobody has joined
     * yet, the start can still move after the first plan.
     */
    @GameTest(template = TEMPLATE)
    public static void newWorldIsPeacefulInEverySeason(GameTestHelper helper) {
        long[] start = new long[1];
        ClimateApi newWorld = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(),
                new Class<?>[] {ClimateApi.class},
                (proxy, method, arguments) -> method.getName().equals("calendarStart")
                        ? (Object) start[0]
                        : method.invoke(ClimateApi.get(), arguments));
        WeatherSchedules schedules = new WeatherSchedules(newWorld);
        for (String season : List.of("spring", "summer", "fall", "winter")) {
            start[0] = 0;
            try (Session session = new Session(helper)) {
                session.setDate(season, 2);
                List<PlannedEvent> old =
                        List.copyOf(schedules.current(session.level).orElseThrow().events());
                helper.assertValueEqual(old, session.freshPlan(0).events(), "in an old world, " + season);
                start[0] = session.time();
                List<PlannedEvent> planned =
                        List.copyOf(schedules.current(session.level).orElseThrow().events());
                helper.assertValueEqual(
                        planned, session.freshPlan(start[0]).events(), "in a new world, " + season);
                helper.assertTrue(
                        planned.stream()
                                .noneMatch(event -> event.type().isHarmful() && event.start() < start[0] + 4 * DAY),
                        "in the first four days, " + season);

                // Snow that falls where nobody is comes from the same plan.
                SeasonSchedule now = schedules.current(session.level).orElseThrow();
                schedules
                        .planned(session.level, 12)
                        .visit(now.start(), now.end(), (from, to, night, falling) -> helper.assertValueEqual(
                                falling == Falling.HEAVY,
                                planned.stream()
                                        .anyMatch(event -> event.type() == WeatherEvent.BLIZZARD
                                                && event.start() <= from
                                                && to <= event.end()),
                                "a blizzard for distant places at " + from));

                // The start is saved with the plan, and a plan for the same start is kept as it is.
                WeatherData data = WeatherData.of(session.level.getDataStorage());
                CompoundTag saved = data.save(new CompoundTag(), session.level.registryAccess());
                helper.assertValueEqual(saved.getLong("calendar_start"), start[0], "saved start, " + season);
                session.install();
                helper.assertTrue(
                        schedules.current(session.level).orElseThrow().events().isEmpty(), "planned again, " + season);
                start[0] = 0;
                helper.assertValueEqual(
                        List.copyOf(schedules.current(session.level).orElseThrow().events()),
                        old,
                        "planned for the other start, " + season);
            }
        }
        helper.succeed();
    }

    /** Files from before there was a start have none, which is the same as the first day of spring. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void planIsOnlyKeptForTheSameStart(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            PlannedEvent own = session.event(WeatherEvent.LATE_FROST, 5_000, 24_000);
            session.install(own);
            session.restart(data -> data.remove("calendar_start"));
            session.step(1);
            helper.assertValueEqual(List.copyOf(session.schedule().events()), List.of(own), "without a start");
            session.restart(data -> data.putLong("calendar_start", 18 * DAY));
            session.step(1);
            helper.assertFalse(session.schedule().events().equals(List.of(own)), "for another start");
            List<PlannedEvent> fresh = List.copyOf(session.schedule().events());
            session.restart();
            session.step(1);
            helper.assertValueEqual(List.copyOf(session.schedule().events()), fresh, "after a restart");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            session.setDate("summer", 3);
            session.install(session.hail(0));
            session.setDate("winter", 3);
            WeatherData data = WeatherData.of(session.level.getDataStorage());
            List<PlannedEvent> before = session.savedEvents();
            data.setDirty(false);
            WeatherSchedules off = new WeatherSchedules(switchedOff);
            off.onServerTick(new ServerTickEvent.Post(() -> true, session.server));
            helper.assertTrue(off.current(session.level).isEmpty(), "plan while off");
            helper.assertFalse(data.isDirty(), "nothing may be saved while off");
            helper.assertValueEqual(session.savedEvents(), before, "saved plan while off");
            // The same with the real climate, to prove that the checks above can fail.
            session.tick(1);
            helper.assertTrue(data.isDirty(), "a new plan while on");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) throws IOException {
        List<String> keys = new ArrayList<>();
        for (WeatherEvent type : WeatherEvent.values()) {
            keys.add("weather_event.raureif_wetter." + type.id());
        }
        for (Phase phase : List.of(Phase.PLANNED, Phase.ANNOUNCED, Phase.ACTIVE)) {
            keys.add(PREFIX + "phase." + phase.name().toLowerCase(Locale.ROOT));
        }
        for (String name : List.of(
                "list", "none", "more", "minutes", "hours", "started", "removed", "stopped", "nothing_to_stop", "switched_off",
                "cancelled", "no_weather")) {
            keys.add(PREFIX + name);
        }
        for (String setting : List.of(
                "warningMinutes", "maxLateFrosts", "maxEarlyFrosts", "maxHeatwaves", "maxBlizzards", "maxHail",
                "maxThunderstorms")) {
            keys.add("raureif_wetter.configuration." + setting);
            keys.add("raureif_wetter.configuration." + setting + ".tooltip");
        }
        keys.add("raureif_wetter.configuration.events");
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                for (String key : keys) {
                    helper.assertTrue(texts.has(key), key + " in " + language);
                }
                // The number is part of the text, so it must follow when the usual length changes.
                for (String limit : List.of("maxHeatwaves", "maxBlizzards", "maxHail", "maxThunderstorms")) {
                    helper.assertTrue(
                            texts.get("raureif_wetter.configuration." + limit + ".tooltip")
                                    .getAsString()
                                    .contains(" " + WeatherEvent.USUAL_SEASON + " "),
                            limit + " must name the length it is for in " + language);
                }
            }
        }
        helper.succeed();
    }

    private static Component name(String id) {
        return Component.translatable("weather_event.raureif_wetter." + id);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /**
     * A calendar that runs without players, with 12 days per season and default settings, whatever the config files
     * say, and without a plan for the current season. On close, also after a failure, it undoes all changes.
     */
    private static final class Session implements AutoCloseable {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final ServerLevel nether;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            nether = server.getLevel(Level.NETHER);
            Runnable day = KernCalendar.rememberDay(level);
            long dayTime = level.getDayTime();
            WeatherData data = WeatherData.of(level.getDataStorage());
            SeasonSchedule schedule = data.schedule();
            long calendarStart = data.calendarStart();
            // Kern notices the end of a frost at the end of a tick. Runs last.
            restore.push(() -> EventHooks.fireServerTickPost(() -> true, server));
            restore.push(() -> {
                day.run();
                KernCalendar.setDayTime(level, dayTime);
                data.setCalendarStart(calendarStart);
                if (schedule != null) {
                    data.setSchedule(schedule);
                }
            });
            // The world is kept between runs, and so is a plan that an older version has made. This one never fits.
            data.setSchedule(new SeasonSchedule(0, 1, List.of()));
            override(KernCalendar.setting("calendar.seasonLengthDays"), 12);
            override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
            override(WetterConfig.WARNING_MINUTES, 2);
            WetterConfig.MAXIMUM.forEach((type, setting) -> override(setting, setting.getDefault()));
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
                            server.createCommandSourceStack().withSuppressedOutput(), "raureif season set " + arguments);
        }

        /** The server of the tests keeps the sky clear, which would call off a blizzard. */
        void allowRain() {
            ServerLevelData data = (ServerLevelData) level.getLevelData();
            int clear = data.getClearWeatherTime();
            int rain = data.getRainTime();
            int thunder = data.getThunderTime();
            boolean raining = data.isRaining();
            boolean thundering = data.isThundering();
            GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            boolean cycle = rule.get();
            restore.push(() -> {
                level.setWeatherParameters(clear, rain, raining, thundering);
                data.setThunderTime(thunder);
                rule.set(cycle, server);
            });
            rule.set(true, server);
            level.setWeatherParameters(0, 0, false, false);
            tick(1);
        }

        /** Fires the end of server ticks, which is when the calendar moves on. */
        void tick(int count) {
            for (int i = 0; i < count; i++) {
                EventHooks.fireServerTickPost(() -> true, server);
            }
        }

        long time() {
            return ClimateApi.get().calendarTime(level);
        }

        /** Hail of 3000 ticks, with the warning after some ticks. */
        PlannedEvent hail(int ticksUntilWarning) {
            long warning = time() + ticksUntilWarning;
            return new PlannedEvent(
                    WeatherEvent.HAIL, warning, warning + WARNING, warning + WARNING + 3_000, ticksUntilWarning == 0);
        }

        /** Replaces the plan of the current season. */
        WeatherData install(PlannedEvent... events) {
            WeatherData data = WeatherData.of(level.getDataStorage());
            data.setSchedule(new SeasonSchedule(time() / (12 * DAY), 12, List.of(events)));
            return data;
        }

        SeasonSchedule freshPlan() {
            return freshPlan(0);
        }

        /** @param calendarStart when the world has started */
        SeasonSchedule freshPlan(long calendarStart) {
            SeasonInfo date = ClimateApi.get().season(level);
            return SeasonPlanner.plan(
                    level.getSeed(),
                    "minecraft:overworld",
                    (date.year() - 1) * 4 + date.season().ordinal(),
                    date.seasonLength(),
                    calendarStart,
                    WARNING,
                    WeatherEvent::defaultMaximum);
        }

        /** Without bringing the plan up to date. */
        List<PlannedEvent> savedEvents() {
            return List.copyOf(WeatherData.of(level.getDataStorage()).schedule().events());
        }

        List<PlannedEvent> events() {
            return List.copyOf(WeatherSchedules.INSTANCE.current(level).orElseThrow().events());
        }

        void assertPhase(Phase expected, String name) {
            helper.assertValueEqual(savedEvents().get(0).phase(time()), expected, "phase " + name);
        }

        CompoundTag save(WeatherData data) {
            return data.save(new CompoundTag(), level.registryAccess());
        }

        /** Loads a file through the storage of the game, from a folder of its own that is deleted afterwards. */
        WeatherData load(Consumer<Path> write) throws IOException {
            Path folder = server.getWorldPath(LevelResource.ROOT).resolve("raureif_wetter_gametest");
            Path file = folder.resolve(WeatherData.FILE + ".dat");
            Files.createDirectory(folder);
            try {
                write.accept(file);
                return WeatherData.of(
                        new DimensionDataStorage(folder.toFile(), server.getFixerUpper(), level.registryAccess()));
            } finally {
                IOUtilities.waitUntilIOWorkerComplete(); // it still looks into the folder
                Files.deleteIfExists(file);
                Files.delete(folder);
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
                            server.createCommandSourceStack().withSource(console).withLevel(where), "raureif " + command);
            return answers;
        }

        void assertCommand(ServerLevel where, String command, Component... expected) {
            // Errors are packed into another component and coloured, so this compares the text.
            helper.assertValueEqual(
                    run(where, command).stream().map(Component::getString).toList(),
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
