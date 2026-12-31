package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.api.SeasonChangedEvent;
import io.github.astraljaeger.raureif.kern.application.ConditionService;
import io.github.astraljaeger.raureif.kern.application.DimensionConditions;
import io.github.astraljaeger.raureif.kern.application.PlaceConditions;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.github.astraljaeger.raureif.kern.platform.TestConditions.TestCondition;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Each test runs within one tick of the server, and lets weather and conditions tick in a loop instead. So the weather
 * never changes for other tests. Changes are undone through {@link Session}.
 */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class ConditionGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "conditions";
    private static final TestCondition WARM = TestConditions.WARM;
    private static final TestCondition COLD = TestConditions.COLD;

    private ConditionGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void vanillaWeatherStartsAndEnds(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.assertConditions(session.level);
            session.run("weather thunder 10000");
            session.tickWeather(200);
            session.assertEvents("20 start rain in overworld", "95 start thunder in overworld");
            session.assertConditions(session.level, ClimateApi.RAIN, ClimateApi.THUNDER);

            session.run("weather clear 10000");
            session.tickWeather(200);
            session.assertEvents("6 end thunder in overworld", "81 end rain in overworld");
            session.assertConditions(session.level);

            session.run("weather rain 10000");
            session.tickWeather(200);
            session.assertEvents("20 start rain in overworld");
            // What the game does when all players have slept.
            session.level.resetWeatherCycle();
            session.tickWeather(200);
            session.assertEvents("81 end rain in overworld");
        }
        helper.succeed();
    }

    /** The game leaves the rain on in these dimensions if the world was loaded while it rained. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dimensionsWithoutWeatherHaveNoRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (ServerLevel level : List.of(session.nether, session.server.getLevel(Level.END))) {
                float before = level.getRainLevel(1f);
                level.setRainLevel(1f);
                try {
                    helper.assertTrue(level.isRaining(), "the test needs the rain of the game");
                    session.tick();
                    session.assertConditions(level);
                } finally {
                    level.setRainLevel(before);
                }
            }
            session.assertEvents();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void placeConditionsAreOnlyActiveInPlaces(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (Session session = new Session(helper)) {
            BlockPos pos = session.pos;
            helper.assertFalse(climate.isActiveAt(session.level, pos, TestConditions.PLACE), "at first");
            TestConditions.place = pos;
            session.tick();
            helper.assertTrue(climate.isActiveAt(session.level, pos, TestConditions.PLACE), "in the place");
            helper.assertFalse(climate.isActiveAt(session.level, pos.above(), TestConditions.PLACE), "above it");
            session.assertConditions(session.level); // not one of the dimension
            session.assertEvents();

            WARM.start(12f);
            session.tick();
            helper.assertTrue(climate.isActiveAt(session.level, pos.above(), WARM.id), "a condition of the dimension");
            helper.assertFalse(climate.isActiveAt(session.nether, pos, WARM.id), "in another dimension");
            ResourceLocation unknown = ResourceLocation.fromNamespaceAndPath("not_installed", "fog");
            helper.assertFalse(climate.isActiveAt(session.level, pos, unknown), "unknown");

            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            for (ResourceLocation id : List.of(TestConditions.PLACE, WARM.id)) {
                helper.assertFalse(climate.isActiveAt(session.level, pos, id), "while Raureif is off: " + id);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void brokenPlaceConditionsAreNotAskedAgain(GameTestHelper helper) {
        PlaceConditions conditions = new PlaceConditions();
        ResourceLocation broken = ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_broken");
        ResourceLocation works = ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_works");
        int[] asked = new int[1];
        conditions.register(broken, (level, pos) -> {
            asked[0]++;
            throw new NoSuchMethodError("on purpose, for a test");
        });
        conditions.register(works, (level, pos) -> true);
        for (int i = 0; i < 3; i++) {
            helper.assertFalse(conditions.isActive(helper.getLevel(), BlockPos.ZERO, broken), "broken");
            helper.assertTrue(conditions.isActive(helper.getLevel(), BlockPos.ZERO, works), "the other one");
        }
        helper.assertValueEqual(asked[0], 1, "questions to the broken one");
        try {
            conditions.register(works, (level, pos) -> false);
        } catch (IllegalArgumentException e) {
            helper.assertTrue(conditions.isActive(helper.getLevel(), BlockPos.ZERO, works), "the first one stays");
            helper.succeed();
            return;
        }
        helper.fail("The same ID was accepted twice");
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void conditionsBringTheirTemperature(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            float before = session.temperature();
            WARM.start(12f);
            helper.assertValueEqual(session.temperature(), before, "temperature before Kern has noticed it");
            session.tick();
            session.assertConditions(session.level, WARM.id);
            session.assertTemperature(before + 12f, "while it is warm");
            COLD.start(-10f);
            session.tick();
            session.assertConditions(session.level, WARM.id, COLD.id);
            session.assertTemperature(before + 2f, "both");
            float byDay = ClimateApi.get().dayTemperature(session.level, session.pos);
            long time = session.level.getDayTime() % 24_000;
            float now = time >= 13_000 && time < 23_000 ? byDay - 6 : byDay;
            helper.assertTrue(
                    Math.abs(now - session.temperature()) < 0.01f, "conditions also count for the temperature by day");
            WARM.reset();
            session.assertConditions(session.level, WARM.id, COLD.id);
            session.assertTemperature(before - 10f, "already over, but Kern has not noticed it");
            session.tick();
            session.assertTemperature(before - 10f, "while it is cold");
            COLD.reset();
            session.tick();
            session.assertConditions(session.level);
            helper.assertValueEqual(session.temperature(), before, "temperature afterwards");
            session.assertEvents(
                    "0 start gametest_warm in overworld",
                    "0 start gametest_cold in overworld",
                    "0 end gametest_warm in overworld",
                    "0 end gametest_cold in overworld");
        }
        helper.succeed();
    }

    /** For modifiers that take away a part of one condition, such as smoke in a frost. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void offsetOfOneCondition(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ClimateApi climate = ClimateApi.get();
            WARM.start(12f);
            COLD.start(-10f);
            helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, WARM.id), 0f, "before Kern has noticed it");
            session.tick();
            helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, WARM.id), 12f, "warm");
            helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, COLD.id), -10f, "cold");
            helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, ClimateApi.RAIN), 0f, "no rain");
            helper.assertValueEqual(
                    climate.conditionOffset(session.level, session.pos, ResourceLocation.parse("yourmod:nothing")), 0f, "unknown");
            WARM.reset();
            helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, WARM.id), 0f, "already over");
            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            try {
                helper.assertValueEqual(climate.conditionOffset(session.level, session.pos, COLD.id), 0f, "switched off");
            } finally {
                OtherSeasonMods.setInstalled(List.of());
            }
        }
        helper.succeed();
    }

    /** A mod can change its plan when a new season starts, and its condition follows in the same tick. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eventsComeInOrder(GameTestHelper helper) {
        List<Set<ResourceLocation>> seen = new ArrayList<>();
        try (Session session = new Session(helper)) {
            Consumer<SeasonChangedEvent> newSeason = event -> {
                WARM.reset();
                COLD.behaviour = level -> level == session.level || level == session.nether;
            };
            // Already in the first event, the state must be new everywhere, also in a dimension whose turn comes later.
            Consumer<ConditionChangedEvent> look = event -> {
                seen.add(ClimateApi.get().conditions(session.level));
                seen.add(ClimateApi.get().conditions(session.nether));
            };
            WARM.start(0f);
            session.tick();
            session.moveToEndOf(Season.SPRING);
            session.assertEvents("0 start gametest_warm in overworld");
            session.listen(SeasonChangedEvent.class, newSeason);
            session.listen(ConditionChangedEvent.class, look);
            session.tick();
            session.assertEvents(
                    "0 season SUMMER",
                    "0 day 1",
                    "0 end gametest_warm in overworld",
                    "0 start gametest_cold in overworld",
                    "0 start gametest_cold in the_nether");
            helper.assertValueEqual(seen.size(), 6, "states during the three events");
            helper.assertValueEqual(Set.copyOf(seen), Set.of(Set.of(COLD.id)), "state during all events");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dimensionsAreIndependent(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            WARM.behaviour = level -> level == session.nether;
            session.tick();
            session.assertConditions(session.level);
            session.assertConditions(session.nether, WARM.id);
            session.assertEvents("0 start gametest_warm in the_nether");
        }
        helper.succeed();
    }

    /** A dimension that is loaded has no state yet, which is the same as after dropping it. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingIsKeptOverARestart(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            WARM.start(12f);
            session.level.setRainLevel(1f);
            session.tick();
            session.assertEvents("0 start rain in overworld", "0 start gametest_warm in overworld");
            CompoundTag saved = session.level.serializeAttachments(session.level.registryAccess());
            helper.assertTrue(
                    saved == null || !saved.contains(KernMod.DIMENSION_CONDITIONS.getId().toString()),
                    "conditions must not be saved");

            session.dropState();
            session.assertConditions(session.level, ClimateApi.RAIN, WARM.id);
            session.tick();
            session.assertEvents();

            // Without the mod that added it, or with its event over.
            session.dropState();
            WARM.reset();
            session.tick();
            session.assertConditions(session.level, ClimateApi.RAIN);
            session.assertEvents();
            session.level.setRainLevel(0f);
            session.tick();
            session.assertEvents("0 end rain in overworld");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void brokenConditionIsSwitchedOff(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            float before = session.temperature();
            for (Throwable error : List.of(
                    new IllegalStateException("Thrown on purpose by a test"),
                    new AssertionError("Thrown on purpose by a test"))) {
                WARM.start(12f);
                COLD.start(-10f);
                session.dropState();
                session.tick();
                WARM.behaviour = level -> {
                    if (level == session.level) {
                        throwUnchecked(error);
                    }
                    return level == session.nether;
                };
                WARM.timesAsked = 0;
                for (int i = 0; i < 100; i++) {
                    session.tick();
                }
                session.assertEvents("0 end gametest_warm in overworld", "0 start gametest_warm in the_nether");
                session.assertConditions(session.level, COLD.id);
                session.assertConditions(session.nether, WARM.id);
                session.assertTemperature(before - 10f, "only the other condition");
                int others = 100 * ((int) session.dimensions() - 1);
                helper.assertValueEqual(WARM.timesAsked, others + 1, "times asked");
            }

            // The same for its temperature. A class that is missing is a typical problem between mods.
            for (Throwable error : List.of(
                    new IllegalStateException("Thrown on purpose by a test"),
                    new NoClassDefFoundError("Thrown on purpose by a test"),
                    new AssertionError("Thrown on purpose by a test"),
                    new StackOverflowError("Thrown on purpose by a test"))) {
                WARM.reset();
                COLD.start(-10f);
                session.dropState();
                session.tick();
                COLD.behaviour = brokenOffset(error);
                session.assertTemperature(before, "without the broken temperature");
                session.assertTemperature(before, "without the broken temperature, second query");
                session.tick();
                session.assertEvents("0 end gametest_cold in overworld");
            }

            COLD.start(-10f);
            session.tick();
            session.assertConditions(session.level);
            session.dropState();
            session.assertConditions(session.level, COLD.id);

            // The game itself is in trouble then, so this must not be hidden.
            Error fatal = new InternalError("Thrown on purpose by a test");
            COLD.behaviour = brokenOffset(fatal);
            try {
                session.temperature();
                helper.fail("a fatal error must get through");
            } catch (InternalError e) {
                helper.assertTrue(e == fatal, "the same error must get through");
            }
            session.tick();
            session.assertConditions(session.level, COLD.id);
        }
        helper.succeed();
    }

    /** What Hitze needs to know, and nothing else. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyDangerousConditionsAreReported(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            float before = session.temperature();
            session.assertDangerous(0f, "without conditions");
            session.level.setRainLevel(1f);
            WARM.start(12f);
            session.tick();
            session.assertDangerous(0f, "usual conditions are not dangerous");
            WARM.start(12f, true);
            session.assertDangerous(12f, "heat");
            COLD.start(-10f);
            session.tick();
            session.assertDangerous(12f, "heat, and a cold that is not dangerous");
            session.assertTemperature(before + 2f, "of both");
            COLD.start(-20f, true);
            session.assertDangerous(-8f, "both");
            helper.assertValueEqual(
                    ClimateApi.get().dangerousOffset(session.nether, session.pos), 0f, "in another dimension");
            WARM.reset();
            COLD.reset();
            session.tick();
            session.assertDangerous(0f, "afterwards");

            // One that fails is switched off, and the other one stays.
            for (Throwable error : List.of(
                    new IllegalStateException("Thrown on purpose by a test"),
                    new AbstractMethodError("Thrown on purpose by a test"))) {
                WARM.start(12f, true);
                COLD.behaviour = new ClimateCondition() {
                    @Override
                    public boolean isActive(ServerLevel level) {
                        return level.dimension() == Level.OVERWORLD;
                    }

                    @Override
                    public float offset(ServerLevel level, BlockPos pos) {
                        return -20f;
                    }

                    @Override
                    public boolean isDangerous() {
                        throwUnchecked(error);
                        return true;
                    }
                };
                session.dropState();
                session.tick();
                session.assertTemperature(before - 8f, "before it is asked about the danger");
                session.assertDangerous(12f, "with a broken condition");
                session.assertTemperature(before + 12f, "after it has failed");
                session.tick();
                session.assertConditions(session.level, ClimateApi.RAIN, WARM.id);
            }

            session.restore.push(() -> OtherSeasonMods.setInstalled(List.of()));
            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            session.assertDangerous(0f, "while Raureif is off");
        }
        helper.succeed();
    }

    private static ClimateCondition brokenOffset(Throwable error) {
        return new ClimateCondition() {
            @Override
            public boolean isActive(ServerLevel level) {
                return level.dimension() == Level.OVERWORLD;
            }

            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                throwUnchecked(error);
                return 0f;
            }
        };
    }

    private static void throwUnchecked(Throwable error) {
        if (error instanceof Error serious) {
            throw serious;
        }
        throw (RuntimeException) error;
    }

    /** Not allowed, but it must not end in an endless loop. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void conditionThatAsksForTheClimateIsHarmless(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            float before = session.temperature();
            WARM.behaviour = new ClimateCondition() {
                @Override
                public boolean isActive(ServerLevel level) {
                    return ClimateApi.get().temperature(level, session.pos) < 100f
                            && !ClimateApi.get().conditions(level).contains(COLD.id);
                }

                @Override
                public float offset(ServerLevel level, BlockPos pos) {
                    return ClimateApi.get().temperature(level, pos) < 100f ? 3f : 0f;
                }
            };
            session.dropState();
            session.assertConditions(session.level, WARM.id);
            session.assertTemperature(before + 3f, "after the first query");
            session.tick();
            session.assertTemperature(before + 3f, "after a tick");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void registrationIsSafe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try {
            ClimateApi.get().registerCondition(ClimateApi.RAIN, ignored -> true);
            helper.fail("an ID that is already taken must be rejected");
        } catch (IllegalArgumentException expected) {
            // as it should be
        }

        // A service of its own, because a condition cannot be removed again.
        Map<ServerLevel, DimensionConditions> states = new HashMap<>();
        List<Event> events = new ArrayList<>();
        ConditionService service = new ConditionService(
                key -> states.computeIfAbsent(key, ignored -> new DimensionConditions()), events::add);
        IntStream.range(0, 1000).parallel().forEach(i -> service.register(testId(i), ignored -> i % 2 == 0));
        helper.assertValueEqual(service.active(level).size(), 500, "active out of 1000 registered in parallel");

        service.register(testId(1000), ignored -> true);
        helper.assertValueEqual(service.active(level).size(), 500, "until the next tick");
        service.tick(List.of(level));
        helper.assertTrue(service.active(level).contains(testId(1000)), "registered later");
        helper.assertValueEqual(events.size(), 1, "events");
        try {
            service.active(level).clear();
            helper.fail("the set must not be modifiable");
        } catch (UnsupportedOperationException expected) {
            // as it should be
        }
        helper.succeed();
    }

    private static ResourceLocation testId(int number) {
        return ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_" + number);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.restore.push(() -> OtherSeasonMods.setInstalled(List.of()));
            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            WARM.start(12f);
            session.level.setRainLevel(1f);
            session.dropState();
            WARM.timesAsked = 0;
            for (int i = 0; i < 10; i++) {
                session.tick();
            }
            session.assertConditions(session.level);
            session.assertTemperature(15f, "while off");
            session.assertEvents();
            helper.assertValueEqual(WARM.timesAsked, 0, "times asked while off");
            helper.assertTrue(
                    session.level.getExistingDataOrNull(KernMod.DIMENSION_CONDITIONS.get()) == null, "state while off");

            OtherSeasonMods.setInstalled(List.of());
            session.assertConditions(session.level, ClimateApi.RAIN, WARM.id);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandShowsConditions(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            helper.assertValueEqual(session.climateCommand().size(), 1, "lines without conditions");
            session.level.setRainLevel(1f);
            WARM.start(0f);
            session.tick();
            List<Component> answer = session.climateCommand();
            helper.assertValueEqual(answer.size(), 2, "lines with conditions");
            Component names = ComponentUtils.formatList(
                    List.of("rain", "gametest_warm"),
                    name -> Component.translatable(
                            "commands.raureif_kern.climate.condition",
                            Component.translatableWithFallback("condition.raureif_kern." + name, "raureif_kern:" + name),
                            "raureif_kern:" + name));
            helper.assertValueEqual(
                    answer.get(1),
                    Component.translatable("commands.raureif_kern.climate.conditions", names),
                    "second line");
            helper.assertValueEqual(
                    names.getString(),
                    "rain (raureif_kern:rain), raureif_kern:gametest_warm (raureif_kern:gametest_warm)",
                    "the IDs that some settings ask for");
        }
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    KernMod.class.getResourceAsStream("/assets/raureif_kern/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                for (ResourceLocation id : List.of(ClimateApi.RAIN, ClimateApi.THUNDER)) {
                    helper.assertTrue(texts.has(id.toLanguageKey("condition")), id + " in " + language);
                }
            }
        }
        helper.succeed();
    }

    /**
     * Clear weather, no conditions and a calendar that stands still, whatever the settings say. Records all events. On
     * close, also after a failure, it undoes all changes.
     */
    private static final class Session implements AutoCloseable {
        private static final Method ADVANCE_WEATHER =
                ObfuscationReflectionHelper.findMethod(ServerLevel.class, "advanceWeatherCycle");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final ServerLevel nether;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private List<String> events = new ArrayList<>();
        private int weatherTick;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            nether = server.getLevel(Level.NETHER);
            pos = helper.absolutePos(BlockPos.ZERO);

            restore.push(this::dropState);
            restore.push(() -> {
                WARM.reset();
                COLD.reset();
                TestConditions.place = null;
                OtherSeasonMods.setInstalled(List.of());
            });
            boolean pause = KernConfig.PAUSE_WHEN_EMPTY.getAsBoolean();
            restore.push(() -> KernConfig.PAUSE_WHEN_EMPTY.set(pause));
            KernConfig.PAUSE_WHEN_EMPTY.set(true);
            restoreWeather();
            level.setWeatherParameters(0, 0, false, false);
            level.setRainLevel(0f);
            level.setThunderLevel(0f);
            dropState();
            tick();

            listen(SeasonChangedEvent.class, event -> record("season " + event.getCurrent().season()));
            listen(DayChangedEvent.class, event -> record("day " + event.getCurrent().dayOfSeason()));
            listen(
                    ConditionChangedEvent.class,
                    event -> record((event.isActive() ? "start " : "end ")
                            + event.getCondition().getPath()
                            + " in "
                            + event.getLevel().dimension().location().getPath()));
        }

        private void restoreWeather() {
            ServerLevelData data = (ServerLevelData) level.getLevelData();
            int clear = data.getClearWeatherTime();
            int rain = data.getRainTime();
            int thunder = data.getThunderTime();
            boolean raining = data.isRaining();
            boolean thundering = data.isThundering();
            float rainLevel = level.getRainLevel(1f);
            // The getter would multiply it with the rain.
            float thunderLevel = ObfuscationReflectionHelper.getPrivateValue(Level.class, level, "thunderLevel");
            restore.push(() -> {
                level.setWeatherParameters(clear, rain, raining, thundering);
                data.setThunderTime(thunder);
                level.setRainLevel(rainLevel);
                level.setThunderLevel(thunderLevel);
            });
        }

        <T extends Event> void listen(Class<T> type, Consumer<T> listener) {
            NeoForge.EVENT_BUS.addListener(type, listener);
            restore.push(() -> NeoForge.EVENT_BUS.unregister(listener));
        }

        private void record(String event) {
            events.add(weatherTick + " " + event);
        }

        /** The end of a server tick. */
        void tick() {
            EventHooks.fireServerTickPost(() -> true, server);
        }

        /** Runs the weather code of the game, followed by the end of the server tick. */
        void tickWeather(int ticks) {
            for (int i = 1; i <= ticks; i++) {
                weatherTick = i;
                try {
                    ADVANCE_WEATHER.invoke(level);
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new IllegalStateException(e);
                }
                tick();
            }
            weatherTick = 0;
        }

        /** Like closing and loading all dimensions. */
        void dropState() {
            server.getAllLevels().forEach(each -> each.removeData(KernMod.DIMENSION_CONDITIONS));
            ClimateApiImpl.forget();
        }

        long dimensions() {
            long count = 0;
            for (ServerLevel ignored : server.getAllLevels()) {
                count++;
            }
            return count;
        }

        /** One tick before the next season, with a calendar that runs without players. */
        void moveToEndOf(Season season) {
            WorldCalendar calendar = CalendarData.of(server).calendar();
            int length = KernConfig.SEASON_LENGTH.getAsInt();
            long previousTicks = calendar.elapsedTicks();
            restore.push(() -> {
                calendar.moveTo(new WorldCalendar(previousTicks).date(length));
                while (calendar.elapsedTicks() < previousTicks) {
                    calendar.advance();
                }
            });
            calendar.moveTo(new CalendarDate(1, season, length, length));
            for (int i = 1; i < WorldCalendar.TICKS_PER_DAY; i++) {
                calendar.advance();
            }
            KernConfig.PAUSE_WHEN_EMPTY.set(false);
        }

        void run(String command) {
            server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        }

        List<Component> climateCommand() {
            List<Component> answers = new ArrayList<>();
            CommandSource listener = new CommandSource() {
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
                            server.createCommandSourceStack().withSource(listener).withLevel(level),
                            "raureif climate " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
            return answers;
        }

        float temperature() {
            return ClimateApi.get().temperature(level, pos);
        }

        void assertTemperature(float expected, String name) {
            float actual = temperature();
            helper.assertTrue(
                    Math.abs(actual - expected) < 1e-3f, "temperature " + name + ": " + actual + ", not " + expected);
        }

        void assertDangerous(float expected, String name) {
            float actual = ClimateApi.get().dangerousOffset(level, pos);
            helper.assertTrue(
                    Math.abs(actual - expected) < 1e-3f, "danger " + name + ": " + actual + ", not " + expected);
        }

        void assertConditions(ServerLevel where, ResourceLocation... expected) {
            helper.assertValueEqual(
                    List.copyOf(ClimateApi.get().conditions(where)),
                    List.of(expected),
                    "conditions in " + where.dimension().location());
        }

        List<String> receivedEvents() {
            List<String> received = events;
            events = new ArrayList<>();
            return received;
        }

        void assertEvents(String... expected) {
            helper.assertValueEqual(receivedEvents(), List.of(expected), "events");
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
