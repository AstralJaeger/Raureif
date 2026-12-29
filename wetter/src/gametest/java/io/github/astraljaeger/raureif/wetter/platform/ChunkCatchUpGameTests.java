package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.PastWeather;
import io.github.astraljaeger.raureif.wetter.domain.PlannedWeather;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherLog;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Brings two chunks up to date that were left at some time. Each test runs within one tick and undoes its changes through
 * {@link Session}. The random numbers are fixed.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class ChunkCatchUpGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "chunk_catch_up";
    private static final long DAY = 24_000;

    /** With 36 days per season. Days count from 0, and all of these are in the third year. */
    private static final int YEAR = 144;

    private static final int WINTER = 2 * YEAR + 126;
    private static final int SUMMER = 2 * YEAR + 54;

    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private ChunkCatchUpGameTests() {}

    // Snow

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void winterToSummerLeavesNoSnow(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, Biomes.TAIGA, Biomes.SNOWY_PLAINS)) {
                session.setBiome(biome);
                for (int years : new int[] {0, 1, 5}) {
                    session.floor(GRASS.setValue(BlockStateProperties.SNOWY, true));
                    session.layEverywhere(4);
                    session.setDay(SUMMER);
                    session.catchUpAll(session.visited(Math.max(0, SUMMER - 72 - years * YEAR) * DAY));
                    helper.assertValueEqual(session.white(), 0, biome.location().getPath() + ", snow in summer");
                    session.assertGround(GRASS);
                }
            }
            // A chunk that nobody has ever visited.
            session.layEverywhere(1);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.white(), 0, "snow without a known time");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void summerToWinterIsWhite(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (long since : new long[] {(WINTER - 72) * DAY, (WINTER - 72 - YEAR) * DAY, GroundTime.UNKNOWN}) {
                session.floor(GRASS);
                session.setDay(WINTER + 9);
                session.catchUpAll(session.visited(since));
                helper.assertTrue(session.white() > 505, "white columns of 512: " + session.white());
                double layers = session.layers() / 512.0;
                helper.assertTrue(layers > 3.3 && layers <= 4, "layers on average: " + layers);
                session.assertGround(GRASS.setValue(BlockStateProperties.SNOWY, true));
            }
        }
        helper.succeed();
    }

    /**
     * One chunk gets its turns all the time, while the other one is left alone and then brought up to date. Nobody must see
     * a border between them. The chances themselves have their own tests, with more columns.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 1_000)
    public static void noBorderToAChunkThatWasLoaded(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.replacePlan();
            // Only the start of a day can be set, so not on a day that crosses 0 degrees.
            int firstDay = 2 * YEAR + 108 + 9;
            for (int days : new int[] {4, 9}) {
                session.floor(GRASS);
                session.setDay(firstDay);
                GroundTime away = session.visited(firstDay * DAY);
                ChangeBudget noLimit = new ChangeBudget(Integer.MAX_VALUE);
                boolean[] blizzard = new boolean[1];
                session.weather.visit(firstDay * DAY, (firstDay + days) * DAY, (from, to, night, falling) -> {
                    for (long time = from; time < to; time += 1_024) {
                        long ticks = Math.min(1_024, to - time);
                        session.setDay((int) (time / DAY));
                        session.level.setDayTime(night ? 18_000 : 6_000);
                        if (falling == Falling.HEAVY) {
                            session.startBlizzard();
                            blizzard[0] = true;
                        } else {
                            session.stopEvents();
                        }
                        session.level.setRainLevel(falling == Falling.NOTHING ? 0f : 1f);
                        for (BlockPos column : session.columns(0)) {
                            if (session.random.nextInt(4_096) < ticks) {
                                SnowLayers.INSTANCE.turn(
                                        session.level, column.getX(), column.getZ(), session.random, noLimit);
                            }
                        }
                    }
                });
                session.stopEvents();
                helper.assertTrue(blizzard[0] || days < 9, "the test needs a blizzard");
                session.setDay(firstDay + days);
                session.catchUp(1, away);
                int[] live = session.depths(0);
                int[] caughtUp = session.depths(1);
                String both = "after " + days + " days: " + Arrays.toString(live) + " and " + Arrays.toString(caughtUp);
                // About three standard errors for the difference of two shares of 256 columns.
                for (int layers = 0; layers <= 4; layers++) {
                    helper.assertTrue(Math.abs(live[layers] - caughtUp[layers]) <= 36, both);
                }
                helper.assertTrue(live[0] < 250, "there must be some snow, " + both);
            }
        }
        helper.succeed();
    }

    /** A blizzard that nobody has seen leaves its fast snow, but no ice, because its cold is gone. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void missedBlizzardOnlyLeavesSnow(GameTestHelper helper) {
        int day = 2 * YEAR + 12; // plains at 8 degrees by day, and at 2 at night
        double[] layers = new double[3];
        for (Falling falling : Falling.values()) {
            try (Session session = new Session(helper)) {
                session.floor(GRASS);
                BlockPos lake = session.corner.offset(4, -1, 4);
                for (BlockPos pos : BlockPos.betweenClosed(lake, lake.offset(4, 0, 4))) {
                    session.set(pos.immutable(), WATER);
                }
                session.setDay(day + 1);
                GroundTime away = session.visited(day * DAY);
                long bits = falling == Falling.HEAVY ? 10 : falling == Falling.USUAL ? 2 : 0;
                session.log = WeatherLog.restore(
                        WeatherLog.FORMAT, 1, 36, session.now(), new long[] {day * DAY << 4, day * DAY + 5_000 << 4 | bits});
                session.catchUp(0, away);
                layers[falling.ordinal()] = session.layers() / 231.0;
                helper.assertValueEqual(session.count(Blocks.ICE), 0L, "ice, " + falling);
            }
        }
        helper.assertTrue(layers[0] == 0 && layers[1] == 0, "snow without a blizzard: " + Arrays.toString(layers));
        helper.assertTrue(layers[2] > 3, "layers after a blizzard: " + layers[2]);
        helper.succeed();
    }

    /** One of two neighbours is visited much more often. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void noBorderBetweenVisitsAtDifferentTimes(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            int[] often = new int[5];
            int[] once = new int[5];
            for (int round = 0; round < 4; round++) {
                session.floor(GRASS);
                GroundTime first = session.visited((WINTER - 80) * DAY);
                GroundTime second = session.visited((WINTER - 80) * DAY);
                for (int day = WINTER - 20; day < WINTER - 6; day++) {
                    session.setDay(day);
                    session.catchUp(0, first);
                }
                session.catchUp(1, second);
                for (int layers = 0; layers <= 4; layers++) {
                    often[layers] += session.depths(0)[layers];
                    once[layers] += session.depths(1)[layers];
                }
            }
            for (int layers = 0; layers <= 4; layers++) {
                helper.assertTrue(
                        Math.abs(often[layers] - once[layers]) <= 70,
                        "columns by depth: " + Arrays.toString(often) + " and " + Arrays.toString(once));
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void settingsCount(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setDay(WINTER);
            session.floor(GRASS);
            session.override(WetterConfig.MAX_LAYERS, 1);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.depths(0)[1] + session.depths(0)[0], 256, "columns with one layer at most");

            session.floor(GRASS);
            session.override(WetterConfig.MAX_LAYERS, 4);
            session.rule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT, 0);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.white(), 0, "columns with the game rule for snow at 0");
            session.rule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT, 1);
            session.rule(GameRules.RULE_RANDOMTICKING, 0);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.white(), 0, "columns without random ticks");
            session.rule(GameRules.RULE_RANDOMTICKING, 3);

            // Deeper snow is from players, and stays.
            session.layEverywhere(6);
            session.setDay(SUMMER);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.layers(), 6 * 512, "layers of deep snow");

            // Grass would die, so there is only one layer.
            session.floor(GRASS);
            session.setDay(WINTER);
            session.useWithout(Part.GRASS);
            session.catchUpAll(new GroundTime());
            helper.assertTrue(session.white() > 500, "white without the mixin for grass: " + session.white());
            helper.assertValueEqual(session.layers(), session.white(), "layers without the mixin for grass");
            session.floor(GRASS);
            session.useWithout(Part.SNOW);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.white(), 0, "columns without the mixin for snow");

            session.setBiome(Biomes.DESERT);
            session.useWithout(null);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.white(), 0, "columns in a desert");
        }
        helper.succeed();
    }

    /** Snow lies on the leaves and not below them. If it was there before the tree, it melts. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void treesKeepTheGroundFree(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.floor(GRASS);
            session.columns(0).forEach(pos -> session.set(pos.above(2), Blocks.OAK_LEAVES.defaultBlockState()));
            session.setDay(WINTER);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.depths(0)[0], 256, "columns without snow below leaves");
            helper.assertTrue(session.count(Blocks.SNOW) > 500, "snow on leaves and ground: " + session.count(Blocks.SNOW));
            session.layEverywhere(3);
            session.setDay(SUMMER + YEAR);
            session.catchUpAll(session.visited(WINTER * DAY));
            helper.assertValueEqual(session.count(Blocks.SNOW), 0L, "snow in summer");
        }
        helper.succeed();
    }

    /** Absences of any length in any season, one after the other. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 1_000)
    public static void buildingsAreNeverHarmed(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.TAIGA);
            session.setDay(SUMMER - YEAR);
            session.floor(GRASS);
            BlockPos corner = session.corner;
            List<Block> things = List.of(
                    Blocks.CHEST, Blocks.FURNACE, Blocks.HOPPER, Blocks.BEEHIVE, Blocks.BARREL, Blocks.DAYLIGHT_DETECTOR,
                    Blocks.RAIL, Blocks.REDSTONE_WIRE, Blocks.REPEATER, Blocks.PISTON, Blocks.OBSERVER,
                    Blocks.OAK_SAPLING, Blocks.POPPY, Blocks.SHORT_GRASS, Blocks.OAK_SLAB, Blocks.WHITE_CARPET);
            for (int x = 0; x < 32; x++) {
                session.set(corner.offset(x, 0, 1), things.get(x % 16).defaultBlockState());
                // Crops below glass and in the open, ice of players, and a roof above snow.
                session.set(corner.offset(x, -1, 4), Blocks.FARMLAND.defaultBlockState());
                session.set(corner.offset(x, 0, 4), Blocks.WHEAT.defaultBlockState());
                session.set(corner.offset(x, 0, 6), Blocks.TORCH.defaultBlockState());
                session.set(corner.offset(x, 0, 8), (x < 16 ? Blocks.ICE : Blocks.PACKED_ICE).defaultBlockState());
                session.set(corner.offset(x, 0, 10), Blocks.SNOW.defaultBlockState());
                session.set(corner.offset(x, 3, 10), Blocks.GLASS.defaultBlockState());
                session.set(corner.offset(x, 0, 12), Blocks.GLASS.defaultBlockState());
                session.set(corner.offset(x, -1, 14), Blocks.SNOW_BLOCK.defaultBlockState());
                // On a snow block it grows, but never melts.
                session.set(
                        corner.offset(x, 0, 14),
                        Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 4));
            }
            session.updateLight();
            Map<BlockPos, BlockState> before = session.blocks();
            Map<BlockPos, CompoundTag> data = session.allData();
            helper.assertTrue(data.size() >= 12, "block entities: " + data.size());
            int whitest = 0;
            for (int day : new int[] {
                SUMMER - 5, SUMMER + 60, SUMMER + 61, SUMMER + 72, SUMMER + 90, SUMMER + 144, SUMMER + 220, SUMMER + 720
            }) {
                GroundTime last = session.visited(session.now());
                session.setDay(day);
                session.catchUpAll(last);
                session.blocks().forEach((pos, state) -> {
                    BlockState then = before.get(pos);
                    helper.assertTrue(
                            state == then
                                    || state.is(Blocks.SNOW) && (then.isAir() || then.is(Blocks.SNOW))
                                    || then.hasProperty(BlockStateProperties.SNOWY) && state.is(then.getBlock()),
                            "day " + day + ": " + then + " became " + state);
                    helper.assertFalse(
                            session.level.getBlockTicks().hasScheduledTick(pos, state.getBlock()), "woken up: " + state);
                });
                whitest = Math.max(whitest, session.white());
            }
            helper.assertTrue(whitest > 200, "it must be white in winter: " + whitest);
            helper.assertTrue(session.allData().equals(data), "data of block entities");
            // Light keeps snow away.
            for (int x = 0; x < 32; x++) {
                session.set(corner.offset(x, 0, 6), Blocks.TORCH.defaultBlockState());
            }
            session.setDay(SUMMER + YEAR);
            session.catchUpAll(new GroundTime());
            session.assertSame(before, "in summer");
            session.setDay(WINTER);
            session.catchUpAll(new GroundTime());
            for (int x = 0; x < 32; x++) {
                session.assertBlock(corner.offset(x, 0, 5), Blocks.AIR, "beside a torch");
            }
        }
        helper.succeed();
    }

    // Water

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void lakeFreezesFromTheShoreAndThaws(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.TAIGA);
            session.floor(STONE);
            for (BlockPos pos : BlockPos.betweenClosed(session.corner.offset(1, -3, 1), session.corner.offset(30, -1, 14))) {
                session.set(pos, WATER);
            }
            Map<BlockPos, BlockState> before = session.blocks();
            session.useWithout(Part.SNOW);
            // Taiga crosses 0 degrees at the middle of fall. A short frost only reaches the shore, here with two turns.
            session.setDay(2 * YEAR + 72 + 19);
            session.rule(GameRules.RULE_RANDOMTICKING, 1);
            session.catchUpAll(new GroundTime());
            session.rule(GameRules.RULE_RANDOMTICKING, 3);
            long young = session.count(Blocks.ICE);
            helper.assertTrue(young > 80 && young < 300, "ice after a day of frost: " + young);
            session.setDay(2 * YEAR + 72 + 26);
            session.catchUpAll(new GroundTime());
            helper.assertValueEqual(session.count(Blocks.ICE), 30L * 14, "ice after a week of frost");
            session.assertSurface(before);

            session.setDay(SUMMER + YEAR);
            session.catchUpAll(session.visited(WINTER * DAY));
            session.assertSame(before, "in summer");
            helper.assertFalse(session.chunk(0).hasData(FrozenWater.TYPE), "nothing must be stored any more");
        }
        helper.succeed();
    }

    /** On frozen peaks in summer, it is -6 by day, and 6 in a heatwave. That must make no difference while nobody is there. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatwaveThawsNothingWhileAway(GameTestHelper helper) {
        for (boolean heatwave : new boolean[] {false, true}) {
            try (Session session = new Session(helper)) {
                DimensionDataStorage storage = session.level.getDataStorage();
                WeatherData plan = WeatherData.of(storage);
                session.restore.push(() -> {
                    storage.set(WeatherData.FILE, plan);
                    EventHooks.fireServerTickPost(() -> true, session.server);
                });
                storage.set(WeatherData.FILE, new WeatherData());
                session.setBiome(Biomes.FROZEN_PEAKS);
                session.setDay(SUMMER);
                session.floor(STONE);
                BlockPos lake = session.corner.offset(4, -1, 4);
                for (BlockPos pos : BlockPos.betweenClosed(lake, lake.offset(4, 0, 4))) {
                    session.set(pos.immutable(), WATER);
                }
                if (heatwave) {
                    session.server
                            .getCommands()
                            .performPrefixedCommand(
                                    session.server.createCommandSourceStack().withSuppressedOutput(),
                                    "raureif event start heatwave");
                    EventHooks.fireServerTickPost(() -> true, session.server);
                    float now = ClimateApi.get().dayTemperature(session.level, lake);
                    helper.assertTrue(now > 5 && now < 7, "the test needs a heatwave: " + now);
                }
                session.catchUpAll(new GroundTime());
                String name = heatwave ? " in a heatwave" : " usually";
                helper.assertValueEqual(session.count(Blocks.ICE), 25L, "ice" + name);
                long layers = session.layers();
                helper.assertTrue(layers > 256, "layers of snow" + name + ": " + layers);

                // What lies there now must also stay.
                session.catchUpAll(session.visited((SUMMER - 2) * DAY));
                helper.assertValueEqual(session.count(Blocks.ICE), 25L, "ice 2 days later" + name);
                helper.assertTrue(session.layers() >= layers, "snow 2 days later" + name + ": " + session.layers());
            }
        }
        helper.succeed();
    }

    /** Ice only grows as far as the turns go, also if both chunks ask each other to go on. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void youngIceDoesNotRunAcrossTheBorder(GameTestHelper helper) {
        for (int first : new int[] {0, 1}) {
            try (Session session = new Session(helper)) {
                session.setBiome(Biomes.TAIGA);
                session.useWithout(Part.SNOW);
                session.rule(GameRules.RULE_RANDOMTICKING, 2);
                session.floor(STONE);
                // The shore in the west is in the first chunk, two blocks from the border.
                for (int x = 14; x <= 30; x++) {
                    for (int z = 1; z <= 14; z++) {
                        session.set(session.corner.offset(x, -1, z), WATER);
                        session.set(session.corner.offset(x, -2, z), WATER);
                    }
                }
                // Four or five turns after the middle of fall.
                session.setDay(2 * YEAR + 72 + 19);
                session.catchUpBoth(
                        first, session.visited(0), session.visited(0));
                for (int x = 14; x <= 30; x++) {
                    for (int z = 1; z <= 14; z++) {
                        int distance = Math.min(Math.min(x - 13, 31 - x), Math.min(z, 15 - z));
                        boolean ice = session.level
                                .getBlockState(session.corner.offset(x, -1, z))
                                .is(Blocks.ICE);
                        helper.assertTrue(
                                ice ? distance <= 5 : distance >= 4,
                                "chunk " + first + " first, " + distance + " blocks from the shore: ice " + ice);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** From one chunk into the next, whichever of them is first. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 1_000)
    public static void streamCrossesTheBorder(GameTestHelper helper) {
        for (int i = 0; i < 8; i++) {
            assertCrossesTheBorder(helper, i & 1, (i & 2) > 0, (i & 4) > 0);
        }
        helper.succeed();
    }

    /**
     * @param first the chunk that is brought up to date first
     * @param walls whether the water runs in a channel or on open ground
     * @param shaken whether something wakes up the water in between. What is cut off then dries up until spring.
     */
    private static void assertCrossesTheBorder(GameTestHelper helper, int first, boolean walls, boolean shaken) {
                try (Session session = new Session(helper)) {
                    String name = (walls ? "channel" : "open stream") + ", chunk " + first + " first, shaken " + shaken;
                    session.setBiome(Biomes.SNOWY_PLAINS);
                    session.useWithout(Part.SNOW);
                    session.setDay(SUMMER);
                    session.floor(STONE);
                    // The beginning is in the first chunk, and the water ends in the second one.
                    BlockPos beginning = session.corner.offset(12, walls ? -1 : 0, 8);
                    if (walls) {
                        for (int x = 0; x < 8; x++) {
                            session.set(beginning.east(x), AIR);
                        }
                    }
                    session.pour(beginning);
                    session.flow();
                    Map<BlockPos, BlockState> before = session.blocks();
                    long water = session.count(Blocks.WATER);
                    helper.assertTrue(water >= 8, name + ", water: " + water);

                    session.setDay(WINTER);
                    GroundTime[] times = {session.visited(SUMMER * DAY), session.visited(SUMMER * DAY)};
                    session.remember(times);
                    session.catchUp(first, times[first]);
                    if (shaken) {
                        session.shake();
                    }
                    session.assertNoFlood(before, name + ", one chunk frozen");
                    session.catchUp(1 - first, times[1 - first]);
                    session.goOn(first, times);
                    session.assertNoFlood(before, name + ", frozen");
                    long ice = session.count(Blocks.PACKED_ICE);
                    helper.assertTrue(ice >= (shaken ? 1 : water - 1), name + ", packed ice: " + ice + " of " + water);
                    helper.assertValueEqual(session.count(Blocks.WATER), 0L, name + ", liquid water");

                    session.setDay(SUMMER + YEAR);
                    times = new GroundTime[] {session.visited(WINTER * DAY), session.visited(WINTER * DAY)};
                    session.remember(times);
                    session.catchUp(first, times[first]);
                    if (shaken) {
                        session.shake();
                    }
                    session.assertNoFlood(before, name + ", one chunk thawed");
                    session.catchUp(1 - first, times[1 - first]);
                    session.goOn(first, times);
                    session.shake();
                    session.assertSame(before, name + ", thawed");
                }
    }

    /**
     * Too few turns are no reason to wait. Otherwise a stream would get them again with every look at it. This one runs
     * into the second chunk and around a wall back into the first, so the chunks could also wait for each other.
     */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true, timeoutTicks = 400)
    public static void youngFrostDoesNotFreezeAllOfAStream(GameTestHelper helper) {
        for (int first : new int[] {0, 1}) {
            try (Session session = new Session(helper)) {
                session.setBiome(Biomes.SNOWY_PLAINS);
                session.useWithout(Part.SNOW);
                session.setDay(SUMMER);
                session.floor(STONE);
                for (int x = 0; x < 32; x++) {
                    session.set(session.corner.offset(x, 0, 0), STONE);
                    session.set(session.corner.offset(x, 0, 15), STONE);
                }
                for (int x = 6; x < 16; x++) {
                    session.set(session.corner.offset(x, 0, 7), STONE);
                }
                BlockPos spring = session.corner.offset(15, 0, 8);
                session.pour(spring);
                session.flow();
                Map<BlockPos, BlockState> before = session.blocks();
                session.assertBlock(session.corner.offset(15, 0, 6), Blocks.WATER, "back in the first chunk");

                // The first day in fall on which the stream has had two turns or a few more.
                session.rule(GameRules.RULE_RANDOMTICKING, 1);
                double turns = 0;
                for (int day = SUMMER; turns < 2 && day < WINTER; day++) {
                    session.setDay(day);
                    session.follow();
                    session.history.prepare(session.level, session.corner, session.log);
                    turns = session.history.turnsInFrost(
                            session.history.start(SUMMER * DAY), session.history.offset(session.level, spring), true);
                }
                helper.assertTrue(turns >= 2 && turns < 5, "turns of the stream: " + turns);

                // Each column rounds its turns, which can add one each time the stream crosses the border.
                Map<BlockPos, BlockState> most = session.afterTurns((int) Math.ceil(turns) + 2);
                helper.assertTrue(
                        before.keySet().stream().anyMatch(pos -> before.get(pos).is(Blocks.WATER) && !isFrozen(most, pos)),
                        "some of the stream must still be liquid");
                before.forEach(session::set);
                session.assertSame(before, "as it was");

                GroundTime[] times = {session.visited(SUMMER * DAY), session.visited(SUMMER * DAY)};
                session.catchUpBoth(first, times);
                Map<BlockPos, BlockState> frozen = session.blocks();
                session.assertBlock(spring, Blocks.ICE, "spring");
                session.assertBlock(spring.east(), Blocks.PACKED_ICE, "next to the spring, in the second chunk");
                long ice = frozen.keySet().stream().filter(pos -> isFrozen(frozen, pos)).count();
                for (BlockPos pos : before.keySet()) {
                    helper.assertTrue(
                            !isFrozen(frozen, pos) || isFrozen(most, pos),
                            "frozen too early after " + turns + " turns, chunk " + first + " first: "
                                    + pos.subtract(session.corner) + " of " + ice);
                }
                for (GroundTime time : times) {
                    helper.assertFalse(time.streamsWait, "must not wait, chunk " + first + " first");
                    time.rest = null;
                }
                for (int i = 0; i < 10; i++) {
                    session.goOn(first, times);
                }
                session.assertSame(frozen, "after more looks, chunk " + first + " first");

                // Its own old time is no reason to wait either.
                times[0] = session.visited(session.now() - DAY / 2);
                session.remember(times);
                session.catchUp(0, times[0]);
                helper.assertFalse(times[0].streamsWait, "must not wait for itself");
            }
        }
        helper.succeed();
    }

    private static boolean isFrozen(Map<BlockPos, BlockState> blocks, BlockPos pos) {
        return blocks.get(pos).is(Blocks.ICE) || blocks.get(pos).is(Blocks.PACKED_ICE);
    }

    /** A stream that cannot thaw now keeps its time, so it is done later, also after the server was stopped. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waitingStreamKeepsItsTime(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.useWithout(Part.SNOW);
            session.setDay(SUMMER);
            session.floor(STONE);
            BlockPos pos = session.corner.offset(5, -1, 5);
            for (int x = 0; x < 5; x++) {
                session.set(pos.east(x), AIR);
            }
            session.pour(pos);
            session.flow();
            Map<BlockPos, BlockState> before = session.blocks();
            session.setDay(WINTER);
            session.catchUpAll(new GroundTime());
            session.assertBlock(pos.east(2), Blocks.PACKED_ICE, "in winter");
            BlockPos rail = pos.east(2).above();
            session.set(rail, Blocks.RAIL.defaultBlockState());
            session.setDay(SUMMER + YEAR);
            GroundTime time = session.visited(WINTER * DAY);
            session.catchUp(0, time);
            session.assertBlock(pos, Blocks.ICE, "beginning of the stream below a rail");
            helper.assertTrue(time.streamsWait, "must wait");
            helper.assertValueEqual(time.streams, WINTER * DAY, "time of the stream");
            helper.assertValueEqual(time.ground, session.now(), "time of the rest");
            time.live(session.now() + 5);
            helper.assertValueEqual(time.streams, WINTER * DAY, "time of the stream after a turn");
            time.ground = session.now();

            // Through the files of the game.
            LevelChunk chunk = session.chunk(0);
            chunk.setData(GroundTime.TYPE, time);
            CompoundTag saved = ChunkSerializer.write(session.level, chunk);
            CompoundTag stored = saved.getCompound("neoforge:attachments").getCompound("raureif_wetter:ground_time");
            helper.assertValueEqual(stored.getInt("version"), 1, "format version");
            GroundTime loaded = session.load(saved);
            helper.assertTrue(loaded.streamsWait, "must still wait");
            helper.assertValueEqual(loaded.streams, time.streams, "loaded time of the stream");
            helper.assertValueEqual(loaded.ground, time.ground, "loaded time of the rest");
            helper.assertFalse(loaded.isStale(session.now(), session.log.era(), 0), "the same era");
            helper.assertTrue(loaded.isStale(session.now(), session.log.era() + 1, 0), "another era");
            helper.assertTrue(loaded.isStale(session.now() - 1, session.log.era(), 1_000), "from the future");
            stored.putInt("version", 2);
            helper.assertValueEqual(session.load(saved).ground, GroundTime.UNKNOWN, "from a later version");

            session.set(rail, AIR);
            helper.assertTrue(
                    session.chunks.goOn(session.level, chunk, loaded, session.history, session.random), "must change");
            session.flow();
            session.assertSame(before, "without the rail");
            helper.assertFalse(loaded.streamsWait, "must not wait any more");
            helper.assertValueEqual(loaded.streams, session.now(), "time of the stream afterwards");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatThawsIceWhileAway(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.TAIGA);
            session.floor(STONE);
            BlockPos cold = session.corner.offset(2, -1, 2);
            BlockPos warm = session.corner.offset(28, -1, 12);
            session.set(cold, WATER);
            session.set(warm, WATER);
            session.setDay(WINTER);
            session.catchUpAll(new GroundTime());
            session.assertBlock(warm, Blocks.ICE, "without heat");
            session.set(warm.west(4), Blocks.MAGMA_BLOCK.defaultBlockState());
            session.setDay(WINTER + 1);
            session.catchUpAll(session.visited(WINTER * DAY));
            session.assertBlock(warm, Blocks.WATER, "with heat");
            session.assertBlock(cold, Blocks.ICE, "far from the heat");
            session.catchUpAll(new GroundTime());
            session.assertBlock(warm, Blocks.WATER, "with heat, for a whole year");
        }
        helper.succeed();
    }

    /** The world generator puts ice on all water in cold biomes. It must thaw, but nothing that is part of a building. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void generatedIceThawsUnlessInDoubt(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.setDay(SUMMER);
            BlockPos shallow = session.corner.offset(3, -1, 3);
            BlockPos river = session.corner.offset(8, -1, 3);
            BlockPos iceberg = session.corner.offset(3, -1, 8);
            BlockPos open = session.corner.offset(8, 0, 8);
            Runnable build = () -> {
                session.floor(STONE);
                for (BlockPos pos : List.of(shallow, river, river.east(), iceberg, open)) {
                    session.set(pos, Blocks.ICE.defaultBlockState());
                }
                session.set(iceberg.below(), Blocks.PACKED_ICE.defaultBlockState());
            };
            LevelChunk chunk = session.chunk(0);
            long inhabited = chunk.getInhabitedTime();
            Map<Structure, LongSet> references = chunk.getAllReferences();
            session.restore.push(() -> {
                chunk.setInhabitedTime(inhabited);
                chunk.setAllReferences(references);
            });
            chunk.setInhabitedTime(0);
            chunk.setAllReferences(Map.of());

            build.run();
            session.catchUp(0, GroundTime.ofNewChunk());
            for (BlockPos pos : List.of(shallow, river, river.east())) {
                session.assertBlock(pos, Blocks.WATER, "generated ice in summer");
            }
            session.assertBlock(iceberg, Blocks.ICE, "ice on packed ice");
            session.assertBlock(open, Blocks.ICE, "ice that holds nothing back");

            build.run();
            session.catchUp(0, new GroundTime());
            session.assertBlock(shallow, Blocks.ICE, "ice in a chunk from before Wetter");

            var structures = session.level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            for (Map.Entry<ResourceKey<Structure>, Boolean> each : Map.of(
                            BuiltinStructures.IGLOO, false,
                            BuiltinStructures.VILLAGE_SNOWY, false,
                            BuiltinStructures.MINESHAFT, true,
                            BuiltinStructures.ANCIENT_CITY, true)
                    .entrySet()) {
                build.run();
                chunk.setAllReferences(Map.of(
                        structures.getOrThrow(each.getKey()), LongSet.of(0L)));
                session.catchUp(0, GroundTime.ofNewChunk());
                session.assertBlock(
                        shallow,
                        each.getValue() ? Blocks.WATER : Blocks.ICE,
                        "ice near " + each.getKey().location());
            }
            chunk.setAllReferences(Map.of());

            build.run();
            chunk.setInhabitedTime(10_000);
            GroundTime late = GroundTime.ofNewChunk();
            session.catchUp(0, late);
            session.assertBlock(shallow, Blocks.ICE, "ice where players have been for a while");
            helper.assertFalse(late.generated, "must only be asked once");
        }
        helper.succeed();
    }

    // Saved data

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void damagedWeatherLogIsReplaced(GameTestHelper helper) throws IOException {
        ServerLevel level = helper.getLevel();
        Path folder = level.getServer().getWorldPath(LevelResource.ROOT).resolve("raureif-weather-log-test");
        Path file = folder.resolve(WeatherLogData.FILE + ".dat");
        Files.createDirectories(folder);
        try {
            WeatherLog good = new WeatherLog(77);
            for (long time = 0; time < 5_000; time++) {
                good.record(
                        time,
                        36,
                        time % 2_000 > 1_000,
                        time > 4_000 ? Falling.HEAVY : time > 3_000 ? Falling.USUAL : Falling.NOTHING);
            }
            CompoundTag tag = new CompoundTag();
            tag.putInt("format", 2);
            tag.putInt("era", good.era());
            tag.putInt("season_length", 36);
            tag.putLong("last", good.last());
            tag.putLongArray("entries", good.entries());
            WeatherLog loaded = load(level, folder, file, tag);
            helper.assertValueEqual(loaded.era(), good.era(), "era");
            helper.assertTrue(Arrays.equals(loaded.entries(), good.entries()), "entries");

            // From before blizzards were written down: dry, then rain from tick 3001 on.
            CompoundTag old = tag.copy();
            old.putInt("format", 1);
            old.putLongArray("entries", new long[] {0, 3_001L << 3 | 2});
            List<String> parts = new ArrayList<>();
            load(level, folder, file, old)
                    .orElse((from, to, visitor) -> parts.add("unknown"))
                    .visit(0, 5_000, (from, to, night, falling) -> parts.add(from + " " + to + " " + falling));
            helper.assertValueEqual(parts, List.of("0 3001 NOTHING", "3001 5000 USUAL"), "a log of an older version");

            List<Consumer<CompoundTag>> damages = List.of(
                    broken -> broken.putInt("format", 3),
                    broken -> broken.remove("entries"),
                    broken -> broken.putString("entries", "none"),
                    broken -> broken.putInt("season_length", 0),
                    broken -> broken.putLong("last", 5),
                    broken -> broken.putLongArray("entries", new long[] {80, 8}));
            for (int i = 0; i < damages.size(); i++) {
                CompoundTag broken = tag.copy();
                damages.get(i).accept(broken);
                helper.assertValueEqual(load(level, folder, file, broken).entries().length, 0, "entries after damage " + i);
            }
            Files.write(file, new byte[] {1, 2, 3});
            helper.assertValueEqual(storage(level, folder).log().entries().length, 0, "entries of a broken file");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(folder);
        }
        helper.succeed();
    }

    private static WeatherLog load(ServerLevel level, Path folder, Path file, CompoundTag data) throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.put("data", data);
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        NbtIo.writeCompressed(tag, file);
        return storage(level, folder).log();
    }

    private static WeatherLogData storage(ServerLevel level, Path folder) {
        return WeatherLogData.of(new DimensionDataStorage(
                folder.toFile(), level.getServer().getFixerUpper(), level.registryAccess()));
    }

    /**
     * Two chunks high above the ground, completely covered by the floor, so that nothing below them changes. They are
     * empty before and afterwards.
     */
    private static final class Session implements AutoCloseable {
        private static final int FLOOR = 199;
        private static final int LOWEST = -5;
        private static final int HIGHEST = 5;
        private static final int LENGTH = 36;
        private static final int LONGEST_SEASON = 1_000;
        private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;

        /** The first place above the floor. */
        private final BlockPos corner;

        private final RandomSource random = RandomSource.create(42);
        private final Deque<Runnable> restore = new ArrayDeque<>();
        /** The same in every world, whatever its seed is. */
        private final PastWeather weather =
                new PlannedWeather(42, "minecraft:overworld", LENGTH, 2_400, WeatherEvent::defaultMaximum);

        private WeatherLog log;
        private final ClimateHistory history = new ClimateHistory(ClimateApi.get());
        private ChunkCatchUp chunks = new ChunkCatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE);
        private long fluidTime;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            BlockPos pos = helper.absolutePos(BlockPos.ZERO);
            corner = new BlockPos(pos.getX() >> 4 << 4, FLOOR + 1, pos.getZ() >> 4 << 4);
            for (int x = -1; x <= 2; x++) {
                for (int z = -1; z <= 1; z++) {
                    level.getChunk((corner.getX() >> 4) + x, (corner.getZ() >> 4) + z);
                }
            }
            fluidTime = level.getGameTime();
            float rain = level.getRainLevel(1f);
            long dayTime = level.getDayTime();
            boolean frozen = server.tickRateManager().isFrozen();
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                level.setRainLevel(rain);
                level.setDayTime(dayTime);
                clear();
                chunk(0).removeData(GroundTime.TYPE);
                chunk(1).removeData(GroundTime.TYPE);
                freeze(frozen);
            });
            override(KernCalendar.setting("calendar.seasonLengthDays"), LENGTH);
            override(KernCalendar.setting("climate.altitudeCooling"), false);
            override(WetterConfig.SNOW, true);
            override(WetterConfig.MAX_LAYERS, 4);
            override(WetterConfig.ICE_DISTANCE, 0);
            rule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT, 1);
            rule(GameRules.RULE_RANDOMTICKING, 3);
            level.setRainLevel(0f);
            level.setDayTime(6_000);
            freeze(true); // the calendar must not run on
            setBiome(Biomes.PLAINS);
            clear();
            updateLight(); // of the torches in a test before this one
            TestChunks.waitForEntities(helper, corner, corner.offset(31, 0, 15));
        }

        private void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void rule(GameRules.Key<GameRules.IntegerValue> key, int value) {
            GameRules.IntegerValue rule = level.getGameRules().getRule(key);
            int previous = rule.get();
            restore.push(() -> rule.set(previous, server));
            rule.set(value, server);
        }

        /** @param part the only one that is missing, or null */
        void useWithout(Part part) {
            SnowLayers snow = new SnowLayers(ClimateApi.get(), Snowfall.INSTANCE, each -> each != part);
            WaterIce ice = new WaterIce(ClimateApi.get(), Snowfall.INSTANCE, each -> each != part);
            chunks = new ChunkCatchUp(ClimateApi.get(), snow, ice);
        }

        /** To the start of any day since the world was created. The command itself stays within a year. */
        void setDay(int day) {
            ModConfigSpec.ConfigValue<Integer> length = KernCalendar.setting("calendar.seasonLengthDays");
            length.set(LONGEST_SEASON);
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set "
                                    + List.of("spring", "summer", "fall", "winter").get(day / LONGEST_SEASON) + " "
                                    + (day % LONGEST_SEASON + 1));
            length.set(LENGTH);
            helper.assertValueEqual(now(), day * DAY, "calendar time");
        }

        long now() {
            return ClimateApi.get().calendarTime(level);
        }

        /** A real one. Ends with the next change of the date. */
        void startBlizzard() {
            command("raureif event start blizzard");
            // Kern notices it after the snow has begun.
            EventHooks.fireServerTickPost(() -> true, server);
            EventHooks.fireServerTickPost(() -> true, server);
            helper.assertTrue(Blizzard.isRaging(ClimateApi.get(), level), "the blizzard must be active");
        }

        void stopEvents() {
            command("raureif event stop");
            EventHooks.fireServerTickPost(() -> true, server);
            EventHooks.fireServerTickPost(() -> true, server);
            helper.assertFalse(Blizzard.isRaging(ClimateApi.get(), level), "the blizzard must be over");
        }

        private void command(String text) {
            server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text);
        }

        /** Without events that are planned, and without the weather of commands afterwards. */
        private void replacePlan() {
            DimensionDataStorage storage = level.getDataStorage();
            WeatherData plan = WeatherData.of(storage);
            ServerLevelData data = (ServerLevelData) level.getLevelData();
            int clear = data.getClearWeatherTime();
            int rainTime = data.getRainTime();
            int thunderTime = data.getThunderTime();
            boolean raining = data.isRaining();
            boolean thundering = data.isThundering();
            GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            boolean cycle = rule.get();
            rule.set(true, server);
            restore.push(() -> {
                rule.set(cycle, server);
                storage.set(WeatherData.FILE, plan);
                level.setWeatherParameters(clear, rainTime, raining, thundering);
                data.setThunderTime(thunderTime);
                EventHooks.fireServerTickPost(() -> true, server);
            });
            storage.set(WeatherData.FILE, new WeatherData());
            level.setWeatherParameters(0, 0, false, false); // the server of the tests keeps the sky clear
            EventHooks.fireServerTickPost(() -> true, server); // after loading, Wetter looks at the sky first
        }

        /** Fills the log as if the server had been running all the time. */
        private void follow() {
            if (log != null && log.last() == now()) {
                return;
            }
            List<Long> entries = new ArrayList<>();
            weather.visit(
                    Math.max(0, now() - WeatherLog.DAYS * DAY),
                    now() + 1,
                    (from, to, night, falling) -> entries.add(from << 4
                            | (night ? 1 : 0)
                            | (falling == Falling.HEAVY ? 10 : falling == Falling.USUAL ? 2 : 0)));
            log = WeatherLog.restore(
                    WeatherLog.FORMAT, 1, LENGTH, now(), entries.stream().mapToLong(Long::longValue).toArray());
        }

        /** @param time in calendar ticks */
        GroundTime visited(long time) {
            follow();
            GroundTime result = new GroundTime();
            result.enter(now(), log.era());
            result.ground = time;
            result.streams = time;
            return result;
        }

        ChunkCatchUp.Result catchUp(int index, GroundTime time) {
            follow();
            time.enter(now(), log.era());
            history.prepare(level, corner, log);
            return chunks.run(level, chunk(index), time, history, random);
        }

        /** Both chunks, each with this time. */
        void catchUpAll(GroundTime time) {
            follow();
            GroundTime other = new GroundTime();
            other.enter(now(), log.era());
            other.ground = time.ground;
            other.streams = time.streams;
            catchUpBoth(0, time, other);
        }

        /** One after the other. Then lakes and streams go on across the border, for as long as anything changes. */
        void catchUpBoth(int first, GroundTime... times) {
            remember(times);
            catchUp(first, times[first]);
            catchUp(1 - first, times[1 - first]);
            goOn(first, times);
        }

        /** With the chunks themselves, because they look for the times of their neighbours there. */
        void remember(GroundTime... times) {
            for (int index = 0; index < 2; index++) {
                chunk(index).setData(GroundTime.TYPE, times[index]);
            }
        }

        void goOn(int first, GroundTime... times) {
            for (int i = first; chunks.goOn(level, chunk(i % 2), times[i % 2], history, random) || i <= first; i++) {
                helper.assertTrue(i < 1_000, "must come to an end");
            }
        }

        LevelChunk chunk(int index) {
            return level.getChunk((corner.getX() >> 4) + index, corner.getZ() >> 4);
        }

        void setBiome(ResourceKey<Biome> biome) {
            ResourceKey<Biome> before = level.getBiome(corner).unwrapKey().orElseThrow();
            if (before != biome) {
                restore.push(() -> fillBiome(before));
                fillBiome(biome);
            }
            helper.assertTrue(level.getBiome(corner.offset(20, 0, 8)).is(biome), "biome must be " + biome.location());
        }

        private void fillBiome(ResourceKey<Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            corner.offset(-4, -8, -4),
                            corner.offset(35, 8, 19),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        private Iterable<BlockPos> box() {
            return BlockPos.betweenClosed(corner.offset(0, LOWEST, 0), corner.offset(31, HIGHEST, 15));
        }

        /** The places right above the floor. */
        List<BlockPos> columns(int index) {
            List<BlockPos> columns = new ArrayList<>();
            for (BlockPos pos :
                    BlockPos.betweenClosed(corner.offset(index * 16, 0, 0), corner.offset(index * 16 + 15, 0, 15))) {
                columns.add(pos.immutable());
            }
            return columns;
        }

        void clear() {
            for (BlockPos pos : box()) {
                set(pos, AIR);
            }
            BoundingBox all =
                    BoundingBox.fromCorners(corner.offset(-1, LOWEST - 1, -1), corner.offset(32, HIGHEST + 1, 16));
            level.getFluidTicks().clearArea(all);
            level.getBlockTicks().clearArea(all);
        }

        /** Stone with something on top, and nothing on it. */
        void floor(BlockState top) {
            for (BlockPos pos : box()) {
                int y = pos.getY() - corner.getY();
                set(pos, y < -1 ? STONE : y == -1 ? top : AIR);
            }
        }

        /** Nothing around it is updated. */
        void set(BlockPos pos, BlockState state) {
            if (level.getBlockEntity(pos) != null) {
                level.removeBlockEntity(pos); // so that nothing drops
            }
            level.setBlock(pos, state, QUIETLY);
            if (state == WATER) {
                level.getFluidTicks().clearArea(new BoundingBox(pos));
            }
        }

        void layEverywhere(int layers) {
            for (int index = 0; index < 2; index++) {
                columns(index).forEach(
                        pos -> set(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers)));
            }
        }

        /** Number of columns with 0 to 7 layers. */
        int[] depths(int index) {
            int[] depths = new int[9];
            for (BlockPos pos : columns(index)) {
                BlockState state = level.getBlockState(pos);
                depths[state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 0]++;
            }
            return depths;
        }

        int white() {
            return 512 - depths(0)[0] - depths(1)[0];
        }

        int layers() {
            int layers = 0;
            for (int i = 1; i <= 8; i++) {
                layers += i * (depths(0)[i] + depths(1)[i]);
            }
            return layers;
        }

        /** Below snow and beside it. */
        void assertGround(BlockState expected) {
            for (int index = 0; index < 2; index++) {
                for (BlockPos pos : columns(index)) {
                    if (level.getBlockState(pos).is(Blocks.SNOW) == expected.getValue(BlockStateProperties.SNOWY)) {
                        helper.assertTrue(
                                level.getBlockState(pos.below()) == expected, "ground: " + level.getBlockState(pos.below()));
                    }
                }
            }
        }

        Map<BlockPos, BlockState> blocks() {
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
            for (BlockPos pos : box()) {
                blocks.put(pos.immutable(), level.getBlockState(pos));
            }
            return blocks;
        }

        long count(Block block) {
            return blocks().values().stream().filter(state -> state.is(block)).count();
        }

        Map<BlockPos, CompoundTag> allData() {
            Map<BlockPos, CompoundTag> data = new LinkedHashMap<>();
            for (BlockPos pos : box()) {
                BlockEntity entity = level.getBlockEntity(pos);
                if (entity != null) {
                    data.put(pos.immutable(), entity.saveWithFullMetadata(level.registryAccess()));
                }
            }
            return data;
        }

        void assertBlock(BlockPos pos, Block expected, String what) {
            helper.assertTrue(level.getBlockState(pos).is(expected), what + ": " + level.getBlockState(pos));
        }

        void assertSame(Map<BlockPos, BlockState> expected, String when) {
            blocks().forEach((pos, state) -> helper.assertTrue(
                    state == expected.get(pos),
                    when + ": " + expected.get(pos) + " became " + state + " at " + pos.subtract(corner)));
        }

        /** Only the top of the water may have changed. */
        void assertSurface(Map<BlockPos, BlockState> before) {
            blocks().forEach((pos, state) -> helper.assertTrue(
                    state == before.get(pos)
                            || state.is(Blocks.ICE) && before.get(pos) == WATER && pos.getY() == corner.getY() - 1,
                    before.get(pos) + " became " + state));
        }

        /** Water may freeze or be missing in winter, but must not be anywhere else, and everything else stays. */
        void assertNoFlood(Map<BlockPos, BlockState> before, String when) {
            blocks().forEach((pos, state) -> {
                BlockState then = before.get(pos);
                boolean fine = Objects.equals(state, then)
                        || then.is(Blocks.WATER)
                                && (state.isAir()
                                        || state.is(then.getFluidState().isSource() ? Blocks.ICE : Blocks.PACKED_ICE)
                                        || state.is(Blocks.WATER) && !state.getFluidState().isSource());
                helper.assertTrue(fine, when + ": " + then + " became " + state + " at " + pos.subtract(corner));
            });
        }

        /** What single turns make of the water, if all columns get each of their turns at the same moment. */
        Map<BlockPos, BlockState> afterTurns(int turns) {
            ChangeBudget noLimit = new ChangeBudget(Integer.MAX_VALUE);
            for (int turn = 0; turn < turns; turn++) {
                List<BlockPos> freezing = new ArrayList<>();
                blocks().forEach((pos, state) -> {
                    if (state.is(Blocks.WATER)) {
                        WaterIce.INSTANCE.turn(level, pos.getX(), pos.getZ(), random, noLimit);
                        if (!level.getBlockState(pos).is(Blocks.WATER)) {
                            freezing.add(pos);
                            set(pos, state);
                        }
                    }
                });
                freezing.forEach(pos -> set(pos, isSource(pos) ? Blocks.ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState()));
            }
            return blocks();
        }

        private boolean isSource(BlockPos pos) {
            return level.getFluidState(pos).isSource();
        }

        /** A source that flows. */
        void pour(BlockPos pos) {
            level.setBlock(pos, WATER, Block.UPDATE_ALL);
        }

        /** Lets water flow until it stands still. */
        void flow() {
            for (int i = 0; i < 300; i++) {
                fluidTime++;
                level.getFluidTicks().tick(fluidTime, 65_536, (pos, fluid) -> {
                    if (level.getFluidState(pos).is(fluid)) {
                        level.getFluidState(pos).tick(level, pos);
                    }
                });
            }
        }

        /** Wakes up all water, as anything that is built next to it would, and lets it flow. */
        void shake() {
            for (BlockPos pos : box()) {
                if (level.getBlockState(pos).getBlock() instanceof LiquidBlock) {
                    level.neighborChanged(pos.immutable(), Blocks.STONE, pos.immutable());
                }
            }
            flow();
        }

        GroundTime load(CompoundTag data) {
            ImposterProtoChunk loaded = (ImposterProtoChunk) ChunkSerializer.read(
                    level,
                    level.getPoiManager(),
                    new RegionStorageInfo("test", level.dimension(), "chunk"),
                    chunk(0).getPos(),
                    data);
            return loaded.getWrapped().getData(GroundTime.TYPE);
        }

        /** The light is calculated on another thread. */
        void updateLight() {
            ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
            for (int index = 0; index < 2; index++) {
                CompletableFuture<?> done =
                        light.waitForPendingTasks(chunk(index).getPos().x, chunk(index).getPos().z);
                server.managedBlock(() -> {
                    light.tryScheduleUpdate(); // the task may only arrive now
                    return done.isDone();
                });
            }
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
