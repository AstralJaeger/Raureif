package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ConditionChangedEvent;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What a heatwave does, with the real temperatures. {@link EventSession} undoes everything. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class HeatwaveGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "heatwave";
    private static final int LASTS = 30_000;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState DRY = Blocks.FARMLAND.defaultBlockState();
    private static final BlockState WET = DRY.setValue(FarmBlock.MOISTURE, 7);

    private HeatwaveGameTests() {}

    /** Exactly as long as the event, also over a restart. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatwaveIsADangerousConditionOfKern(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            List<String> changes = new ArrayList<>();
            session.listen(ConditionChangedEvent.class, event -> {
                if (event.getLevel() == session.level && event.getCondition().equals(Heatwave.ID)) {
                    changes.add(event.isActive() + " " + (session.time() % EventSession.DAY));
                }
            });
            session.install(session.event(WeatherEvent.HEATWAVE, 1, 1_000));
            session.step(EventSession.WARNING);
            assertHeat(session, pos, 0, "during the warning");
            session.step(1);
            assertHeat(session, pos, 12, "at the start");
            // In the run with all mods, there is a drought too.
            Set<ResourceLocation> conditions = new HashSet<>(ClimateApi.get().conditions(session.level));
            conditions.removeIf(id -> id.getNamespace().equals("raureif_wasser"));
            helper.assertValueEqual(conditions, Set.of(Heatwave.ID), "conditions");
            helper.assertFalse(session.level.getLevelData().isRaining(), "a heatwave is dry");
            session.restart();
            assertHeat(session, pos, 12, "right after a restart");
            session.step(500);
            session.restart();
            session.step(499);
            assertHeat(session, pos, 12, "in the last tick");
            session.step(1);
            assertHeat(session, pos, 0, "at the end");
            long start = 1 + EventSession.WARNING;
            helper.assertValueEqual(changes, List.of("true " + start, "false " + (start + 1_000)), "changes");

            session.run("raureif event start heatwave");
            session.step(1);
            assertHeat(session, pos, 12, "started by a command");
            KernCalendar.setDayTime(session.level, 13_000);
            session.step(100);
            KernCalendar.setDayTime(session.level, 24_000);
            session.level.resetWeatherCycle(); // as the game does after sleeping
            session.step(1);
            assertHeat(session, pos, 12, "after sleeping");
            session.run("weather clear");
            session.step(1);
            assertHeat(session, pos, 12, "with clear weather by a command");
            session.run("raureif event stop");
            session.step(1);
            assertHeat(session, pos, 0, "stopped by a command");
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.setDate("fall", 3);
            session.step(1);
            assertHeat(session, pos, 0, "in another season");
            helper.assertTrue(
                    ClimateApi.get().conditions(session.server.getLevel(Level.NETHER)).isEmpty(), "in the Nether");
        }
        helper.succeed();
    }

    private static EventSession summer(GameTestHelper helper, ResourceKey<Biome> biome) {
        EventSession session = new EventSession(helper);
        TestClimate.fix(null);
        session.setBiome(biome);
        session.setDate("summer", 19);
        return session;
    }

    private static void assertHeat(EventSession session, BlockPos pos, float expected, String when) {
        ClimateApi climate = ClimateApi.get();
        float usual = climate.usualDayTemperature(session.level, pos, session.time());
        float heat = climate.dayTemperature(session.level, pos) - usual;
        session.helper.assertTrue(Math.abs(heat - expected) < 0.001, "heat " + when + ": " + heat);
        float danger = climate.dangerousOffset(session.level, pos);
        session.helper.assertTrue(Math.abs(danger - expected) < 0.001, "danger " + when + ": " + danger);
    }

    /** CFG-1: neither planned nor started, and one that runs is over at once. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void switchedOffMeansNoHeatwave(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            helper.assertTrue(freshSummerHasHeatwave(session), "every summer has some by default");
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            assertHeat(session, pos, 12, "before");
            session.override(WetterConfig.MAXIMUM.get(WeatherEvent.HEATWAVE), 0);
            session.step(1);
            assertHeat(session, pos, 0, "in the tick after switching it off");
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) == null, "no icon is left");
            helper.assertFalse(freshSummerHasHeatwave(session), "no more in a new plan");
            helper.assertValueEqual(
                    session.run("raureif event start heatwave"),
                    List.of(Component.translatable(
                                    "commands.raureif_wetter.event.switched_off",
                                    EventTexts.name(WeatherEvent.HEATWAVE))
                            .getString()),
                    "answer to the command");
            session.step(1);
            assertHeat(session, pos, 0, "after the command");
        }
        helper.succeed();
    }

    private static boolean freshSummerHasHeatwave(EventSession session) {
        session.level.getDataStorage().set(WeatherData.FILE, new WeatherData());
        session.step(1);
        return session.schedule().events().stream().anyMatch(event -> event.type() == WeatherEvent.HEATWAVE);
    }

    /** What stays in the world if Wetter is removed now: nothing that Kern or the game would go on with. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingIsLeftWithoutWetter(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            session.begin(WeatherEvent.HEATWAVE, LASTS);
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
            helper.assertFalse(saved.toString().contains("heatwave"), "saved outside of Wetter: " + saved);
            var weather = session.level.getLevelData();
            helper.assertFalse(weather.isRaining() || weather.isThundering(), "weather of the game");
        }
        helper.succeed();
    }

    /** A trade: good for watered fields, bad for dry ones. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatAHeatwaveDoesToCrops(GameTestHelper helper) {
        // Biome | open sky, roof, roof and heat on dry farmland | the same on wet farmland
        Object[][] places = {
            {Biomes.PLAINS, 0.4, 0.925, 0.925, 1.25, 1.25, 1.25},
            {Biomes.DESERT, 0.0, 0.325, 0.325, 0.0, 0.78, 0.78},
            {Biomes.SNOWY_PLAINS, 1.2, 1.2, 1.2, 1.5, 1.5, 1.5},
        };
        for (Object[] place : places) {
            @SuppressWarnings("unchecked")
            ResourceKey<Biome> biome = (ResourceKey<Biome>) place[0];
            try (EventSession session = summer(helper, biome)) {
                BlockPos pos = session.at(8, 0, 8);
                double[] usual = new double[3];
                for (BlockState soil : List.of(DRY, WET)) {
                    session.set(pos.below(), soil);
                    for (int i = 0; i < 3; i++) {
                        protect(session, pos, i);
                        double speed = speed(session, pos, WHEAT);
                        helper.assertTrue(
                                soil == DRY || Math.abs(speed - usual[i]) < 0.1, "usually, the soil does not matter");
                        usual[i] = speed;
                    }
                }
                session.begin(WeatherEvent.HEATWAVE, LASTS);
                for (int soil = 0; soil < 2; soil++) {
                    session.set(pos.below(), soil == 0 ? DRY : WET);
                    for (int i = 0; i < 3; i++) {
                        protect(session, pos, i);
                        double expected = (double) place[1 + 3 * soil + i];
                        String name = biome.location().getPath() + (soil == 0 ? ", dry, " : ", wet, ") + i;
                        assertSpeed(session, pos, WHEAT, expected, name);
                        assertBoneMeal(session, pos, expected > 0, name);
                    }
                }
                session.step(LASTS);
                for (int i = 0; i < 3; i++) {
                    protect(session, pos, i);
                    assertSpeed(session, pos, WHEAT, usual[i], "afterwards, " + i);
                }
            }
        }
        helper.succeed();
    }

    /** 0 for the open sky, 1 for a roof, 2 for a roof with a heat source. */
    private static void protect(EventSession session, BlockPos pos, int protection) {
        session.set(pos.above(5), protection > 0 ? GLASS : AIR);
        session.set(pos.east(3), protection > 1 ? CAMPFIRE : AIR);
    }

    private static double speed(EventSession session, BlockPos pos, BlockState crop) {
        session.level.random.setSeed(42);
        int grown = 0;
        for (int attempt = 0; attempt < 10_000; attempt++) {
            grown += CommonHooks.canCropGrow(session.level, pos, crop, true) ? 1 : 0;
        }
        return grown * 3 / 10_000.0;
    }

    private static void assertSpeed(EventSession session, BlockPos pos, BlockState crop, double expected, String name) {
        double speed = speed(session, pos, crop);
        session.helper.assertTrue(
                expected == 0 ? speed == 0 : Math.abs(speed - expected) < 0.06,
                "speed, " + name + ": " + speed + ", not " + expected);
    }

    private static void assertBoneMeal(EventSession session, BlockPos pos, boolean accepted, String name) {
        session.set(pos, WHEAT);
        BonemealEvent event = NeoForge.EVENT_BUS.post(
                new BonemealEvent(null, session.level, pos, WHEAT, new ItemStack(Items.BONE_MEAL)));
        session.set(pos, AIR);
        session.helper.assertValueEqual(event.isCanceled(), !accepted, "bone meal refused, " + name);
    }

    /** Usually 36 degrees with another condition, and 48 in the heatwave, where only wet farmland helps. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void boneMealWorksOnBothHalvesOfAPitcherCrop(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            session.later(() -> TestClimate.startEvent(null));
            BlockPos lower = session.at(8, 0, 8);
            BlockState crop = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 3);
            TestClimate.startEvent(12f);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.step(1);
            for (BlockState soil : List.of(DRY, WET)) {
                session.set(lower.below(), soil);
                session.set(lower, crop);
                session.set(lower.above(), crop.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER));
                for (BlockPos half : List.of(lower, lower.above())) {
                    BonemealEvent event = NeoForge.EVENT_BUS.post(new BonemealEvent(
                            null, session.level, half, session.level.getBlockState(half), new ItemStack(Items.BONE_MEAL)));
                    helper.assertTrue(event.isValidBonemealTarget(), "the test needs a crop that can grow");
                    helper.assertValueEqual(event.isCanceled(), soil == DRY, "refused at " + half + " on " + soil);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whichSoilCounts(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            for (BlockState soil : List.of(
                    DRY.setValue(FarmBlock.MOISTURE, 1),
                    TestPlants.FARMLAND.get().defaultBlockState().setValue(FarmBlock.MOISTURE, 3),
                    TestPlants.FERTILE_SOIL.get().defaultBlockState())) {
                session.set(pos.below(), soil);
                assertSpeed(session, pos, WHEAT, 1.25, "on " + soil);
            }
            for (BlockState soil : List.of(
                    DRY,
                    TestPlants.FARMLAND.get().defaultBlockState(),
                    Blocks.GRASS_BLOCK.defaultBlockState(),
                    Blocks.MUD.defaultBlockState())) {
                session.set(pos.below(), soil);
                assertSpeed(session, pos, WHEAT, 0.4, "on " + soil);
            }
            // These do not need farmland, so they gain nothing from it either.
            for (BlockState soil : List.of(Blocks.GRASS_BLOCK.defaultBlockState(), WET)) {
                session.set(pos.below(), soil);
                for (Block plant : List.of(Blocks.SWEET_BERRY_BUSH, Blocks.COCOA, Blocks.CAVE_VINES)) {
                    assertSpeed(session, pos, plant.defaultBlockState(), 0.4, plant + " above " + soil);
                }
            }
        }
        helper.succeed();
    }

    /** Only the warmth of the heatwave is harmless. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void otherConditionsStillCount(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            session.later(() -> TestClimate.startEvent(null));
            BlockPos pos = session.at(8, 0, 8);
            session.set(pos.below(), WET);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            // Usually 24. Another condition makes it 16, 44 or 4, and the heatwave 28, 56 or 16.
            double[][] cases = {{-8, 1.75}, {20, 0}, {-20, 1.75}, {-40, 0}};
            for (double[] each : cases) {
                TestClimate.startEvent((float) each[0]);
                session.step(1);
                assertSpeed(session, pos, WHEAT, each[1], "with " + each[0] + " degrees more");
            }
            TestClimate.startEvent(12f);
            session.run("raureif event stop");
            session.step(1);
            assertSpeed(session, pos, WHEAT, 0.4, "the same warmth without a heatwave");
        }
        helper.succeed();
    }

    /** If a command brings rain. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void rainIsNoSecondBonus(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.run("weather rain 100000");
            session.step(200);
            helper.assertTrue(session.level.isRainingAt(pos.above()), "the test needs rain");
            session.set(pos.below(), WET);
            assertSpeed(session, pos, WHEAT, 1.25, "wet farmland in the rain");
            session.set(pos.below(), DRY);
            assertSpeed(session, pos, WHEAT, 0.5, "dry farmland in the rain");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandTellsWhatHelps(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            session.set(pos.below(), DRY);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            assertCommand(session, pos, "0.4", 36, "0.4", "0.9", "0.9", "wet_farmland");
            session.set(pos, WHEAT);
            assertCommand(session, pos, "0.4", 36, "0.4", "0.9", "0.9", "wet_farmland");
            session.set(pos, AIR);
            session.set(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
            assertCommand(session, pos, "0.4", 36, "0.4", "0.9", "0.9", "wet_farmland");
            // Water does nothing for berries.
            session.set(pos, Blocks.SWEET_BERRY_BUSH.defaultBlockState());
            assertCommand(session, pos, "0.4", 36, "0.4", "0.9", "0.9", "faster_with_roof");
            for (BlockState soil : List.of(DRY, WET)) {
                session.set(pos.below(), soil);
                assertCommand(session, pos, "0.4", 36, "0.4", "0.9", "0.9", "faster_with_roof");
            }
        }
        try (EventSession session = summer(helper, Biomes.SNOWY_PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.set(pos.below(), DRY);
            assertCommand(session, pos, "1.2", 20, "1.2", "1.2", "1.2", "good");
            session.set(pos.below(), WET);
            assertCommand(session, pos, "1.5", 20, "1.5", "1.5", "1.5", "good");
        }
        try (EventSession session = summer(helper, Biomes.DESERT)) {
            BlockPos pos = session.at(8, 0, 8);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.set(pos.below(), DRY);
            assertCommand(session, pos, "0.0", 60, "0.0", "0.3", "0.3", "shade");
            session.set(pos.above(5), GLASS);
            assertCommand(session, pos, "0.3", 60, "0.0", "0.3", "0.3", "wet_farmland");
            session.set(pos.below(), WET);
            assertCommand(session, pos, "0.8", 60, "0.0", "0.8", "0.8", "best");
        }
        helper.succeed();
    }

    private static void assertCommand(
            EventSession session,
            BlockPos pos,
            String now,
            int temperature,
            String open,
            String roof,
            String heated,
            String advice) {
        String prefix = "commands.raureif_wetter.growth.";
        session.helper.assertValueEqual(
                session.run("execute positioned " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                        + " run raureif growth"),
                List.of(
                        Component.translatable(
                                        prefix + "here", Component.translatable(prefix + "crops"), now, temperature)
                                .getString(),
                        Component.translatable(prefix + "options", open, roof, heated).getString(),
                        Component.translatable(prefix + "advice." + advice).getString()),
                "answer of the command");
    }

    // Farmland

    /** About twice as fast. Everything else about farmland is as in the normal game. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void farmlandDriesTwiceAsFast(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            BlockPos pos = session.at(8, 0, 8);
            for (Block farmland : List.of(Blocks.FARMLAND, TestPlants.FARMLAND.get())) {
                BlockState wet = farmland.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
                List<Integer> usual = List.of(6, 5, 4, 3, 2, 1, 0, -1);
                session.set(pos, wet);
                helper.assertValueEqual(moisture(session, pos, 8), usual, "usual steps of " + farmland);
                session.begin(WeatherEvent.HEATWAVE, 1_000);
                session.set(pos, wet);
                helper.assertValueEqual(moisture(session, pos, 5), List.of(5, 3, 1, 0, -1), "steps in the heat");
                session.set(pos, wet.setValue(FarmBlock.MOISTURE, 6));
                helper.assertValueEqual(moisture(session, pos, 4), List.of(4, 2, 0, -1), "steps from 6");

                // Below a crop, it stays farmland.
                session.set(pos, farmland.defaultBlockState());
                session.set(pos.above(), WHEAT);
                helper.assertValueEqual(moisture(session, pos, 3), List.of(0, 0, 0), "below wheat");
                session.set(pos.above(), AIR);

                // With water, it gets wet at once and stays so.
                session.set(pos.east(4), WATER);
                helper.assertValueEqual(moisture(session, pos, 3), List.of(7, 7, 7), "4 blocks from water");
                session.set(pos.east(4), AIR);
                session.run("weather rain 100000");
                session.step(200);
                session.set(pos, farmland.defaultBlockState());
                helper.assertValueEqual(moisture(session, pos, 2), List.of(7, 7), "in the rain of a command");
                session.run("weather clear 1000000");
                session.step(1_000);
                session.set(pos, wet);
                helper.assertValueEqual(moisture(session, pos, 8), usual, "afterwards");
            }
        }
        helper.succeed();
    }

    /** After each random tick. -1 for dirt. */
    private static List<Integer> moisture(EventSession session, BlockPos pos, int ticks) {
        List<Integer> result = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            session.level.getBlockState(pos).randomTick(session.level, pos, session.level.random);
            BlockState state = session.level.getBlockState(pos);
            result.add(state.hasProperty(FarmBlock.MOISTURE) ? state.getValue(FarmBlock.MOISTURE) : -1);
        }
        return result;
    }

    /** Neither the class of the game, nor one that another mod has rewritten, must look as if the mixin worked. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void missingMixinIsNoticed(GameTestHelper helper) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream file = FarmBlock.class
                .getClassLoader()
                .getResourceAsStream(FarmBlock.class.getName().replace('.', '/') + ".class")) {
            new ClassReader(file).accept(node, 0);
        }
        helper.assertFalse(FarmlandMixinPlugin.isIn(node), "in the original class");
        MethodNode handler = new MethodNode();
        handler.name = "wrapOperation$abc000$raureif_wetter$dryFaster";
        node.methods.add(handler);
        helper.assertTrue(FarmlandMixinPlugin.isIn(node), "with the mixin");
        MethodNode target = node.methods.stream()
                .filter(method -> method.name.equals("randomTick"))
                .findAny()
                .orElseThrow();
        for (AbstractInsnNode instruction : target.instructions) {
            if (instruction instanceof MethodInsnNode call && call.name.equals("setBlock")) {
                call.name = "redirect$abc000$othermod$other";
            }
        }
        helper.assertTrue(FarmlandMixinPlugin.isIn(node), "if another mod has redirected the same calls");
        target.instructions.clear();
        helper.assertFalse(FarmlandMixinPlugin.isIn(node), "if another mod has replaced the method");
        helper.assertTrue(FarmlandMixinPlugin.isApplied(), "in the running game");
        helper.succeed();
    }

    // Snow, ice and bees

    /** On frozen peaks, it is -6 by day in summer, and 6 in a heatwave. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eternalSnowAndIceStay(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.FROZEN_PEAKS)) {
            session.floor(-2, Blocks.STONE.defaultBlockState());
            session.floor(-1, Blocks.STONE.defaultBlockState());
            BlockPos snow = session.at(3, 0, 3);
            BlockPos bare = session.at(5, 0, 3);
            BlockPos ice = session.at(8, -1, 8);
            BlockPos pond = session.at(11, -1, 8);
            session.set(snow, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 4));
            session.set(ice, WATER);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            float now = ClimateApi.get().dayTemperature(session.level, snow);
            helper.assertTrue(Math.abs(now - 6) < 0.1, "the test needs 6 degrees: " + now);
            turns(session, ice);
            session.assertBlock(ice, Blocks.ICE, "still water freezes as usual");
            session.set(pond, WATER);
            turns(session, snow, bare, ice, pond);
            helper.assertValueEqual(
                    session.level.getBlockState(snow).getValue(SnowLayerBlock.LAYERS), 4, "layers of snow");
            session.assertBlock(ice, Blocks.ICE, "ice in the heatwave");
            session.assertBlock(pond, Blocks.ICE, "a pond, as in chunks that are not loaded");

            // It would fall as rain now, so no snow must come out of it.
            session.run("weather rain 100000");
            session.step(200);
            helper.assertTrue(Snowfall.INSTANCE.isRainy(session.level, bare), "rain on the screen");
            turns(session, bare, snow);
            session.assertBlock(bare, Blocks.AIR, "bare ground in the rain");
            session.assertBlock(snow, Blocks.SNOW, "snow in the rain");
        }
        // In plains, everything melts as usual.
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            session.floor(-1, Blocks.STONE.defaultBlockState());
            BlockPos snow = session.at(3, 0, 3);
            session.set(snow, Blocks.SNOW.defaultBlockState());
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            turns(session, snow);
            session.assertBlock(snow, Blocks.AIR, "snow in plains");
        }
        helper.succeed();
    }

    private static void turns(EventSession session, BlockPos... places) {
        ChangeBudget noLimit = new ChangeBudget(1_000);
        for (int turn = 0; turn < 60; turn++) {
            for (BlockPos pos : places) {
                SnowLayers.INSTANCE.turn(session.level, pos.getX(), pos.getZ(), session.level.random, noLimit);
                WaterIce.INSTANCE.turn(session.level, pos.getX(), pos.getZ(), session.level.random, noLimit);
            }
        }
    }

    /** An operator can start one in any season. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void beesDoNotWakeUp(GameTestHelper helper) {
        try (EventSession session = summer(helper, Biomes.PLAINS)) {
            session.setDate("winter", 19);
            BlockPos hive = session.at(8, 0, 8);
            helper.assertTrue(HiveRest.INSTANCE.isResting(session.level, hive, false), "in winter");
            session.run("raureif event start heatwave");
            session.step(1);
            float now = ClimateApi.get().temperature(session.level, hive);
            helper.assertTrue(now > 9, "the test needs a warm day: " + now);
            for (boolean resting : new boolean[] {true, false}) {
                helper.assertTrue(HiveRest.INSTANCE.isResting(session.level, hive, resting), "in the heatwave");
            }
            session.set(hive.above(5), GLASS);
            session.set(hive.east(3), CAMPFIRE);
            helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, hive, true), "with a roof and heat");
            session.setDate("summer", 19);
            session.begin(WeatherEvent.HEATWAVE, LASTS);
            session.set(hive.above(5), AIR);
            session.set(hive.east(3), AIR);
            helper.assertFalse(HiveRest.INSTANCE.isResting(session.level, hive, true), "in summer");
        }
        helper.succeed();
    }
}
