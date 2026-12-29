package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import io.github.astraljaeger.raureif.wasser.platform.WaterRules.Answer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What it costs to find out how large some water is. Counts blocks, because times depend on the machine. */
@GameTestHolder(WasserMod.ID)
@PrefixGameTestTemplate(false)
public final class LakeSizeGameTests {
    private static final String TEMPLATE = "empty";

    private LakeSizeGameTests() {}

    /** A machine that asks in every tick, at every source of a pond. */
    @GameTest(template = TEMPLATE)
    public static void aPondIsMeasuredOnce(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos from = session.at(2, -1, 2);
            BlockPos to = session.at(11, -1, 11);
            session.pool(from, to);
            session.use(200);
            long before = LakeSizes.looked;
            for (int i = 0; i < 50; i++) {
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, pos), Answer.EMPTY, "answer");
                }
            }
            helper.assertValueEqual(LakeSizes.looked - before, 100L, "blocks looked at");
            // A hole and a new source belong to the same water.
            session.take(from);
            session.flow();
            WaterRules.INSTANCE.ask(session.level, from);
            session.set(from, WaterSession.WATER);
            session.set(from.above(), WaterSession.WATER);
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from.above()), Answer.EMPTY, "a new source");
            helper.assertValueEqual(LakeSizes.looked - before, 100L, "blocks looked at with a hole");
        }
        helper.succeed();
    }

    /** Before a chunk pays, somebody has to know that this is no lake. But not for each bucket. */
    @GameTest(template = TEMPLATE)
    public static void aPondThatRenewsIsMeasuredOnce(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(5, 0, 5));
            long before = LakeSizes.looked;
            for (int i = 0; i < 100; i++) {
                session.take(corner);
                session.flow();
            }
            helper.assertValueEqual(LakeSizes.looked - before, 36L, "blocks looked at");
        }
        helper.succeed();
    }

    /** Two ponds with a channel between them are one water, also for a machine that asks for the channel in every tick. */
    @GameTest(template = TEMPLATE)
    public static void narrowPlacesDoNotDivideALake(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.pool(session.at(1, -1, 1), session.at(4, -1, 4));
            session.pool(session.at(8, -1, 1), session.at(11, -1, 4));
            BlockPos channel = session.at(6, -1, 2);
            session.set(channel.below(), WaterSession.STONE);
            session.fill(channel.west(), channel.east(), WaterSession.WATER);
            session.override(WasserConfig.LARGE_FROM, 35); // 16 + 3 + 16
            session.use(200);
            long before = LakeSizes.looked;
            for (int i = 0; i < 50; i++) {
                helper.assertTrue(WaterApi.get().canSourceForm(session.level, channel), "the channel");
                helper.assertValueEqual(
                        WaterRules.INSTANCE.ask(session.level, session.at(2, -1, 2)), Answer.FREE, "a pond beside it");
            }
            helper.assertTrue(LakeSizes.looked - before <= 36, "blocks looked at: " + (LakeSizes.looked - before));
        }
        helper.succeed();
    }

    /** What does not fit into a tick waits, and the hole asks again by itself. */
    @GameTest(template = TEMPLATE)
    public static void thereIsALimitForEachTick(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.pool(session.at(0, -2, 0), session.at(15, -1, 15));
            session.override(WasserConfig.LARGE_FROM, 100);
            for (ChunkPos chunk : ChunkPos.rangeClosed(session.chunk, 1).toList()) {
                session.use(session.level.getChunk(chunk.x, chunk.z), 200);
            }
            long before = LakeSizes.looked;
            int asked = 0;
            Answer answer = Answer.FREE;
            while (answer != Answer.UNKNOWN && asked++ < 100) {
                session.level.removeData(LakeSizes.TYPE); // as if it were another lake
                answer = WaterRules.INSTANCE.ask(session.level, session.at(8, -1, 8));
            }
            helper.assertValueEqual(answer, Answer.UNKNOWN, "after " + asked);
            long looked = LakeSizes.looked - before;
            session.level.removeData(LakeSizes.TYPE);
            helper.assertTrue(
                    WaterApi.get().canSourceForm(session.level, session.at(8, -1, 8)), "other mods get an answer anyway");
            helper.assertTrue(
                    looked >= LakeSizes.BLOCKS_PER_TICK && looked < LakeSizes.BLOCKS_PER_TICK + 110, "blocks: " + looked);
            BlockPos hole = session.at(8, -1, 8);
            session.level.removeData(LakeSizes.TYPE);
            session.set(hole, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            session.level.getFluidTicks().clearArea(new BoundingBox(hole));
            session.level.getFluidState(hole).tick(session.level, hole);
            helper.assertFalse(session.isSource(hole), "nobody knows yet");
            helper.assertTrue(
                    session.level.getFluidTicks().hasScheduledTick(hole, Fluids.FLOWING_WATER), "it asks again by itself");
            session.flow();
            helper.assertTrue(session.isSource(session.at(8, -1, 8)), "in the next tick, it is known to be large");
            helper.assertFalse(
                    session.chunkAt(session.at(8, -1, 8)).getData(ChunkWater.TYPE).isWaiting(), "it does not wait for rain");
        }
        helper.succeed();
    }

    /** A pond that somebody has made larger is noticed after a while. */
    @GameTest(template = TEMPLATE)
    public static void answersDoNotCountForever(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.override(WasserConfig.LARGE_FROM, 16);
            BlockPos from = session.at(4, -1, 4);
            session.pool(from, from.offset(2, 0, 2));
            session.use(200);
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from), Answer.EMPTY, "9 sources");
            session.pool(from, from.offset(3, 0, 3));
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from), Answer.EMPTY, "remembered");
            var data = (ServerLevelData) session.level.getLevelData();
            long time = data.getGameTime();
            session.later(() -> data.setGameTime(time));
            data.setGameTime(time + LakeSizes.MEMORY_TICKS - 1);
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from), Answer.EMPTY, "still remembered");
            data.setGameTime(time + 2 * LakeSizes.MEMORY_TICKS);
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from), Answer.FREE, "16 sources");

            // Also if somebody asks for other water just before that time is over.
            long later = time + 10_000;
            data.setGameTime(later);
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, from), Answer.FREE, "16 sources, later");
            session.set(from, Blocks.STONE.defaultBlockState());
            data.setGameTime(later + 2 * LakeSizes.MEMORY_TICKS - 1);
            helper.assertValueEqual(
                    WaterRules.INSTANCE.ask(session.level, from.offset(1, 0, 1)), Answer.FREE, "remembered to the end");
            data.setGameTime(later + 2 * LakeSizes.MEMORY_TICKS);
            session.set(from.east(), Blocks.STONE.defaultBlockState());
            helper.assertValueEqual(
                    WaterRules.INSTANCE.ask(session.level, from.offset(1, 0, 1)), Answer.EMPTY, "14 sources");
        }
        helper.succeed();
    }
}
