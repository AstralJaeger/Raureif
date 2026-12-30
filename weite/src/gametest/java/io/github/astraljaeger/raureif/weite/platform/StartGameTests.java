package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.serialization.Lifecycle;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Where players begin in a new world. */
@GameTestHolder(WeiteMod.ID)
@PrefixGameTestTemplate(false)
public final class StartGameTests {
    private static final String TEMPLATE = "empty";
    private static final Factors B = new Factors(3, 3, 1);

    /** With larger climate zones, there is no mild land near the usual start here. */
    private static final long FAR = 25;

    /** There is some here. */
    private static final long NEAR = 202;

    private StartGameTests() {}

    /** What the game asks when it creates a world. The data are only those of this question. */
    private static ServerLevelData ask(TestLevels levels, ServerLevel level, BlockPos before) {
        PrimaryLevelData usual = (PrimaryLevelData) levels.server.getWorldData();
        PrimaryLevelData data = new PrimaryLevelData(
                usual.getLevelSettings(),
                usual.worldGenOptions(),
                PrimaryLevelData.SpecialWorldProperty.NONE,
                Lifecycle.stable());
        data.setSpawn(before, 0f);
        LevelEvent.CreateSpawnPosition event = new LevelEvent.CreateSpawnPosition(level, data);
        NeoForge.EVENT_BUS.post(event);
        boolean isMoved = !data.getSpawnPos().equals(before);
        if (event.isCanceled() != isMoved) {
            throw new IllegalStateException("the game must only skip its own choice if there is another one");
        }
        return data;
    }

    /**
     * On the ground in the chunk of the start. The game puts the bonus chest on a random column of it, which can be much higher or
     * lower than the start, so this looks at all of them.
     */
    private static long chests(ServerLevel level, BlockPos start) {
        level.getChunk(start); // without it, there would be no heights
        ChunkPos chunk = new ChunkPos(start);
        return BlockPos.betweenClosedStream(
                        chunk.getMinBlockX(), 0, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 0, chunk.getMaxBlockZ())
                .map(column -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below())
                .filter(ground -> level.getBlockState(ground).is(Blocks.CHEST))
                .count();
    }

    private static ServerLevel overworld(TestLevels levels) {
        return levels.level(Level.OVERWORLD, levels.overworld());
    }

