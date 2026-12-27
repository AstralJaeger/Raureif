package io.github.astraljaeger.raureif.kern.gametest;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Neighbouring tests stand within heat range of each other. Each test therefore places and removes its blocks within
 * one tick, through {@link PlacedBlocks}.
 */
@GameTestHolder("raureif_kern")
@PrefixGameTestTemplate(false)
public final class ShelterAndHeatGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "shelter_and_heat";
    private static final int CROP_RADIUS = 8;
    private static final int PLAYER_RADIUS = 5;

    private ShelterAndHeatGameTests() {}

    // Without sky access, the test framework puts a barrier above the test.
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void openSkyIsNotSheltered(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).above();
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            assertSheltered(helper, pos, false, "open sky");
            blocks.set(pos, Blocks.GLASS);
            assertSheltered(helper, pos, false, "the block at the position itself");
            blocks.set(pos.above(), Blocks.WHITE_CARPET);
            assertSheltered(helper, pos, false, "carpet, which does not block motion");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void glassShelters(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        for (int height : new int[] {1, 100}) {
            try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
                assertSheltered(helper, pos, false, "before placing glass");
                blocks.set(pos.above(height), Blocks.GLASS);
                assertSheltered(helper, pos, true, "glass " + height + " above");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void leavesAndWaterShelter(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        for (Block block : List.of(Blocks.OAK_LEAVES, Blocks.WATER)) {
            try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
                assertSheltered(helper, pos, false, "before placing " + block);
                blocks.set(pos.above(3), block);
                assertSheltered(helper, pos, true, block + " above");
            }
        }
        helper.succeed();
    }

    /** Someone who falls out of a skyblock world has nothing above them. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void emptyColumnDoesNotShelterBelowTheWorld(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos bottom = besideTest(helper).atY(level.getMinBuildHeight());
        level.getChunkAt(bottom);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bottom.getX(), bottom.getZ());
        try (PlacedBlocks blocks = new PlacedBlocks(level)) {
            for (int y = bottom.getY(); y < top; y++) {
                blocks.set(bottom.atY(y), Blocks.AIR);
            }
            for (int depth : new int[] {0, 1, 2, 50}) {
                assertSheltered(helper, bottom.below(depth), false, "empty column, " + depth + " below the bottom");
            }
            blocks.set(bottom, Blocks.GLASS);
            assertSheltered(helper, bottom.below(50), true, "glass in the lowest layer, far above the position");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void litBlocksGiveHeatOnlyWhileLit(GameTestHelper helper) {
        BlockPos pos = heatPos(helper);
        List<Block> lightable = List.of(
                Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER);
        for (Block block : lightable) {
            BlockState lit = block.defaultBlockState().setValue(BlockStateProperties.LIT, true);
            BlockState unlit = lit.setValue(BlockStateProperties.LIT, false);
            try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
                blocks.set(pos.east(2), unlit);
                assertHeat(helper, pos, CROP_RADIUS, false, "unlit " + block);
                blocks.set(pos.east(2), lit);
                assertHeat(helper, pos, CROP_RADIUS, true, "lit " + block);
                // The chunk section still lists the lit state after this, so it must not count from there.
                blocks.set(pos.east(2), unlit);
                assertHeat(helper, pos, CROP_RADIUS, false, "put out " + block);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fireLavaAndMagmaGiveHeat(GameTestHelper helper) {
        BlockPos pos = heatPos(helper);
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            blocks.set(pos.east(2).below(), Blocks.STONE);
            assertHeat(helper, pos, CROP_RADIUS, false, "stone");
            blocks.set(pos.east(2), Blocks.FIRE);
            assertHeat(helper, pos, CROP_RADIUS, true, "fire");
        }
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            blocks.set(pos.east(2).below(), Blocks.SOUL_SOIL);
            assertHeat(helper, pos, CROP_RADIUS, false, "soul soil");
            blocks.set(pos.east(2), Blocks.SOUL_FIRE);
            assertHeat(helper, pos, CROP_RADIUS, true, "soul fire");
        }
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            assertHeat(helper, pos, CROP_RADIUS, false, "before placing lava");
            blocks.set(pos.east(2), Blocks.LAVA);
            assertHeat(helper, pos, CROP_RADIUS, true, "lava");
        }
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            assertHeat(helper, pos, CROP_RADIUS, false, "before placing a magma block");
            blocks.set(pos.east(2), Blocks.MAGMA_BLOCK);
            assertHeat(helper, pos, CROP_RADIUS, true, "magma block");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void ownBlockGivesHeat(GameTestHelper helper) {
        BlockPos pos = heatPos(helper);
        try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
            blocks.set(pos, Blocks.CAMPFIRE);
            assertHeat(helper, pos, 0, true, "campfire at the position");
            assertHeat(helper, pos.above(), 0, false, "campfire next to the position");
        }
        helper.succeed();
    }

    /** Radius 8 always reaches into a second chunk section on each axis, so this also covers section borders. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void radiusLimitsHeatInAllDirections(GameTestHelper helper) {
        BlockPos pos = heatPos(helper);
        for (int radius : new int[] {CROP_RADIUS, PLAYER_RADIUS}) {
            for (Direction direction : Direction.values()) {
                try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
                    blocks.set(pos.relative(direction, radius + 1), Blocks.CAMPFIRE);
                    assertHeat(helper, pos, radius, false, "just outside, " + direction);
                    blocks.set(pos.relative(direction, radius), Blocks.CAMPFIRE);
                    assertHeat(helper, pos, radius, true, "at the limit, " + direction);
                }
            }
            try (PlacedBlocks blocks = new PlacedBlocks(helper.getLevel())) {
                blocks.set(pos.offset(radius, 0, radius), Blocks.CAMPFIRE);
                assertHeat(helper, pos, radius, false, "diagonal, inside a cube but outside the sphere");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void heatWorksAtTheEdgesOfTheWorld(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos bottom = besideTest(helper).atY(level.getMinBuildHeight());
        BlockPos top = bottom.atY(level.getMaxBuildHeight() - 1);
        for (BlockPos pos : List.of(bottom, bottom.below(), top, top.above())) {
            int inside = pos.getY() < 0 ? 5 : -5;
            try (PlacedBlocks blocks = new PlacedBlocks(level)) {
                assertHeat(helper, pos, CROP_RADIUS, false, "before placing a campfire, y " + pos.getY());
                blocks.set(pos.above(inside), Blocks.CAMPFIRE);
                assertHeat(helper, pos, CROP_RADIUS, true, "campfire near y " + pos.getY());
            }
        }
        assertHeat(helper, top.above(100), CROP_RADIUS, false, "far above the world");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void radiusOutOfRangeIsRejected(GameTestHelper helper) {
        BlockPos pos = heatPos(helper);
        for (int radius : new int[] {-1, ClimateApi.MAX_HEAT_RADIUS + 1}) {
            boolean rejected = false;
            try {
                ClimateApi.get().hasHeatSourceNearby(helper.getLevel(), pos, radius);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "radius " + radius + " must be rejected");
        }
        assertHeat(helper, pos, ClimateApi.MAX_HEAT_RADIUS, false, "largest radius");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void queriesDoNotLoadChunks(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).offset(10_000, 0, 10_000);
        assertUnloadedAround(helper, pos, "before the query");
        assertSheltered(helper, pos, false, "unloaded chunk");
        assertHeat(helper, pos, ClimateApi.MAX_HEAT_RADIUS, false, "unloaded chunk");
        assertUnloadedAround(helper, pos, "after the query");
        helper.succeed();
    }

    /** The unloaded chunks come first in the scan, so this fails if one of them ends it. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void unloadedNeighboursDoNotHideHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos start = heatPos(helper);
        // Loads only this one chunk, and only for a moment.
        ChunkPos chunk = new ChunkPos(start.offset(20_000, 0, 20_000));
        level.getChunk(chunk.x, chunk.z);
        BlockPos pos = chunk.getBlockAt(0, start.getY(), 0);
        try (PlacedBlocks blocks = new PlacedBlocks(level)) {
            assertOnlyCornerLoaded(helper, chunk, "before the query");
            blocks.set(pos.east(2), Blocks.CAMPFIRE);
            assertHeat(helper, pos, CROP_RADIUS, true, "campfire in the loaded chunk");
            assertOnlyCornerLoaded(helper, chunk, "after the query");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void temperatureIgnoresRoofAndHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        float before = ClimateApi.get().temperature(level, pos);
        try (PlacedBlocks blocks = new PlacedBlocks(level)) {
            blocks.set(pos.above(3), Blocks.GLASS);
            blocks.set(pos.above(), Blocks.CAMPFIRE);
            assertSheltered(helper, pos, true, "glass above");
            assertHeat(helper, pos, CROP_RADIUS, true, "campfire above");
            helper.assertValueEqual(ClimateApi.get().temperature(level, pos), before, "temperature");
        }
        helper.succeed();
    }

    /** A column between this test and its neighbours, clear of the structure blocks and barriers of the framework. */
    private static BlockPos besideTest(GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO).offset(3, 0, 3);
    }

    /** High enough above the ground that radius 8 stays inside the world. */
    private static BlockPos heatPos(GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO).above(20);
    }

    private static void assertSheltered(GameTestHelper helper, BlockPos pos, boolean expected, String name) {
        helper.assertValueEqual(ClimateApi.get().isSheltered(helper.getLevel(), pos), expected, "sheltered: " + name);
    }

    private static void assertHeat(GameTestHelper helper, BlockPos pos, int radius, boolean expected, String name) {
        boolean actual = ClimateApi.get().hasHeatSourceNearby(helper.getLevel(), pos, radius);
        helper.assertValueEqual(actual, expected, "heat within " + radius + ": " + name);
    }

    /** Checks the chunk of the position and its neighbours, which is all that the largest radius can reach. */
    private static void assertUnloadedAround(GameTestHelper helper, BlockPos pos, String name) {
        int chunkX = SectionPos.blockToSectionCoord(pos.getX());
        int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
        for (int x = chunkX - 1; x <= chunkX + 1; x++) {
            for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
                helper.assertFalse(helper.getLevel().hasChunk(x, z), "chunk " + x + ", " + z + " is loaded " + name);
            }
        }
    }

    /** Checks that the chunk is loaded, but not its neighbours to the west and north. */
    private static void assertOnlyCornerLoaded(GameTestHelper helper, ChunkPos chunk, String name) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(level.hasChunk(chunk.x, chunk.z), "the chunk itself must be loaded " + name);
        helper.assertFalse(level.hasChunk(chunk.x - 1, chunk.z - 1), "north-west chunk is loaded " + name);
        helper.assertFalse(level.hasChunk(chunk.x - 1, chunk.z), "west chunk is loaded " + name);
        helper.assertFalse(level.hasChunk(chunk.x, chunk.z - 1), "north chunk is loaded " + name);
    }

    /**
     * Remembers the block states it replaces and puts them back on close, so a failed assertion cannot affect other
     * tests. Block entities are not kept, so it refuses to replace the structure block of a test.
     */
    private static final class PlacedBlocks implements AutoCloseable {
        // No updates to neighbours, so nothing flows, burns or drops.
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private final ServerLevel level;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        PlacedBlocks(ServerLevel level) {
            this.level = level;
        }

        void set(BlockPos pos, Block block) {
            set(pos, block.defaultBlockState());
        }

        void set(BlockPos pos, BlockState state) {
            BlockState previous = level.getBlockState(pos);
            if (previous.is(Blocks.STRUCTURE_BLOCK)) {
                throw new IllegalArgumentException("Would break the test at " + pos);
            }
            restore.push(() -> level.setBlock(pos, previous, FLAGS));
            level.setBlock(pos, state, FLAGS);
            if (level.getBlockState(pos) != state) {
                throw new IllegalStateException("Could not place " + state + " at " + pos);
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
