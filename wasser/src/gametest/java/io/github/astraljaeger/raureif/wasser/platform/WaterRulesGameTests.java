package io.github.astraljaeger.raureif.wasser.platform;

import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.AIR;
import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.MINUTE;
import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.STONE;
import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.WATER;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import io.github.astraljaeger.raureif.wasser.api.WaterSourceFormedEvent;
import io.github.astraljaeger.raureif.wasser.platform.WaterRules.Answer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** What limited water does and does not do to the blocks of a world. */
@GameTestHolder(WasserMod.ID)
@PrefixGameTestTemplate(false)
public final class WaterRulesGameTests {
    private static final String TEMPLATE = "empty";

    private WaterRulesGameTests() {}

    /** The infinite pool of the game, with 2x2 sources. */
    private static BlockPos[] pool(WaterSession session) {
        BlockPos corner = session.at(6, -1, 6);
        session.pool(corner, corner.offset(1, 0, 1));
        return new BlockPos[] {corner, corner.east(), corner.south(), corner.offset(1, 0, 1)};
    }

    @GameTest(template = TEMPLATE)
    public static void poolRunsDryAndComesBack(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            for (int i = 0; i < 200; i++) {
                helper.assertValueEqual(session.left(), 200.0 - i, "left before bucket " + i);
                session.take(pool[i % 4]);
                session.flow();
                helper.assertTrue(session.isSource(pool[i % 4]), "bucket " + i + " must renew");
            }
            session.take(pool[0]);
            session.flow();
            helper.assertFalse(session.isSource(pool[0]), "nothing is left");
            helper.assertTrue(session.level.getFluidState(pool[0]).getAmount() > 0, "the hole stays as flowing water");
            helper.assertValueEqual(session.sources(pool[0], pool[3]), 3, "the others stay");
            helper.assertValueEqual(session.left(), 0.0, "left");

            session.pass(MINUTE / 2, false);
            helper.assertFalse(session.isSource(pool[0]), "after half a minute");
            session.pass(MINUTE / 2, false);
            helper.assertTrue(session.isSource(pool[0]), "after a minute");
            helper.assertTrue(session.left() < 0.01, "it has cost one: " + session.left());

            session.take(pool[1]);
            session.flow();
            helper.assertFalse(session.isSource(pool[1]), "empty again");
            session.pass(MINUTE / 10, true);
            helper.assertTrue(session.isSource(pool[1]), "after 6 seconds of rain");
            session.pass(20 * MINUTE, true);
            helper.assertValueEqual(session.left(), 200.0, "after 20 minutes of rain");
            helper.assertTrue(session.saved(session.chunkAt(pool[0])).isEmpty(), "nothing to save for a full chunk");
        }
        helper.succeed();
    }

    /** All other tests move the water themselves, within one tick. This one leaves it to the running game. */
    @GameTest(template = TEMPLATE, batch = "running_game", timeoutTicks = 400)
    public static void worksInTheRunningGame(GameTestHelper helper) {
        WaterSession session = new WaterSession(helper, 100);
        BlockPos[] pool = pool(session);
        session.take(pool[0]);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> check(session, () -> {
                    helper.assertTrue(session.isSource(pool[0]), "it renews");
                    helper.assertTrue(Math.abs(session.left() - 199) < 0.1, "it has cost one: " + session.left());
                    session.use(199);
                    session.take(pool[0]);
                }))
                .thenIdle(20)
                .thenExecute(() -> check(session, () -> {
                    helper.assertFalse(session.isSource(pool[0]), "nothing is left");
                    session.override(WasserConfig.REFILL, 60.0);
                }))
                .thenIdle(80)
                .thenExecute(() -> check(session, () -> {
                    helper.assertTrue(session.isSource(pool[0]), "it comes back by itself");
                    session.close();
                }))
                .thenSucceed();
    }

    private static void check(WaterSession session, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
    }

    /** Whatever happens, only a bucket or a block of a player takes a source away. */
    @GameTest(template = TEMPLATE)
    public static void neverRemovesWater(GameTestHelper helper) {
        for (long seed = 0; seed < 6; seed++) {
            try (WaterSession session = new WaterSession(helper)) {
                Random random = new Random(seed);
                session.override(WasserConfig.RESERVE, 5);
                boolean drought = seed % 2 == 0;
                session.override(WasserConfig.DROUGHT_STOPS_SOURCES, drought);
                if (drought) {
                    drought(session);
                }
                BlockPos from = session.at(3, -2, 3);
                BlockPos to = session.at(10, -1, 10);
                session.pool(from, to);
                Set<BlockPos> sources = new HashSet<>();
                BlockPos.betweenClosed(from, to).forEach(pos -> sources.add(pos.immutable()));
                for (int step = 0; step < 150; step++) {
                    BlockPos pos = new BlockPos(
                            from.getX() + random.nextInt(8), from.getY() + random.nextInt(2), from.getZ() + random.nextInt(8));
                    switch (random.nextInt(6)) {
                        case 0, 1, 2 -> {
                            if (session.isSource(pos)) {
                                session.take(pos);
                                sources.remove(pos);
                            }
                        }
                        case 3 -> {
                            session.build(pos, random.nextBoolean() ? STONE : AIR);
                            sources.remove(pos);
                        }
                        case 4 -> {
                            if (drought) {
                                session.step(60);
                                session.flow();
                            } else {
                                session.pass(random.nextInt(3_000), random.nextBoolean());
                            }
                        }
                        default -> session.flow(random.nextInt(8));
                    }
                    for (BlockPos source : sources) {
                        helper.assertTrue(session.isSource(source), "source lost at " + source + ", step " + step);
                    }
                    for (BlockPos each : BlockPos.betweenClosed(from, to)) {
                        if (session.isSource(each)) {
                            sources.add(each.immutable());
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void riversAndOceansAreEndless(GameTestHelper helper) {
        for (ResourceKey<Biome> biome : List.of(
                Biomes.RIVER, Biomes.FROZEN_RIVER, Biomes.OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.WARM_OCEAN)) {
            try (WaterSession session = new WaterSession(helper)) {
                session.setBiome(biome);
                BlockPos[] pool = pool(session);
                session.take(pool[0]);
                session.flow();
                helper.assertValueEqual(session.left(), 200.0, "free with water left in " + biome.location());
                session.use(200);
                session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
                drought(session);
                for (int i = 0; i < 20; i++) {
                    session.take(pool[i % 4]);
                    session.flow();
                    helper.assertTrue(session.isSource(pool[i % 4]), "bucket " + i + " in " + biome.location());
                }
                helper.assertTrue(session.used() <= 200, "nothing is paid in " + biome.location() + ": " + session.used());
            }
        }
        helper.succeed();
    }

    private static void drought(WaterSession session) {
        TestConditions.hot = true;
        session.step(3 * Droughts.INTERVAL);
        session.helper.assertTrue(session.isDrought(), "the test needs a drought");
    }

    /** 512 connected sources, also under ice and in waterlogged blocks. One less is small. */
    @GameTest(template = TEMPLATE)
    public static void largeLakesAreEndless(GameTestHelper helper) {
        for (int missing : new int[] {0, 1}) {
            try (WaterSession session = new WaterSession(helper)) {
                session.pool(session.at(0, -2, 0), session.at(15, -1, 15));
                session.set(session.at(3, -1, 3), Blocks.ICE.defaultBlockState());
                session.set(
                        session.at(4, -1, 3),
                        Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
                BlockPos hole = session.at(8, -1, 8);
                if (missing == 1) {
                    session.set(session.at(0, -1, 0), STONE);
                }
                if (missing == 0) {
                    session.take(hole);
                    session.flow();
                    helper.assertValueEqual(session.used(), 0.0, "a lake does not use the water of the chunk");
                }
                session.use(200);
                for (int i = 0; i < 10; i++) {
                    session.forgetSizes(); // as after a while, so that the hole does not count
                    helper.assertValueEqual(
                            WaterApi.get().canSourceForm(session.level, hole), missing == 0, "in the API, missing " + missing);
                    session.forgetSizes();
                    session.take(hole);
                    session.flow();
                    helper.assertValueEqual(session.isSource(hole), missing == 0, "bucket " + i + ", missing " + missing);
                    if (missing == 1) {
                        break;
                    }
                }
                helper.assertValueEqual(session.used(), 200.0, "nothing is paid");
            }
        }
        helper.succeed();
    }

    /** Where nobody can see how the water goes on, it counts as large, and no chunk is loaded to find out. */
    @GameTest(template = TEMPLATE)
    public static void unloadedChunksCountAsLargeAndStayUnloaded(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            // A chunk of its own, far away from all others
            ChunkPos lonely = new ChunkPos(session.chunk.x + 200, session.chunk.z + 200);
            LevelChunk chunk = session.level.getChunk(lonely.x, lonely.z);
            chunk.setInhabitedTime(1_000_000);
            BlockPos edge = lonely.getBlockAt(15, 150, 8);
            BlockPos inside = lonely.getBlockAt(8, 150, 8);
            session.later(() -> chunk.removeData(ChunkWater.TYPE));
            session.set(edge, WATER);
            session.set(inside, WATER);
            session.use(chunk, 200);
            helper.assertTrue(
                    session.level.getChunkSource().getChunkNow(lonely.x + 1, lonely.z) == null,
                    "the test needs a chunk that is not loaded");
            int loaded = session.level.getChunkSource().getLoadedChunksCount();
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, edge), Answer.FREE, "at the border");
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, inside), Answer.EMPTY, "inside");
            BlockPos outside = edge.east();
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, outside), Answer.FREE, "not loaded");
            helper.assertFalse(WaterApi.get().canSourceForm(session.level, edge), "beside it");
            helper.assertFalse(WaterApi.get().canSourceForm(session.level, outside), "in it");
            helper.assertTrue(WaterApi.get().reserve(session.level, outside) == null, "no reserve");
            WaitingWater.of(session.level).await(session.level, outside, outside);
            WaitingWater.of(session.level).wake(session.level);
            helper.assertValueEqual(
                    session.level.getChunkSource().getLoadedChunksCount(), loaded, "chunks that are loaded");
        }
        helper.succeed();
    }

    // Counting

    @GameTest(template = TEMPLATE)
    public static void onlySourcesThatFormCost(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            List<WaterSourceFormedEvent> formed = new ArrayList<>();
            session.listen(WaterSourceFormedEvent.class, formed::add);
            BlockPos[] pool = pool(session);
            session.set(pool[0], AIR);
            for (int i = 0; i < 100; i++) {
                helper.assertTrue(WaterApi.get().canSourceForm(session.level, pool[0]), "it could form");
                EventHooks.canCreateFluidSource(session.level, pool[1], WATER);
            }
            helper.assertValueEqual(session.left(), 200.0, "asking is free");

            // Everything that puts water somewhere without forming it from others
            session.build(session.at(1, 0, 1), WATER);
            session.build(session.at(1, 0, 1), AIR);
            session.command("fill " + text(session.at(12, 0, 12)) + " " + text(session.at(13, 0, 13)) + " minecraft:water");
            session.command("fill " + text(session.at(12, 0, 12)) + " " + text(session.at(13, 0, 13)) + " minecraft:air");
            session.build(session.at(3, 0, 3), IceBlock.meltsInto());
            session.build(session.at(3, 0, 3), AIR);
            session.level.getFluidTicks().clearArea(
                    BoundingBox.fromCorners(session.at(-3, -3, -3), session.at(18, 4, 18)));
            helper.assertValueEqual(session.left(), 200.0, "placing is free");
            helper.assertValueEqual(formed.size(), 0, "events so far");

            session.level.scheduleTick(pool[0], Fluids.WATER, 1);
            session.build(pool[0].above(), STONE); // updates the water below
            session.build(pool[0].above(), AIR);
            session.level.updateNeighborsAt(pool[0], Blocks.WATER);
            session.flow();
            helper.assertTrue(session.isSource(pool[0]), "it forms");
            helper.assertValueEqual(session.left(), 199.0, "one costs one");
            helper.assertValueEqual(formed.size(), 1, "one event");
            helper.assertValueEqual(formed.get(0).getPos(), pool[0], "place of the event");
            helper.assertFalse(formed.get(0).isFree(), "it has cost something");
            session.level.updateNeighborsAt(pool[0], Blocks.WATER);
            session.flow();
            helper.assertValueEqual(session.left(), 199.0, "it only forms once");
        }
        helper.succeed();
    }

    private static String text(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    /** Water looks at all sides before it runs into any of them, so both see the last source of the reserve. */
    @GameTest(template = TEMPLATE)
    public static void twoSourcesInOneTickCostTwo(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            List<Boolean> free = new ArrayList<>();
            session.listen(WaterSourceFormedEvent.class, event -> free.add(event.isFree()));
            BlockPos middle = session.at(8, -1, 8);
            session.pool(middle.west(2), middle.east(2));
            session.set(middle.west(), AIR);
            session.set(middle.east(), AIR);
            session.use(199);
            session.level.getFluidState(middle).tick(session.level, middle);
            helper.assertTrue(session.isSource(middle.west()) && session.isSource(middle.east()), "both form");
            helper.assertValueEqual(session.used(), 201.0, "used");
            helper.assertValueEqual(free, List.of(false, false), "free");
        }
        helper.succeed();
    }

    /** A hole waits for a chunk that feeds it, and not for one that the water has only looked at. */
    @GameTest(template = TEMPLATE)
    public static void holesWaitForTheRightChunk(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos from = session.at(12, -1, 4);
            BlockPos to = session.at(17, -1, 9);
            session.pool(from, to);
            LevelChunk west = session.chunkAt(from);
            LevelChunk east = session.chunkAt(to);
            session.use(west, 200);
            session.use(east, 200);
            Random random = new Random(3);
            // Slabs across the border, so that the water beside them can be two blocks away from the chunk that feeds them
            for (int z = 0; z < 6; z += 2) {
                for (int x : new int[] {3, 4}) {
                    session.set(from.offset(x, 0, z), Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
                }
            }
            for (int i = 0; i < 40; i++) {
                BlockPos pos = from.offset(random.nextInt(6), 0, random.nextInt(6));
                if (session.isSource(pos)) {
                    session.take(pos);
                }
                session.flow();
            }
            int waiting = 0;
            for (LevelChunk chunk : List.of(west, east)) {
                ChunkWater water = chunk.getData(ChunkWater.TYPE);
                for (int i = water.waiting(); i > 0; i--) {
                    BlockPos hole = water.takeFirst(chunk.getPos());
                    waiting++;
                    boolean isFed = false;
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        isFed |= session.isSource(hole.relative(side)) && session.chunkAt(hole.relative(side)) == chunk;
                    }
                    if (session.isSource(hole)) {
                        continue; // it waits for a fence beside it
                    }
                    // What waited first can have lost its sources since then.
                    helper.assertTrue(isFed || !SourceCount.isHole(session.level, hole), "wrong chunk for " + hole);
                    helper.assertTrue(BoundingBox.fromCorners(from, to).isInside(hole), "no such hole: " + hole);
                }
            }
            helper.assertTrue(waiting > 3, "the test needs some holes: " + waiting);
        }
        helper.succeed();
    }

    /** Another mod can prevent or change what flowing water sets. */
    @GameTest(template = TEMPLATE)
    public static void changesThatDoNotHappenAreFree(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            BlockPos hole = pool[0];
            session.set(hole, AIR);
            SourceCount.whileSetting(session.level, hole, () -> false);
            helper.assertValueEqual(session.left(), 200.0, "prevented");
            SourceCount.whileSetting(session.level, hole, () -> session.level.setBlock(hole, STONE, 2));
            helper.assertValueEqual(session.left(), 200.0, "replaced by a stone");
            SourceCount.whileSetting(
                    session.level,
                    hole,
                    () -> session.level.setBlock(hole, Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1), 2));
            helper.assertValueEqual(session.left(), 200.0, "replaced by flowing water");
            helper.assertTrue(
                    SourceCount.whileSetting(session.level, hole, () -> session.level.setBlock(hole, WATER, 2)),
                    "the result is passed on");
            helper.assertValueEqual(session.left(), 199.0, "a source");
            SourceCount.whileSetting(session.level, hole, () -> session.level.setBlock(hole, WATER, 2));
            helper.assertValueEqual(session.left(), 199.0, "a source that was there already");
        }
        helper.succeed();
    }

    /** Water of the world generator goes on running for a moment, and comes from springs and structures. */
    @GameTest(template = TEMPLATE)
    public static void newChunksCostNothing(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            LevelChunk chunk = session.chunkAt(pool[0]);
            session.use(200);
            chunk.setInhabitedTime(WaterRules.SETTLED - 1);
            for (int i = 0; i < 20; i++) {
                session.take(pool[i % 4]);
                session.flow();
                helper.assertTrue(session.isSource(pool[i % 4]), "in a new chunk");
            }
            helper.assertValueEqual(session.used(), 200.0, "free");
            chunk.setInhabitedTime(WaterRules.SETTLED);
            session.take(pool[0]);
            session.flow();
            helper.assertFalse(session.isSource(pool[0]), "a minute later");
        }
        helper.succeed();
    }

    /** A pool across a border is not endless, and always one of the chunks beside the new source pays. */
    @GameTest(template = TEMPLATE)
    public static void poolAcrossABorder(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = session.at(15, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            LevelChunk west = session.chunkAt(corner);
            LevelChunk east = session.chunkAt(corner.east());
            int renewed = 0;
            for (int i = 0; i < 1_000; i++) {
                BlockPos pos = corner.offset(i & 1, 0, i >> 1 & 1);
                session.take(pos);
                session.flow();
                if (!session.isSource(pos)) {
                    break;
                }
                renewed++;
            }
            double used = 400 - WaterRules.left(session.level, west) - WaterRules.left(session.level, east);
            helper.assertValueEqual(used, (double) renewed, "each costs one");
            helper.assertTrue(renewed >= 200 && renewed <= 400, "sources from two chunks: " + renewed);
        }
        helper.succeed();
    }

    /** The rule of the game stays the first one, and other fluids are none of our business. */
    @GameTest(template = TEMPLATE)
    public static void everythingElseIsAsInTheGame(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            session.rule(GameRules.RULE_WATER_SOURCE_CONVERSION, false);
            session.take(pool[0]);
            session.flow();
            helper.assertFalse(session.isSource(pool[0]), "with the game rule off");
            helper.assertValueEqual(session.left(), 200.0, "it costs nothing");
            helper.assertTrue(session.saved(session.chunkAt(pool[0])).isEmpty(), "nothing waits for Wasser");
        }
        for (boolean conversion : new boolean[] {false, true}) {
            try (WaterSession session = new WaterSession(helper)) {
                BlockPos corner = session.at(6, -1, 6);
                session.pool(corner, corner.offset(1, 0, 1));
                session.fill(corner, corner.offset(1, 0, 1), AIR);
                session.fill(corner, corner.offset(1, 0, 1), Blocks.LAVA.defaultBlockState());
                session.use(200);
                session.rule(GameRules.RULE_LAVA_SOURCE_CONVERSION, conversion);
                session.take(corner);
                session.flow();
                helper.assertValueEqual(
                        session.level.getFluidState(corner).isSource(), conversion, "lava with the rule " + conversion);
                helper.assertValueEqual(session.used(), 200.0, "lava costs nothing");
            }
        }
        helper.succeed();
    }

    /** A 9x9 field with water in the middle, and a stream that is switched on and off, as in a mob farm. */
    @GameTest(template = TEMPLATE)
    public static void farmsCostNothing(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.fill(session.at(4, -1, 4), session.at(12, -1, 12), Blocks.FARMLAND.defaultBlockState());
            session.build(session.at(8, -1, 8), WATER);
            session.flow();
            BlockPos start = session.at(1, 0, 15);
            for (int i = 0; i < 20; i++) {
                session.build(start, WATER);
                session.flow();
                session.take(start);
                session.flow();
            }
            helper.assertValueEqual(session.left(), 200.0, "left");
            helper.assertTrue(session.isSource(session.at(8, -1, 8)), "the water in the field");
            // In an empty chunk, a stream is no hole that waits.
            session.use(200);
            session.build(start, WATER);
            session.flow();
            helper.assertFalse(
                    session.chunkAt(start).getData(ChunkWater.TYPE).isWaiting(), "a stream does not wait for anything");
        }
        helper.succeed();
    }

    // Holes that wait

    /** A pool with one hole in it and nothing left. */
    private static BlockPos[] waitingPool(WaterSession session) {
        BlockPos[] pool = pool(session);
        session.use(200);
        session.take(pool[0]);
        session.flow();
        session.helper.assertFalse(session.isSource(pool[0]), "the hole waits");
        ChunkWater water = session.chunkAt(pool[0]).getData(ChunkWater.TYPE);
        session.helper.assertValueEqual(water.waiting(), 1, "holes that wait");
        return pool;
    }

    @GameTest(template = TEMPLATE)
    public static void filledHolesStayFilled(GameTestHelper helper) {
        List<BlockState> blocks = List.of(
                STONE,
                Blocks.OAK_PLANKS.defaultBlockState(),
                Blocks.CHEST.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState());
        for (BlockState block : blocks) {
            try (WaterSession session = new WaterSession(helper)) {
                BlockPos[] pool = waitingPool(session);
                session.set(pool[0], block);
                session.level.getFluidTicks().clearArea(new BoundingBox(pool[0]));
                session.pass(10 * MINUTE, true);
                BlockState now = session.level.getBlockState(pool[0]);
                helper.assertTrue(now.is(block.getBlock()), "the block of a player: " + now);
                helper.assertValueEqual(session.sources(pool[0], pool[3]), 3, "sources beside " + block);
                helper.assertFalse(
                        session.chunkAt(pool[0]).hasData(ChunkWater.TYPE)
                                && session.chunkAt(pool[0]).getData(ChunkWater.TYPE).isWaiting(),
                        "nothing waits any more");
            }
        }
        helper.succeed();
    }

    /** Someone has made the pool smaller, or lowered its floor. Then the game would not renew it either. */
    @GameTest(template = TEMPLATE)
    public static void waitingHolesFollowTheRuleOfThatTime(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            session.set(pool[1], STONE);
            session.pass(10 * MINUTE, true);
            helper.assertFalse(session.isSource(pool[0]), "with one source beside it");
            helper.assertTrue(Math.abs(session.left() - 100) < 0.01, "it costs nothing: " + session.left());
        }
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            session.set(pool[0].below(2), STONE);
            session.set(pool[0].below(), AIR);
            session.pass(10 * MINUTE, true);
            helper.assertFalse(session.isSource(pool[0]), "without a floor");
        }
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            session.rule(GameRules.RULE_WATER_SOURCE_CONVERSION, false);
            session.pass(10 * MINUTE, true);
            helper.assertFalse(session.isSource(pool[0]), "with the game rule off");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void playersCanStandInAWaitingHole(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            ServerPlayer player = session.join(pool[0]);
            double y = player.getY();
            session.pass(MINUTE, false);
            helper.assertTrue(session.isSource(pool[0]), "the hole fills as in the game");
            helper.assertValueEqual(player.getY(), y, "height of the player");
            helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health of the player");
        }
        helper.succeed();
    }

    /** Only a source can fill such a block, so nothing flows into it before. */
    @GameTest(template = TEMPLATE)
    public static void waterloggedBlocksWaitToo(GameTestHelper helper) {
        for (BlockState block : List.of(
                Blocks.OAK_FENCE.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH))) {
            try (WaterSession session = new WaterSession(helper)) {
                BlockPos[] pool = pool(session);
                session.set(pool[0], block.setValue(BlockStateProperties.WATERLOGGED, true));
                session.take(pool[0]);
                session.flow();
                helper.assertTrue(session.isSource(pool[0]), "it fills again: " + block);
                helper.assertValueEqual(session.left(), 199.0, "at the usual price: " + block);
                session.use(199);
                session.take(pool[0]);
                session.flow();
                helper.assertFalse(session.isSource(pool[0]), "nothing is left for " + block);
                session.pass(MINUTE, false);
                helper.assertTrue(session.isSource(pool[0]), "a minute later: " + block);
                helper.assertTrue(session.level.getBlockState(pool[0]).is(block.getBlock()), "the block stays");
                helper.assertTrue(session.left() < 0.01, "it costs one: " + block);
            }
        }
        helper.succeed();
    }

    /** Many holes fill one after the other, each for one source. */
    @GameTest(template = TEMPLATE)
    public static void holesFillOneByOne(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos from = session.at(3, -1, 3);
            BlockPos to = session.at(10, -1, 10);
            session.pool(from, to);
            session.use(200);
            // Like a chessboard, so that each hole has four sources beside it.
            for (int x = 1; x < 7; x++) {
                for (int z = 1; z < 7; z++) {
                    if ((x + z) % 2 == 0) {
                        session.take(from.offset(x, 0, z));
                    }
                }
            }
            session.flow();
            helper.assertValueEqual(session.sources(from, to), 64 - 18, "sources with holes");
            for (int minute = 1; minute <= 18; minute++) {
                session.pass(MINUTE, false);
                helper.assertValueEqual(session.sources(from, to), 64 - 18 + minute, "after minute " + minute);
            }
            session.pass(MINUTE, false);
            helper.assertTrue(Math.abs(session.left() - 1) < 0.01, "then it fills the reserve: " + session.left());
        }
        helper.succeed();
    }

    // Switched off

    private static void assertVanilla(WaterSession session, String when) {
        GameTestHelper helper = session.helper;
        BlockPos[] pool = pool(session);
        helper.assertFalse(WaterApi.get().isActive(), "active " + when);
        for (int i = 0; i < 8; i++) {
            session.take(pool[i % 4]);
            session.flow();
            helper.assertTrue(session.isSource(pool[i % 4]), "renews " + when);
        }
        helper.assertTrue(WaterApi.get().reserve(session.level, pool[0]) == null, "no reserve " + when);
        TestConditions.hot = true;
        session.step(3 * Droughts.INTERVAL);
        helper.assertFalse(session.isDrought(), "no drought " + when);
    }

    @GameTest(template = TEMPLATE)
    public static void everythingIsVanillaWhileSwitchedOff(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            session.override(WasserConfig.LIMITED, false);
            session.step(Droughts.INTERVAL);
            session.flow();
            helper.assertTrue(session.isSource(pool[0]), "water that waits comes back at once");
            assertVanilla(session, "with the setting");
        }
        try (WaterSession session = new WaterSession(helper)) {
            session.use(200);
            WaterRules.setCounting(false);
            assertVanilla(session, "without the mixin");
            WaterRules.setCounting(true);
            helper.assertTrue(session.used() > 199.9 && session.used() <= 200, "nothing was counted: " + session.used());
        }
        try (WaterSession session = new WaterSession(helper)) {
            session.use(200);
            WaterRules.setFlowingFluids(true);
            assertVanilla(session, "next to Flowing Fluids");
        }
        helper.succeed();
    }

    /** For the owner of a server, who would wonder otherwise. */
    @GameTest(template = TEMPLATE)
    public static void theLogSaysOnceWhyWaterIsNotLimited(GameTestHelper helper) {
        List<String> lines = new ArrayList<>();
        var logger = (Logger)
                LogManager.getLogger(WasserMod.class);
        var appender = new AbstractAppender(
                "raureif-water-test", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
        try (WaterSession session = new WaterSession(helper)) {
            WasserMod.report(ClimateApi.get());
            helper.assertValueEqual(lines, List.of(), "with everything in place");
            WaterRules.setCounting(false);
            WasserMod.report(ClimateApi.get());
            BlockPos[] pool = pool(session);
            session.take(pool[0]);
            session.flow();
            helper.assertValueEqual(lines.size(), 1, "lines: " + lines);
            helper.assertTrue(lines.get(0).startsWith("WARN Water behaves as in the normal game"), lines.get(0));
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }
        helper.succeed();
    }

    /** Next to another season mod, nothing acts and no saved data change. */
    @GameTest(template = TEMPLATE)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) throws ReflectiveOperationException {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = waitingPool(session);
            var saved = session.saved(session.chunkAt(pool[0]));
            var clock = session.clock().save();
            // Not a part of Kern's API, so this finds it by name.
            var off = Class.forName("io.github.astraljaeger.raureif.kern.platform.OtherSeasonMods")
                    .getDeclaredMethod("setInstalled", List.class);
            off.setAccessible(true);
            off.invoke(null, List.of("sereneseasons"));
            try {
                session.step(5 * Droughts.INTERVAL);
                session.take(pool[1]);
                session.flow();
                helper.assertFalse(WaterApi.get().isActive(), "active");
            } finally {
                off.invoke(null, List.of());
            }
            helper.assertValueEqual(session.saved(session.chunkAt(pool[0])), saved, "data of the chunk");
            helper.assertValueEqual(session.clock().save(), clock, "data of the dimension");
        }
        helper.succeed();
    }

    /** Without Wasser, a world only has numbers left that nobody reads. */
    @GameTest(template = TEMPLATE)
    public static void addsNothingToTheWorld(GameTestHelper helper) {
        List<String> ours = new ArrayList<>();
        BuiltInRegistries.REGISTRY.forEach(registry -> registry.keySet().stream()
                .filter(id -> id.getNamespace().equals(WasserMod.ID))
                .forEach(id -> ours.add(registry.key().location() + " " + id.getPath())));
        ours.sort(null);
        helper.assertValueEqual(
                ours,
                List.of(
                        "minecraft:trigger_type rain_after_drought",
                        "minecraft:trigger_type water_used_up",
                        "neoforge:attachment_types lake_sizes",
                        "neoforge:attachment_types waiting_water",
                        "neoforge:attachment_types water"),
                "everything that Wasser registers");
        helper.succeed();
    }

    // Other mods

    @GameTest(template = TEMPLATE)
    public static void protectedWaterIsEndless(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            session.use(200);
            TestConditions.asked = 0;
            TestConditions.protectionFails = true;
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, pool[1]), Answer.EMPTY, "not protected");
            TestConditions.protectedWater = pool[1];
            for (int i = 0; i < 10; i++) {
                helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, pool[1]), Answer.FREE, "protected");
            }
            helper.assertValueEqual(TestConditions.asked, 1, "a rule with an error is only asked once");
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, pool[2]), Answer.EMPTY, "beside it");
        }
        helper.succeed();
    }

    /** With 4, the pool of the game never ends, whatever a player does to it. A larger one does until four are left. */
    @GameTest(template = TEMPLATE)
    public static void smallestPoolAlwaysRenews(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos[] pool = pool(session);
            session.override(WasserConfig.SMALLEST_POOL, 4);
            session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
            session.use(200);
            drought(session);
            Random random = new Random(1);
            for (int i = 0; i < 300; i++) {
                BlockPos pos = pool[random.nextInt(4)];
                helper.assertTrue(WaterApi.get().canSourceForm(session.level, pos), "the API knows it, bucket " + i);
                session.take(pos);
                session.flow();
                helper.assertTrue(session.isSource(pos), "bucket " + i);
            }
        }
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(2, 0, 2));
            session.override(WasserConfig.SMALLEST_POOL, 4);
            session.use(200);
            session.take(corner);
            session.flow();
            helper.assertFalse(session.isSource(corner), "a larger one is limited");
        }
        helper.succeed();
    }
}