    @GameTest(template = TEMPLATE)
    public static void beginsInAMildPlaceOnSafeGround(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(FAR)) {
            levels.world(B, List.of(Level.OVERWORLD));
            ServerLevel level = overworld(levels);
            long begin = System.nanoTime();
            BlockPos first = ask(levels, level, BlockPos.ZERO).getSpawnPos();
            helper.assertTrue(System.nanoTime() - begin < 30_000_000_000L, "far too slow for a new world");
            helper.assertValueEqual(chests(level, first), 0L, "bonus chests that nobody has asked for");
            BlockPos usual = level.getChunkSource().randomState().sampler().findSpawnPosition();
            BlockPos start = first;
            double distance = Math.sqrt(start.atY(0).distSqr(usual));
            helper.assertTrue(distance > MildStart.NEAR && distance < 8_600, "distance: " + distance);
            Holder<Biome> biome = level.getBiome(start);
            helper.assertTrue(
                    biome.value().hasPrecipitation() && biome.value().getBaseTemperature() >= 0.15f && !biome.is(MildStart.NO_START),
                    "begins in " + biome.getRegisteredName());
            helper.assertTrue(level.getBlockState(start).getCollisionShape(level, start).isEmpty(), "inside of a block");
            helper.assertTrue(level.getBlockState(start.below()).isFaceSturdy(level, start.below(), Direction.UP), "in the air");
            helper.assertTrue(start.getY() > level.getSeaLevel() - 1, "below the sea: " + start);
            helper.assertValueEqual(
                    level.getHeight(Heightmap.Types.WORLD_SURFACE, start.getX(), start.getZ()), start.getY(), "below something");
            for (int x = -8; x <= 8; x += 4) {
                for (int z = -8; z <= 8; z += 4) {
                    level.getChunk(start.offset(x, 0, z));
                    int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, start.getX() + x, start.getZ() + z);
                    helper.assertTrue(Math.abs(height - start.getY()) < 16, "a cliff " + x + ", " + z + ": " + height + ", " + start);
                }
            }
            // At the end, because it can be exactly at the start. The game does not place it any more if somebody else has chosen the start.
            levels.setOptions(new WorldOptions(FAR, true, true));
            helper.assertValueEqual(ask(levels, level, BlockPos.ZERO).getSpawnPos(), first, "the same seed again");
            helper.assertValueEqual(chests(level, first), 1L, "bonus chests");
        }
        helper.succeed();
    }

    /** With this seed, the first even ground is a few blocks away from the place that was looked at, and already in ice spikes. */
    @GameTest(template = TEMPLATE)
    public static void beginsOnTheRightSideOfABorder(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(308)) {
            levels.world(B, List.of(Level.OVERWORLD));
            ServerLevel level = overworld(levels);
            BlockPos start = ask(levels, level, BlockPos.ZERO).getSpawnPos();
            helper.assertFalse(start.equals(BlockPos.ZERO), "the usual start, so this proves nothing");
            Holder<Biome> biome = level.getBiome(start);
            helper.assertTrue(
                    biome.value().getBaseTemperature() >= 0.15f && !biome.is(MildStart.NO_START), "begins in " + biome.getRegisteredName());
        }
        helper.succeed();
    }

    /** Everything that must leave the start alone. */
    @GameTest(template = TEMPLATE)
    public static void leavesTheStartAlone(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(FAR)) {
            levels.world(B, List.of(Level.OVERWORLD));
            ServerLevel level = overworld(levels);
            BlockPos chosen = new BlockPos(5, 70, -3);
            helper.assertValueEqual(ask(levels, level, chosen).getSpawnPos(), chosen, "a start that a pack has chosen");
            levels.set(WeiteConfig.MILD_START, false);
            helper.assertValueEqual(ask(levels, level, BlockPos.ZERO).getSpawnPos(), BlockPos.ZERO, "switched off");
            levels.set(WeiteConfig.MILD_START, true);
            WorldFactors.setCurrent(WorldFactors.open(levels.folder(), true, B, List.of(Level.OVERWORLD)));
            helper.assertValueEqual(ask(levels, level, BlockPos.ZERO).getSpawnPos(), BlockPos.ZERO, "an older world");
            levels.world(Factors.USUAL, List.of(Level.OVERWORLD));
            helper.assertValueEqual(ask(levels, level, BlockPos.ZERO).getSpawnPos(), BlockPos.ZERO, "a world of usual size");
        }
        try (TestLevels levels = new TestLevels(helper).seed(NEAR)) {
            levels.world(B, List.of(Level.OVERWORLD));
            ServerLevel level = overworld(levels);
            helper.assertValueEqual(ask(levels, level, BlockPos.ZERO).getSpawnPos(), BlockPos.ZERO, "mild land close by");
            helper.assertValueEqual(level.getChunkSource().getLoadedChunksCount(), 0, "chunks for a world that is fine");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void biomesWithoutAStart(GameTestHelper helper) {
        Set<String> without = helper.getLevel()
                .registryAccess()
                .registryOrThrow(Registries.BIOME)
                .getTag(MildStart.NO_START)
                .orElseThrow()
                .stream()
                .map(biome -> biome.getRegisteredName().substring("minecraft:".length()))
                .collect(Collectors.toSet());
        for (String biome : List.of("ocean", "river", "beach", "lush_caves", "deep_dark", "mushroom_fields", "stony_shore", "jagged_peaks", "windswept_hills")) {
            helper.assertTrue(without.contains(biome), "begins in " + biome);
        }
        for (String biome : List.of("plains", "forest", "taiga", "swamp", "jungle", "dark_forest")) {
            helper.assertFalse(without.contains(biome), "never begins in " + biome);
        }
        helper.succeed();
    }
}
