package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainSpell;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What late and early frosts do, with the real temperatures. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class FrostGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "frost";
    private static final int FROST = 24_000;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    private FrostGameTests() {}

    /** The other tests rely on it: a temperature that a test sets is exact on every date. The last digit can matter. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void testsSetExactTemperatures(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.override(KernCalendar.setting("climate.altitudeCooling"), true);
            BlockPos pos = session.at(8, 0, 8);
            for (Float event : Arrays.asList(null, -10f, 12f)) {
                TestClimate.startEvent(event);
                session.later(() -> TestClimate.startEvent(null));
                session.step(1);
                for (String season : List.of("spring", "summer", "fall", "winter")) {
                    for (int day = 1; day <= 36; day++) {
                        session.setDate(season, day);
                        for (float celsius : new float[] {-60, -10, 0, 6, 8, 11, 15, 44}) {
                            TestClimate.fix(celsius);
                            String name = " on day " + day + " of " + season + " with " + event;
                            KernCalendar.setDayTime(session.level, 6_000);
                            helper.assertValueEqual(
                                    ClimateApi.get().temperature(session.level, pos), celsius, "by day" + name);
                            KernCalendar.setDayTime(session.level, 18_000);
                            helper.assertValueEqual(
                                    ClimateApi.get().temperature(session.level, pos), celsius - 6, "at night" + name);
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Exactly as long as the event, and Kern tells other mods about it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostIsAConditionOfKern(GameTestHelper helper) {
        for (WeatherEvent type : List.of(WeatherEvent.LATE_FROST, WeatherEvent.EARLY_FROST)) {
            try (EventSession session = new EventSession(helper)) {
                TestClimate.fix(null);
                session.setBiome(Biomes.PLAINS);
                session.setDate(type == WeatherEvent.LATE_FROST ? "spring" : "fall", 17);
                BlockPos pos = session.at(8, 0, 8);
                List<String> changes = new ArrayList<>();
                session.listen(ConditionChangedEvent.class, event -> {
                    if (event.getLevel() == session.level && !event.getCondition().equals(ClimateApi.RAIN)) {
                        changes.add(event.getCondition().getPath() + " " + event.isActive() + " "
                                + (session.time() % EventSession.DAY));
                    }
                });
                session.install(session.event(type, 1, 1_000));
                session.step(EventSession.WARNING);
                assertDifference(session, pos, 0, "during the warning");
                session.step(1);
                assertDifference(session, pos, -8, "at the start");
                helper.assertValueEqual(
                        ClimateApi.get().conditions(session.level),
                        Set.of(type == WeatherEvent.LATE_FROST ? Frost.LATE : Frost.EARLY),
                        "conditions");
                session.restart();
                session.step(999);
                assertDifference(session, pos, -8, "in the last tick");
                session.step(1);
                assertDifference(session, pos, 0, "at the end");
                long start = 1 + EventSession.WARNING;
                helper.assertValueEqual(
                        changes, List.of(type.id() + " true " + start, type.id() + " false " + (start + 1_000)), "changes");

                // An operator can end it, or change the date.
                session.run("raureif event start " + type.id());
                session.step(1);
                assertDifference(session, pos, -8, "started by a command");
                session.run("raureif event stop");
                session.step(1);
                assertDifference(session, pos, 0, "stopped by a command");
                session.begin(type, FROST);
                session.setDate("summer", 3);
                session.step(1);
                assertDifference(session, pos, 0, "in another season");
                helper.assertTrue(
                        ClimateApi.get().conditions(session.server.getLevel(Level.NETHER)).isEmpty(), "in the Nether");
            }
        }
        helper.succeed();
    }

    /** 0 in the settings ends a frost at once, and none can start any more. The other frost stays. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void zeroSwitchesFrostsOff(GameTestHelper helper) {
        for (WeatherEvent type : List.of(WeatherEvent.LATE_FROST, WeatherEvent.EARLY_FROST)) {
            WeatherEvent other = type == WeatherEvent.LATE_FROST ? WeatherEvent.EARLY_FROST : WeatherEvent.LATE_FROST;
            try (EventSession session = new EventSession(helper)) {
                TestClimate.fix(null);
                session.setBiome(Biomes.PLAINS);
                BlockPos pos = session.at(8, 0, 8);
                session.setDate(type == WeatherEvent.LATE_FROST ? "spring" : "fall", 17);
                session.begin(type, FROST);
                assertDifference(session, pos, -8, "before");
                session.override(WetterConfig.MAXIMUM.get(type), 0);
                session.step(1);
                assertDifference(session, pos, 0, "after 0 in the settings");
                helper.assertValueEqual(ClimateApi.get().conditions(session.level), Set.of(), "conditions");
                session.step(1_000);
                assertDifference(session, pos, 0, "later");
                helper.assertValueEqual(
                        session.run("raureif event start " + type.id()),
                        List.of(Component.translatable(
                                        "commands.raureif_wetter.event.switched_off",
                                        Component.translatable("weather_event.raureif_wetter." + type.id()))
                                .getString()),
                        "answer of the command");
                session.setDate(other == WeatherEvent.LATE_FROST ? "spring" : "fall", 17);
                session.begin(other, FROST);
                assertDifference(session, pos, -8, "the other frost");
            }
        }
        helper.succeed();
    }

    private static void assertDifference(EventSession session, BlockPos pos, float expected, String when) {
        ClimateApi climate = ClimateApi.get();
        float usual = climate.usualDayTemperature(session.level, pos, session.time());
        float difference = climate.dayTemperature(session.level, pos) - usual;
        session.helper.assertTrue(Math.abs(difference - expected) < 0.001, "difference " + when + ": " + difference);
    }

    /** GRO-3 and WEA-4: what stops where, and only a roof with heat helps. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatAFrostDoesToCrops(GameTestHelper helper) {
        // Biome, season, day | open sky, roof, roof and heat before | the same during the frost
        Object[][] places = {
            {Biomes.PLAINS, "spring", 18, 1.8, 1.8, 1.8, 0.0, 0.0, 1.0},
            {Biomes.PLAINS, "fall", 17, 1.2, 1.2, 1.2, 0.0, 0.0, 1.0},
            {Biomes.JUNGLE, "spring", 18, 1.8, 1.8, 1.8, 0.0, 0.0, 1.0},
            {Biomes.JUNGLE, "fall", 17, 1.2, 1.2, 1.2, 0.3, 0.3, 1.0},
            {Biomes.TAIGA, "fall", 16, 0.0, 0.8, 1.0, 0.0, 0.0, 1.0},
            {Biomes.DESERT, "spring", 14, 0.7, 1.0, 1.0, 1.2, 1.2, 1.2},
            {Biomes.DESERT, "fall", 16, 0.3, 0.9, 0.9, 0.6, 1.0, 1.0},
        };
        for (Object[] place : places) {
            try (EventSession session = new EventSession(helper)) {
                TestClimate.fix(null);
                @SuppressWarnings("unchecked")
                ResourceKey<Biome> biome = (ResourceKey<Biome>) place[0];
                session.setBiome(biome);
                String season = (String) place[1];
                int day = (int) place[2];
                String name = biome.location().getPath() + ", " + season + " " + day;
                session.setDate(season, day);
                assertSpeeds(session, name, (double) place[3], (double) place[4], (double) place[5], false);
                session.setDate(season, day);
                session.begin(season.equals("spring") ? WeatherEvent.LATE_FROST : WeatherEvent.EARLY_FROST, FROST);
                assertSpeeds(session, name + ", frost", (double) place[6], (double) place[7], (double) place[8], true);
            }
        }
        helper.succeed();
    }

    /** Growth, bone meal and the command must agree. */
    private static void assertSpeeds(
            EventSession session, String name, double open, double roof, double heated, boolean frost) {
        BlockPos pos = session.at(8, 0, 8);
        double[] expected = {open, roof, heated};
        String[] protection = {"open sky", "roof", "roof and heat"};
        session.set(pos.below(), Blocks.FARMLAND.defaultBlockState());
        session.set(pos.above(5), AIR);
        session.set(pos.east(3), AIR);
        for (int i = 0; i < 3; i++) {
            if (i == 1) {
                session.set(pos.above(5), GLASS);
            } else if (i == 2) {
                session.set(pos.east(3), CAMPFIRE);
            }
            String where = name + ", " + protection[i];
            session.level.random.setSeed(42);
            int grown = 0;
            for (int attempt = 0; attempt < 10_000; attempt++) {
                grown += CommonHooks.canCropGrow(session.level, pos, WHEAT, true) ? 1 : 0;
            }
            double speed = grown * 3 / 10_000.0;
            session.helper.assertTrue(
                    expected[i] == 0 ? grown == 0 : Math.abs(speed - expected[i]) < 0.1, "speed in " + where + ": " + speed);
            session.set(pos, WHEAT);
            BonemealEvent boneMeal = NeoForge.EVENT_BUS.post(
                    new BonemealEvent(null, session.level, pos, WHEAT, new ItemStack(Items.BONE_MEAL)));
            session.helper.assertValueEqual(boneMeal.isCanceled(), expected[i] == 0, "bone meal refused in " + where);
            session.set(pos, AIR);
            List<String> answers = session.run("execute positioned " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                    + " run raureif growth");
            session.helper.assertValueEqual(answers.size(), 3, "lines of the command");
            if (frost && open == 0) {
                session.helper.assertValueEqual(
                        answers.get(1),
                        // The console gets English numbers.
                        Component.translatable("commands.raureif_wetter.growth.options", "0.0", "0.0", "1.0")
                                .getString(),
                        "command in " + where);
                session.helper.assertValueEqual(
                        answers.get(2),
                        Component.translatable("commands.raureif_wetter.growth.advice."
                                        + (i == 2 ? "good" : "heated_roof"))
                                .getString(),
                        "advice in " + where);
            }
        }
    }

    /** Sleeping changes the time of day only. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void sleepingDoesNotShortenAFrost(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.begin(WeatherEvent.LATE_FROST, FROST);
            PlannedEvent frost = session.schedule().current(session.time()).orElseThrow();
            KernCalendar.setDayTime(session.level, 13_000);
            session.step(100);
            long left = frost.end() - session.time();
            KernCalendar.setDayTime(session.level, 24_000);
            session.level.resetWeatherCycle();
            session.step(1);
            helper.assertValueEqual(
                    session.schedule().current(session.time()).orElseThrow(), frost, "the frost after sleeping");
            helper.assertValueEqual(frost.end() - session.time(), left - 1, "ticks left after sleeping");
            session.step((int) left - 2);
            helper.assertFalse(
                    ClimateApi.get().conditions(session.level).isEmpty(), "still active in the last tick");
            session.step(1);
            helper.assertTrue(ClimateApi.get().conditions(session.level).isEmpty(), "over");
        }
        helper.succeed();
    }

    /** They only fly home, and leave again afterwards. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void beesRestWhereItGetsTooCold(GameTestHelper helper) {
        for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, Biomes.DESERT)) {
            try (EventSession session = new EventSession(helper)) {
                TestClimate.fix(null);
                session.setBiome(biome);
                session.setDate("spring", 14);
                BlockPos hive = session.at(8, 0, 8);
                helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, hive, false), "before the frost");
                session.begin(WeatherEvent.LATE_FROST, FROST);
                boolean rests = biome == Biomes.PLAINS;
                helper.assertValueEqual(
                        HiveRest.INSTANCE.isResting(session.level, hive, false), rests, "rest in " + biome.location());
                session.set(hive.above(5), GLASS);
                helper.assertValueEqual(
                        HiveRest.INSTANCE.isResting(session.level, hive, false), rests, "with a roof");
                session.set(hive.east(3), CAMPFIRE);
                helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, hive, true), "with a roof and heat");
                session.set(hive.east(3), AIR);
                session.step(FROST);
                helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, hive, true), "after the frost");
            }
        }
        helper.succeed();
    }

    /** Planned dry. If a command brings precipitation, it is snow where it is cold enough. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostIsDry(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            session.setBiome(Biomes.PLAINS);
            BlockPos pos = session.at(8, 0, 8);
            long now = session.time();
            session.install(
                    List.of(new RainSpell(now, now + EventSession.DAY)),
                    session.event(WeatherEvent.LATE_FROST, 1, 2_000));
            session.step(EventSession.WARNING);
            helper.assertTrue(session.level.getLevelData().isRaining(), "rain before the frost, from this test");
            session.step(1);
            helper.assertFalse(session.level.getLevelData().isRaining(), "no rain during the frost");
            session.run("weather rain 1000");
            session.step(200);
            for (float day : new float[] {15, 8}) {
                TestClimate.fix(day - 8); // the fixed value already includes the frost
                boolean snows = day == 8;
                helper.assertValueEqual(
                        Snowfall.INSTANCE.isRainy(session.level, pos), !snows, "rain at " + (day - 8) + " degrees");
            }
        }
        helper.succeed();
    }

    /** Still water can freeze within a day, streams never do. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyStillWaterFreezes(GameTestHelper helper) {
        for (int day : new int[] {11, 18}) {
            try (EventSession session = new EventSession(helper)) {
                TestClimate.fix(null);
                session.setBiome(Biomes.PLAINS);
                session.setDate("spring", day);
                session.floor(-2, Blocks.STONE.defaultBlockState());
                session.floor(-1, Blocks.STONE.defaultBlockState());
                BlockState water = Blocks.WATER.defaultBlockState();
                BlockPos pond = session.at(4, -1, 4);
                BlockPos stream = session.at(9, -1, 4);
                BlockPos heated = session.at(4, -1, 14);
                session.set(pond, water);
                session.set(heated, water);
                session.set(session.at(4, 0, 15), CAMPFIRE);
                session.set(stream, water);
                session.set(stream.east(), water.setValue(LiquidBlock.LEVEL, 1));
                turns(session, pond, stream, stream.east());
                helper.assertValueEqual(session.level.getBlockState(pond), water, "before the frost");
                session.begin(WeatherEvent.LATE_FROST, FROST);
                turns(session, pond, stream, stream.east(), heated);
                // Day 11 has 7 degrees and then -1, day 18 has 11 and then 3.
                helper.assertValueEqual(
                        session.level.getBlockState(pond), day == 11 ? Blocks.ICE.defaultBlockState() : water, "pond");
                helper.assertValueEqual(session.level.getBlockState(stream), water, "source of a stream");
                helper.assertValueEqual(session.level.getBlockState(heated), water, "next to a campfire");
                session.step(FROST);
                turns(session, pond);
                helper.assertValueEqual(session.level.getBlockState(pond), water, "after the frost");
            }
        }
        helper.succeed();
    }

    private static void turns(EventSession session, BlockPos... places) {
        ChangeBudget noLimit = new ChangeBudget(1_000);
        for (int turn = 0; turn < 20; turn++) {
            for (BlockPos pos : places) {
                WaterIce.INSTANCE.turn(session.level, pos.getX(), pos.getZ(), session.level.random, noLimit);
            }
        }
    }
}
