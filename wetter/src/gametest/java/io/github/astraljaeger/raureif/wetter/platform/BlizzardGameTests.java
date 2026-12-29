package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a blizzard does, with the real temperatures. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class BlizzardGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "blizzard";
    private static final int LASTS = 20_000;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();

    private BlizzardGameTests() {}

    private static EventSession winter(GameTestHelper helper, ResourceKey<Biome> biome) {
        EventSession session = new EventSession(helper);
        TestClimate.fix(null);
        session.setBiome(biome);
        session.setDate("winter", 19);
        return session;
    }

    private static void begin(EventSession session) {
        begin(session, true);
    }

    /**
     * Kern asks before the snow begins, so the cold comes one tick later.
     *
     * @param snows whether anything ever falls in this biome
     */
    private static void begin(EventSession session, boolean snows) {
        session.begin(WeatherEvent.BLIZZARD, LASTS);
        session.step(20);
        session.helper.assertTrue(session.level.isRaining(), "it must snow");
        if (snows) {
            assertBlizzard(session, true, "at the start");
        }
    }

    private static void assertBlizzard(EventSession session, boolean expected, String when) {
        ClimateApi climate = ClimateApi.get();
        BlockPos pos = session.at(8, 0, 8);
        float cold = climate.dayTemperature(session.level, pos)
                - climate.usualDayTemperature(session.level, pos, session.time());
        GameTestHelper helper = session.helper;
        helper.assertTrue(Math.abs(cold - (expected ? -10 : 0)) < 0.001, "cold " + when + ": " + cold);
        float danger = climate.dangerousOffset(session.level, pos);
        helper.assertTrue(Math.abs(danger - (expected ? -10 : 0)) < 0.001, "danger " + when + ": " + danger);
        helper.assertValueEqual(climate.conditions(session.level).contains(Blizzard.ID), expected, "condition " + when);
        var notice = WeatherSchedules.INSTANCE.notice(session.level);
        helper.assertValueEqual(
                notice != null && notice.isRunning(session.level.getGameTime()), expected, "fog and icon " + when);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void blizzardIsADangerousConditionOfKern(GameTestHelper helper) {
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            List<String> changes = new ArrayList<>();
            session.listen(ConditionChangedEvent.class, event -> {
                if (event.getLevel() == session.level && event.getCondition().equals(Blizzard.ID)) {
                    changes.add(event.isActive() + " " + (session.time() % EventSession.DAY));
                }
            });
            session.install(session.event(WeatherEvent.BLIZZARD, 1, 1_000));
            session.step(EventSession.WARNING);
            assertBlizzard(session, false, "during the warning");
            helper.assertFalse(session.level.getLevelData().isRaining(), "snow during the warning");
            session.step(2);
            assertBlizzard(session, true, "at the start");
            helper.assertTrue(session.level.getLevelData().isRaining(), "it must snow");
            helper.assertFalse(session.level.getLevelData().isThundering(), "a blizzard has no thunder");
            session.step(500);
            session.restart();
            session.step(1);
            assertBlizzard(session, true, "after a restart");
            session.step(497);
            assertBlizzard(session, true, "in the last tick");
            session.step(1);
            assertBlizzard(session, false, "at the end");
            helper.assertFalse(session.level.getLevelData().isRaining(), "snow after the end");
            session.step(100);
            long start = 1 + EventSession.WARNING;
            helper.assertValueEqual(
                    changes, List.of("true " + (start + 1), "false " + (start + 1_000)), "changes");
        }
        helper.succeed();
    }

    /** Nobody must freeze under a clear sky, whatever has cleared it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyExistsWhileItIsInTheSky(GameTestHelper helper) {
        Map<String, Consumer<EventSession>> reasons = Map.of(
                "/weather clear", session -> session.run("weather clear 1000000"),
                "rain.enabled", session -> session.override(WetterConfig.RAIN, false),
                "maxBlizzards", session -> session.override(WetterConfig.MAXIMUM.get(WeatherEvent.BLIZZARD), 0),
                "sleeping", session -> session.level.resetWeatherCycle(),
                "/raureif event stop", session -> session.run("raureif event stop"),
                "doWeatherCycle", session -> session.rule(GameRules.RULE_WEATHER_CYCLE, false),
                "another event", session -> session.run("raureif event start late_frost"),
                "another season", session -> session.setDate("spring", 14));
        reasons.forEach((name, reason) -> {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                begin(session);
                reason.accept(session);
                session.step(1);
                boolean frost = name.equals("another event");
                helper.assertFalse(
                        ClimateApi.get().conditions(session.level).contains(Blizzard.ID), "right after " + name);
                session.step(2_000);
                if (!frost) {
                    assertBlizzard(session, false, "later after " + name);
                }
                // In other seasons, there is rain of its own.
                if (!Set.of("doWeatherCycle", "rain.enabled", "another season").contains(name)) {
                    helper.assertFalse(session.level.getLevelData().isRaining(), "snow after " + name);
                }
            }
        });
        // It never comes back, because players who see a clear sky believe that they are safe.
        List<Consumer<EventSession>> pauses = List.of(
                session -> {
                    session.run("weather clear 600");
                    session.step(700);
                },
                session -> {
                    session.rule(GameRules.RULE_WEATHER_CYCLE, false);
                    session.step(10);
                    session.rule(GameRules.RULE_WEATHER_CYCLE, true);
                });
        for (Consumer<EventSession> pause : pauses) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                begin(session);
                session.run("weather rain 600");
                session.step(700);
                assertBlizzard(session, true, "after the same weather by command");
                pause.accept(session);
                for (int i = 0; i < 10; i++) {
                    session.step(200);
                    assertBlizzard(session, false, "after a pause");
                }
            }
        }
        helper.succeed();
    }

    /** With a game rule that keeps the snow falling, no warning is possible, so nothing dangerous may begin. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void neverBeginsWithoutAWarning(GameTestHelper helper) {
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            session.level.setWeatherParameters(0, 100_000, true, false);
            session.step(1);
            session.rule(GameRules.RULE_WEATHER_CYCLE, false);
            session.install(session.event(WeatherEvent.BLIZZARD, 10, LASTS));
            session.step(20);
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) == null, "no warning");
            session.step(EventSession.WARNING + 100);
            helper.assertTrue(session.level.getLevelData().isRaining(), "the test needs snow");
            assertBlizzard(session, false, "without a warning");
        }
        // Clear weather by command that lasts longer than the blizzard, and weather that does not keep it away.
        for (String command : List.of("weather clear 1000000", "weather rain 1000000", "weather thunder 1000000")) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                session.run(command);
                session.install(session.event(WeatherEvent.BLIZZARD, 10, LASTS));
                session.step(20);
                boolean clear = command.contains("clear");
                helper.assertValueEqual(
                        WeatherSchedules.INSTANCE.notice(session.level) == null, clear, "no warning after " + command);
                session.step(EventSession.WARNING);
                assertBlizzard(session, !clear, "after " + command);
                if (clear) {
                    session.run("weather rain 1000000");
                    session.step(100);
                    helper.assertTrue(session.level.isRaining(), "the test needs snow");
                    assertBlizzard(session, false, "when it snows later");
                }
            }
        }
        // What has kept the warning away can end shortly before the start, or later.
        for (int ticks : new int[] {1_000, EventSession.WARNING - 1, EventSession.WARNING + 1_000}) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                session.rule(GameRules.RULE_WEATHER_CYCLE, false);
                session.install(session.event(WeatherEvent.BLIZZARD, 10, LASTS));
                session.step(10 + ticks);
                session.rule(GameRules.RULE_WEATHER_CYCLE, true);
                session.step(100);
                helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) == null, "a warning too late");
                session.step(3_000);
                assertBlizzard(session, false, "with the rule on after " + ticks + " ticks");
            }
        }
        // Clear weather that ends after the start: a warning would be a false alarm.
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            session.run("weather clear " + (EventSession.WARNING + 1_000));
            session.install(session.event(WeatherEvent.BLIZZARD, 10, LASTS));
            for (int i = 0; i < 50; i++) {
                session.step(100);
                helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) == null, "a false alarm");
            }
        }
        // Clear weather that ends in time leaves the warning and the blizzard as they are.
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            session.run("weather clear 1000");
            session.install(session.event(WeatherEvent.BLIZZARD, 10, LASTS));
            session.step(20);
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) != null, "a warning in clear weather");
            session.step(EventSession.WARNING);
            assertBlizzard(session, true, "after clear weather that has ended in time");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void switchedOffMeansNoBlizzard(GameTestHelper helper) {
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            helper.assertTrue(freshWinterHasBlizzard(session), "every winter has some by default");
            for (boolean rain : new boolean[] {true, false}) {
                session.override(WetterConfig.MAXIMUM.get(WeatherEvent.BLIZZARD), rain ? 0 : 9);
                session.override(WetterConfig.RAIN, rain);
                helper.assertFalse(freshWinterHasBlizzard(session), "in a new plan");
                helper.assertValueEqual(
                        session.run("raureif event start blizzard"),
                        List.of(Component.translatable(
                                        "commands.raureif_wetter.event.switched_off",
                                        EventTexts.name(WeatherEvent.BLIZZARD))
                                .getString()),
                        "answer to the command");
                session.step(2);
                assertBlizzard(session, false, "after the command");
            }
        }
        helper.succeed();
    }

    /** It would be called off at once, so nothing else must be lost for it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandRefusesABlizzardThatCannotCome(GameTestHelper helper) {
        List<Consumer<EventSession>> reasons = List.of(
                session -> session.run("weather clear 1000000"),
                session -> session.rule(GameRules.RULE_WEATHER_CYCLE, false));
        for (Consumer<EventSession> reason : reasons) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                session.begin(WeatherEvent.HEATWAVE, LASTS);
                reason.accept(session);
                List<PlannedEvent> plan = List.copyOf(session.schedule().events());
                helper.assertValueEqual(
                        session.run("raureif event start blizzard"),
                        List.of(Component.translatable(
                                        "commands.raureif_wetter.event.sky_held", EventTexts.name(WeatherEvent.BLIZZARD))
                                .getString()),
                        "answer to the command");
                helper.assertValueEqual(List.copyOf(session.schedule().events()), plan, "plan after the command");
                session.step(2);
                helper.assertTrue(ClimateApi.get().conditions(session.level).contains(Heatwave.ID), "the heatwave goes on");
            }
        }
        helper.succeed();
    }

    private static boolean freshWinterHasBlizzard(EventSession session) {
        session.level.getDataStorage().set(WeatherData.FILE, new WeatherData());
        session.step(1);
        return session.schedule().events().stream().anyMatch(event -> event.type() == WeatherEvent.BLIZZARD);
    }

    /** What stays in the world if Wetter is removed now: snowfall of the game, which it ends in time. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingIsLeftWithoutWetter(GameTestHelper helper) {
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            begin(session);
            CompoundTag saved = new CompoundTag();
            for (ServerLevel level : session.server.getAllLevels()) {
                Map<String, SavedData> all = ObfuscationReflectionHelper.getPrivateValue(
                        DimensionDataStorage.class, level.getDataStorage(), "cache");
                all.forEach((name, data) -> {
                    if (data != null && !name.startsWith("raureif_wetter")) {
                        saved.put(
                                level.dimension().location() + " " + name,
                                data.save(new CompoundTag(), level.registryAccess()));
                    }
                });
            }
            helper.assertTrue(saved.toString().contains("raureif_kern"), "the test needs the data of Kern");
            helper.assertFalse(saved.toString().contains("blizzard"), "saved outside of Wetter: " + saved);
            ServerLevelData game = (ServerLevelData) session.level.getLevelData();
            helper.assertTrue(
                    game.isRaining() && game.getRainTime() > 1 && game.getRainTime() <= LASTS + 1,
                    "ticks until the game ends the snow: " + game.getRainTime());
            helper.assertFalse(game.isThundering(), "thunder");
        }
        helper.succeed();
    }

    /** Biomes where nothing ever falls. */
    private static final List<ResourceKey<Biome>> DRY =
            List.of(Biomes.DESERT, Biomes.SAVANNA, Biomes.BADLANDS, Biomes.THE_VOID);

    /** Players there are still warned, because they can go somewhere else. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingHappensWhereNothingEverFalls(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        List<ResourceKey<Biome>> biomes = new ArrayList<>(DRY);
        biomes.add(Biomes.PLAINS); // the same as the void, to prove that the checks can fail
        for (ResourceKey<Biome> biome : biomes) {
            boolean dry = biome != Biomes.PLAINS;
            String name = biome.location().getPath();
            // On this day, the cold would stop crops, bees and water in the void.
            try (EventSession session = winter(helper, biome)) {
                session.setDate("spring", 12);
                BlockPos middle = lake(session, 3);
                BlockPos pos = session.at(8, 0, 8);
                float usual = climate.temperature(session.level, pos);
                float growth = growth(session, pos);
                helper.assertTrue(growth > 0, "crops grow before, " + name + ": " + usual);
                session.install(session.event(WeatherEvent.BLIZZARD, 1, LASTS));
                session.step(20);
                var warning = WeatherSchedules.INSTANCE.notice(session.level);
                helper.assertTrue(warning != null && warning.type() == WeatherEvent.BLIZZARD, "the warning, " + name);
                session.step(EventSession.WARNING);
                helper.assertTrue(climate.conditions(session.level).contains(Blizzard.ID), "the condition, " + name);
                helper.assertTrue(
                        WeatherSchedules.INSTANCE.notice(session.level).isRunning(session.level.getGameTime()),
                        "the icon, " + name);
                float cold = climate.temperature(session.level, pos) - usual;
                helper.assertTrue(Math.abs(cold - (dry ? 0 : -10)) < 0.1, "cold, " + name + ": " + cold);
                helper.assertValueEqual(climate.dangerousOffset(session.level, pos), dry ? 0f : -10f, "danger, " + name);
                helper.assertValueEqual(growth(session, pos) > 0, dry, "crops go on, " + name);
                helper.assertValueEqual(HiveRest.INSTANCE.isResting(session.level, pos, false), !dry, "bees, " + name);
                turns(session, 50, middle);
                session.assertBlock(middle, dry ? Blocks.WATER : Blocks.ICE, "a lake, " + name);
                helper.assertFalse(session.level.isRainingAt(pos), "rain, " + name);
                session.step(LASTS);
                helper.assertFalse(climate.conditions(session.level).contains(Blizzard.ID), "over, " + name);
            }
        }
        // Where it freezes anyway, water still freezes from its shore.
        try (EventSession session = winter(helper, Biomes.THE_VOID)) {
            BlockPos middle = lake(session, 3);
            begin(session, false);
            turns(session, 50, middle);
            session.assertBlock(middle, Blocks.WATER, "the middle of a lake in the void");
            turns(session, 50, session.at(1, -1, 8));
            session.assertBlock(session.at(1, -1, 8), Blocks.ICE, "the shore of a lake in the void");
        }
        helper.succeed();
    }

    private static float growth(EventSession session, BlockPos pos) {
        ClimateApi climate = ClimateApi.get();
        return OutdoorGrowth.speed(climate, session.level, PlantClimate.USUAL, climate.dayTemperature(session.level, pos));
    }

    /** Snow, cold and danger end at the same blocks, however the game draws the border. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void everythingEndsAtTheSameBorder(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            session.setBiome(Biomes.DESERT, session.at(8, -8, 0), session.at(15, 8, 15));
            session.floor(-1, STONE);
            session.floor(0, AIR); // removes the snow afterwards
            session.begin(WeatherEvent.BLIZZARD, LASTS);
            session.step(20);
            int dry = 0;
            for (int column = 0; column < 256; column++) {
                BlockPos pos = session.at(column & 15, 0, column >> 4);
                boolean reached = session.level.getBiome(pos).is(Biomes.PLAINS);
                dry += reached ? 0 : 1;
                turns(session, 1, pos);
                float cold = climate.dayTemperature(session.level, pos)
                        - climate.usualDayTemperature(session.level, pos, session.time());
                helper.assertTrue(Math.abs(cold - (reached ? -10 : 0)) < 0.001, "cold at " + pos + ": " + cold);
                helper.assertValueEqual(
                        climate.dangerousOffset(session.level, pos), reached ? -10f : 0f, "danger at " + pos);
                session.assertBlock(pos, reached ? Blocks.SNOW : Blocks.AIR, "the ground at " + pos);
            }
            helper.assertTrue(dry > 64 && dry < 192, "the test needs both biomes: " + dry);
        }
        helper.succeed();
    }

    /** What falls in each place, and how cold it is there. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void warmPlacesOnlyGetColdRain(GameTestHelper helper) {
        // Biome, usual degrees in the middle of winter, whether snow falls and stays, whether it rains
        Object[][] places = {
            {Biomes.PLAINS, -2f, true, false},
            {Biomes.TAIGA, -13f, true, false},
            {Biomes.SNOWY_PLAINS, -18f, true, false},
            {Biomes.JUNGLE, 1f, true, false},
            {Biomes.MANGROVE_SWAMP, -2f, true, false},
            {Biomes.STONY_PEAKS, 2f, true, false},
            {Biomes.MUSHROOM_FIELDS, 0f, true, false},
            {Biomes.DESERT, 22f, false, false},
            {Biomes.SAVANNA, 22f, false, false},
        };
        for (Object[] place : places) {
            @SuppressWarnings("unchecked")
            ResourceKey<Biome> biome = (ResourceKey<Biome>) place[0];
            String name = biome.location().getPath();
            try (EventSession session = winter(helper, biome)) {
                BlockPos pos = session.at(8, 0, 8);
                session.set(pos.below(), STONE);
                session.set(pos, AIR); // removes the snow afterwards
                float usual = ClimateApi.get().dayTemperature(session.level, pos);
                helper.assertTrue(Math.abs(usual - (float) place[1]) < 0.6, name + " usually: " + usual);
                begin(session, !DRY.contains(biome));
                turns(session, 10, pos);
                helper.assertValueEqual(session.level.getBlockState(pos).is(Blocks.SNOW), place[2], "snow in " + name);
                helper.assertValueEqual(session.level.isRainingAt(pos), place[3], "rain in " + name);
            }
        }
        // An operator starts one in summer.
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            session.setDate("summer", 19);
            BlockPos pos = session.at(8, 0, 8);
            session.set(pos.below(), STONE);
            begin(session);
            turns(session, 10, pos);
            session.assertBlock(pos, Blocks.AIR, "the ground in a cold rain");
            helper.assertTrue(session.level.isRainingAt(pos), "rain at 14 degrees");
            helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, pos, false), "bees in a cold rain");
        }
        helper.succeed();
    }

    private static void turns(EventSession session, int count, BlockPos... places) {
        ChangeBudget noLimit = new ChangeBudget(1_000_000);
        for (int turn = 0; turn < count; turn++) {
            for (BlockPos pos : places) {
                SnowLayers.INSTANCE.turn(session.level, pos.getX(), pos.getZ(), session.level.random, noLimit);
                WaterIce.INSTANCE.turn(session.level, pos.getX(), pos.getZ(), session.level.random, noLimit);
            }
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eachTurnBringsALayer(GameTestHelper helper) {
        for (boolean blizzard : new boolean[] {true, false}) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                if (blizzard) {
                    begin(session);
                } else {
                    session.run("weather rain 1000000");
                    session.step(20);
                    helper.assertTrue(session.level.isRaining(), "it must snow");
                }
                session.floor(-1, STONE);
                session.floor(0, AIR); // removes the snow afterwards
                int[] layers = new int[6];
                for (int turn = 1; turn <= 6; turn++) {
                    for (int column = 0; column < 256; column++) {
                        turns(session, 1, session.at(column & 15, 0, column >> 4));
                        BlockState snow = session.level.getBlockState(session.at(column & 15, 0, column >> 4));
                        layers[turn - 1] += snow.getValue(SnowLayerBlock.LAYERS);
                    }
                    if (blizzard) {
                        helper.assertValueEqual(layers[turn - 1], 256 * Math.min(turn, 4), "layers after turn " + turn);
                    }
                }
                helper.assertTrue(blizzard || layers[5] < 256 * 2.6, "layers of a usual snowfall: " + layers[5]);
                // Below a roof, nothing changes.
                BlockPos covered = session.at(8, 0, 8);
                session.set(covered, AIR);
                session.set(covered.above(4), GLASS);
                turns(session, 10, covered);
                session.assertBlock(covered, Blocks.AIR, "the ground below a roof");
            }
        }
        helper.succeed();
    }

    // Lakes

    /** In plains, away from the shore. Around it is more water. */
    private static BlockPos lake(EventSession session, int depth) {
        for (int y = -1; y >= -depth; y--) {
            session.floor(y, WATER);
        }
        session.floor(-depth - 1, STONE);
        // The border of the chunk is the shore, so nothing outside of it matters.
        for (int i = 0; i < 16; i++) {
            for (int y = -1; y >= -depth; y--) {
                for (BlockPos shore : List.of(
                        session.at(i, y, 0), session.at(i, y, 15), session.at(0, y, i), session.at(15, y, i))) {
                    session.set(shore, STONE);
                }
            }
        }
        return session.at(8, -1, 8);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void lakesCloseAwayFromTheShore(GameTestHelper helper) {
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            BlockPos middle = lake(session, 3);
            turns(session, 50, middle);
            session.assertBlock(middle, Blocks.WATER, "the middle of a lake in the frost");
            begin(session);
            session.set(middle.above(6), GLASS);
            turns(session, 50, middle);
            session.assertBlock(middle, Blocks.WATER, "below a roof");
            session.set(middle.above(6), AIR);
            turns(session, 1, middle);
            session.assertBlock(middle, Blocks.ICE, "the middle of a lake in a blizzard");
            helper.assertValueEqual(
                    FrozenWater.kind(session.level.getChunkAt(middle), middle), FrozenWater.STILL, "stored");
            session.assertBlock(middle.below(), Blocks.WATER, "below the ice");
        }
        for (ResourceKey<Biome> biome : List.of(Biomes.OCEAN, Biomes.DESERT)) {
            try (EventSession session = winter(helper, biome)) {
                BlockPos middle = lake(session, 3);
                begin(session, !DRY.contains(biome));
                turns(session, 50, middle);
                session.assertBlock(middle, Blocks.WATER, "water in " + biome.location());
            }
        }
        // Streams need their three days.
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            BlockPos stream = session.at(8, -1, 8);
            session.floor(-1, STONE);
            session.floor(-2, STONE);
            session.set(stream, WATER.setValue(LiquidBlock.LEVEL, 3));
            begin(session);
            turns(session, 50, stream);
            session.assertBlock(stream, Blocks.WATER, "a stream in plains");
        }
        helper.succeed();
    }

    /** Whoever needs air keeps the water above and around open, and nothing gets stuck in the ice. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterStaysOpenAroundSwimmers(GameTestHelper helper) {
        // How deep below the surface it swims, and whether that keeps the water above it open
        record Swimmer(EntityType<?> type, int depth, boolean keepsOpen) {}
        for (Swimmer swimmer : List.of(
                new Swimmer(EntityType.DOLPHIN, 0, true),
                new Swimmer(EntityType.DOLPHIN, 18, true),
                new Swimmer(EntityType.DOLPHIN, -3, true), // it jumps
                new Swimmer(EntityType.POLAR_BEAR, 0, true),
                new Swimmer(EntityType.VILLAGER, 6, true),
                new Swimmer(EntityType.BOAT, 0, true),
                new Swimmer(EntityType.TURTLE, 0, true),
                new Swimmer(EntityType.TURTLE, 6, false),
                new Swimmer(EntityType.AXOLOTL, 6, false),
                new Swimmer(EntityType.SQUID, 0, true),
                new Swimmer(EntityType.SQUID, 6, false),
                new Swimmer(EntityType.PLAYER, 0, true),
                new Swimmer(EntityType.PLAYER, 18, true))) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                BlockPos surface = lake(session, 20);
                begin(session);
                BlockPos place = surface.below(swimmer.depth());
                Entity entity;
                if (swimmer.type() == EntityType.PLAYER) {
                    ServerPlayer player = session.join(place);
                    player.setGameMode(GameType.SURVIVAL);
                    entity = player;
                } else {
                    entity = swimmer.type().create(session.level);
                    entity.moveTo(Vec3.atBottomCenterOf(place));
                    session.level.addFreshEntity(entity);
                    session.later(entity::discard);
                }
                entity.baseTick(); // so that it knows about the water
                turns(session, 50, surface);
                String name = swimmer.type().toShortString() + " " + swimmer.depth() + " blocks below";
                helper.assertValueEqual(
                        session.level.getBlockState(surface).is(Blocks.WATER), swimmer.keepsOpen(), "open above " + name);
                BlockPos aside = surface.offset(6, 0, 0);
                turns(session, 1, aside);
                session.assertBlock(aside, Blocks.ICE, "6 blocks beside " + name);
            }
        }
        helper.succeed();
    }

    /**
     * A dolphin that swims on below the ice does not find back, and an axolotl on land finds no water. Neither loses
     * health, and everything else about drowning stays.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceNeverHarmsAnimals(GameTestHelper helper) {
        for (boolean ice : new boolean[] {true, false}) {
            try (EventSession session = winter(helper, Biomes.PLAINS)) {
                BlockPos surface = lake(session, 5);
                begin(session);
                if (ice) {
                    turns(session, 1, surface);
                    session.assertBlock(surface, Blocks.ICE, "the lake");
                }
                for (EntityType<? extends LivingEntity> type : List.of(
                        EntityType.DOLPHIN, EntityType.POLAR_BEAR, EntityType.COW, EntityType.VILLAGER, EntityType.CREEPER)) {
                    LivingEntity below = type.create(session.level);
                    below.moveTo(Vec3.atBottomCenterOf(surface.below(4)));
                    below.setAirSupply(1);
                    float before = below.getHealth();
                    for (int tick = 0; tick < 60; tick++) {
                        below.baseTick();
                    }
                    boolean unharmed = ice && type != EntityType.CREEPER;
                    helper.assertValueEqual(
                            below.getHealth() == before, unharmed, type + (ice ? " below ice" : " without ice"));
                }
                // Water that hurts is something else.
                Strider strider = EntityType.STRIDER.create(session.level);
                strider.moveTo(Vec3.atBottomCenterOf(surface.below(4)));
                helper.assertTrue(strider.hurt(session.level.damageSources().drown(), 1), "a strider in water");
                // On the ice or the shore: fish, an axolotl, and a dolphin that has dried out
                for (EntityType<? extends LivingEntity> type : List.of(EntityType.COD, EntityType.SQUID, EntityType.AXOLOTL)) {
                    LivingEntity above = type.create(session.level);
                    above.moveTo(Vec3.atBottomCenterOf(surface.above(2)));
                    above.setAirSupply(1);
                    float before = above.getHealth();
                    for (int tick = 0; tick < 60; tick++) {
                        above.baseTick();
                    }
                    helper.assertValueEqual(above.getHealth() == before, ice, type + " on land");
                }
                Dolphin dry = EntityType.DOLPHIN.create(session.level);
                dry.moveTo(Vec3.atBottomCenterOf(surface.above(2)));
                dry.setMoisntessLevel(1);
                float before = dry.getHealth();
                dry.tick();
                dry.tick();
                helper.assertValueEqual(dry.getHealth() == before, ice, "a dolphin on land");
                // Players look after themselves, and an animal can still be hurt by anything else.
                ServerPlayer player = session.join(surface.above(1));
                player.setGameMode(GameType.SURVIVAL);
                ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
                DamageSource drown = session.level.damageSources().drown();
                helper.assertTrue(player.hurt(drown, 2), "players drown as usual");
                dry.invulnerableTime = 0;
                helper.assertTrue(dry.hurt(session.level.damageSources().generic(), 1), "other damage");
            }
        }
        helper.succeed();
    }

    /** Asked in every turn of a column, so it must agree with what Kern says. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatFallsIsWrittenDown(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        try (EventSession session = winter(helper, Biomes.PLAINS)) {
            helper.assertValueEqual(Blizzard.falling(climate, session.level), Falling.NOTHING, "in clear weather");
            session.run("weather rain 100");
            session.step(50);
            helper.assertValueEqual(Blizzard.falling(climate, session.level), Falling.USUAL, "in usual snowfall");
            begin(session);
            helper.assertValueEqual(Blizzard.falling(climate, session.level), Falling.HEAVY, "in a blizzard");
            helper.assertTrue(HiveRest.INSTANCE.isResting(session.level, session.at(8, 0, 8), false), "bees");
            // The log that chunks are brought up to date with
            DimensionDataStorage storage = session.level.getDataStorage();
            WeatherLogData before = WeatherLogData.of(storage);
            session.later(() -> storage.set(WeatherLogData.FILE, before));
            storage.set(WeatherLogData.FILE, null);
            CatchUp catchUp = new CatchUp(climate, SnowLayers.INSTANCE, WaterIce.INSTANCE, System::nanoTime);
            long start = session.time();
            catchUp.tick(session.level, false);
            session.run("raureif event stop");
            session.run("weather rain 1000000");
            session.step(5);
            catchUp.tick(session.level, false);
            List<String> written = new ArrayList<>();
            WeatherLogData.of(storage)
                    .log()
                    .orElse((from, to, visitor) -> written.add("unknown"))
                    .visit(start, session.time() + 1, (from, to, night, falling) -> written.add(falling.name()));
            helper.assertValueEqual(written, List.of("HEAVY", "unknown", "USUAL"), "what is written down");
        }
        helper.succeed();
    }
}
