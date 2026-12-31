package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.SnowCover;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What Wetter does in a fast way must end the same as in the simple way, which is written down here. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class SameResultGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "same_result";

    private SameResultGameTests() {}

    private static BlockState snow(int layers) {
        return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
    }

    /** One turn at a time, with each kind of ground, weather and chance. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void snowTurns(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
            List<BlockState> grounds = List.of(
                    Blocks.STONE.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.ICE.defaultBlockState(),
                    Blocks.PACKED_ICE.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.CHEST.defaultBlockState(),
                    Blocks.FARMLAND.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.OAK_SLAB.defaultBlockState(),
                    leaves.setValue(LeavesBlock.PERSISTENT, true), leaves.setValue(LeavesBlock.PERSISTENT, false));
            List<BlockState> befores = List.of(
                    Blocks.AIR.defaultBlockState(), snow(1), snow(3), snow(4), snow(5), snow(8),
                    Blocks.SHORT_GRASS.defaultBlockState(), Blocks.RAIL.defaultBlockState(), Blocks.WHITE_CARPET.defaultBlockState());
            int more = 0;
            int less = 0;
            for (BlockState ground : grounds) {
                for (BlockState before : befores) {
                    for (float temperature : new float[] {-5, 0, 3, 10}) {
                        for (boolean rain : new boolean[] {false, true}) {
                            for (float chance : new float[] {0, 0.2f, 0.6f, 0.99f}) {
                                TestClimate.fix(temperature);
                                session.level.setRainLevel(rain ? 1 : 0);
                                List<BlockState> expected = session.after(ground, before, () -> slowTurn(session, chance));
                                List<BlockState> actual = session.after(ground, before, () -> SnowLayers.INSTANCE.turn(
                                        session.level, session.pos.getX(), session.pos.getZ(), always(chance), new ChangeBudget(64)));
                                helper.assertValueEqual(
                                        actual, expected, before + " on " + ground + " at " + temperature + ", " + rain + ", " + chance);
                                more += layers(actual.get(1)) > layers(before) ? 1 : 0;
                                less += layers(actual.get(1)) < layers(before) ? 1 : 0;
                            }
                        }
                    }
                }
            }
            helper.assertTrue(more > 30 && less > 30, "turns with more and less snow: " + more + ", " + less);
        }
        helper.succeed();
    }

    private static int layers(BlockState state) {
        return state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 0;
    }

    private static RandomSource always(float chance) {
        return (RandomSource) Proxy.newProxyInstance(
                RandomSource.class.getClassLoader(), new Class<?>[] {RandomSource.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("nextFloat")) {
                        return chance;
                    }
                    throw new AssertionError(method);
                });
    }

    /** First the temperature and the chance, and only then the blocks. */
    private static void slowTurn(Session session, float chance) {
        LevelChunk chunk = session.level.getChunkAt(session.pos);
        int x = session.pos.getX();
        int z = session.pos.getZ();
        BlockPos top = session.pos.atY(chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1);
        slowTurn(session, chunk, top, session.level.isRaining() ? Falling.USUAL : Falling.NOTHING, chance);
        if (chunk.getBlockState(top.below()).is(BlockTags.LEAVES)) {
            int ground = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
            slowTurn(session, chunk, top.atY(ground), Falling.NOTHING, chance);
        }
    }

    private static void slowTurn(Session session, LevelChunk chunk, BlockPos pos, Falling falling, float chance) {
        BlockState before = chunk.getBlockState(pos);
        float temperature = ClimateApi.get().temperature(session.level, pos);
        int next = SnowCover.next(
                layers(before),
                WetterConfig.MAX_LAYERS.getAsInt(),
                temperature,
                SnowRule.isSnow(temperature) ? falling : Falling.NOTHING,
                chance);
        if (next != layers(before)) {
            SnowLayers.INSTANCE.change(session.level, chunk, pos, before, next, always(chance), new ChangeBudget(64));
        }
    }

    /** Ice below something that was built later, also after some of it is gone and after a restart. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void coveredIce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            LevelChunk chunk = session.level.getChunkAt(session.pos);
            RandomSource random = RandomSource.create(5);
            List<BlockPos> places = new ArrayList<>();
            for (int i = 0; i < 60; i++) {
                places.add(session.pos.offset(random.nextInt(4), random.nextInt(8), random.nextInt(4)));
            }
            places.forEach(place -> FrozenWater.freeze(session.level, chunk, place, FrozenWater.STILL));
            assertCovered(helper, session, chunk, "at first");
            for (int i = 0; i < 40; i++) {
                session.level.setBlock(places.get(i), Blocks.STONE.defaultBlockState(), GroundBlocks.QUIETLY);
            }
            assertCovered(helper, session, chunk, "after some is gone");
            var saved = chunk.writeAttachmentsToNBT(session.level.registryAccess());
            chunk.removeData(FrozenWater.TYPE);
            chunk.readAttachmentsFromNBT(session.level.registryAccess(), saved);
            helper.assertTrue(FrozenWater.isAnyIn(chunk), "ice after a restart");
            assertCovered(helper, session, chunk, "after a restart");
        }
        helper.succeed();
    }

    private static void assertCovered(GameTestHelper helper, Session session, LevelChunk chunk, String when) {
        List<BlockPos> all = FrozenWater.positions(chunk);
        int found = 0;
        for (BlockPos top : BlockPos.betweenClosed(session.pos, session.pos.offset(4, 9, 4))) {
            int highest = all.stream()
                    .filter(place -> place.getX() == top.getX() && place.getZ() == top.getZ())
                    .mapToInt(BlockPos::getY)
                    .max()
                    .orElse(Integer.MAX_VALUE);
            BlockPos expected = highest < top.getY() ? top.atY(highest) : null;
            BlockPos actual = FrozenWater.covered(chunk, top.immutable());
            helper.assertTrue(
                    expected == null ? actual == null : expected.equals(actual),
                    "ice below " + top + " " + when + ": " + actual + " and not " + expected);
            found += expected == null ? 0 : 1;
        }
        helper.assertTrue(found > 10, "covered ice " + when + ": " + found);
    }

    /** A creature looks for a new way after the same changes as in the game, and players see all of them. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void creaturesFindNewWays(GameTestHelper helper) {
        // Where four chunks meet, so that a way leads through more than one.
        try (Session session = new Session(helper, new ChunkPos(helper.absolutePos(BlockPos.ZERO)).getBlockAt(0, 150, 0))) {
            for (BlockPos place : session.box(0, 0)) {
                session.set(place.below(), Blocks.STONE.defaultBlockState());
            }
            Pig pig = EntityType.PIG.create(session.level);
            session.later(pig::discard);
            BlockPos start = session.pos.offset(-5, 0, 0);
            pig.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
            pig.setOnGround(true);
            session.level.addFreshEntity(pig);
            BlockPos goal = start.east(5);
            pig.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1);
            helper.assertTrue(pig.getNavigation().getPath() != null, "the pig has no way at first");
            int near = 0;
            int far = 0;
            for (int layers : new int[] {1, 4}) {
                for (BlockPos place : session.box(0, 3)) {
                    boolean expected = isNewWay(
                            session, pig, place, () -> session.level.setBlock(place, snow(layers), GroundBlocks.QUIETLY));
                    boolean actual = isNewWay(session, pig, place, () -> {
                        GroundBlocks.set(session.level, place, snow(layers));
                        CatchUp.INSTANCE.onLevelTick(new LevelTickEvent.Post(() -> true, session.level));
                    });
                    helper.assertValueEqual(actual, expected, "a new way after " + layers + " layers at " + place);
                    helper.assertTrue(session.level.getBlockState(place) == Blocks.AIR.defaultBlockState(), "the test cleans up");
                    near += expected ? 1 : 0;
                    far += layers > 1 && !expected ? 1 : 0;
                }
            }
            helper.assertTrue(near > 20 && far > 20, "changes near and far from the way: " + near + ", " + far);
        }
        helper.succeed();
    }

    private static boolean isNewWay(Session session, Pig pig, BlockPos place, Runnable change) {
        session.later(20 + 1); // the game looks for a new way once per second at most
        GroundBlocks.tellCreatures(session.level); // of what was changed before
        pig.getNavigation().recomputePath();
        session.later(20 + 1);
        Path before = pig.getNavigation().getPath();
        session.forgetChanges(place);
        change.run();
        session.helper.assertTrue(session.hasChanges(place), "players do not see the change at " + place);
        boolean isNew = pig.getNavigation().getPath() != before;
        session.set(place, Blocks.AIR.defaultBlockState());
        return isNew;
    }

    /** Empty air high above the test, in plains. On close, everything is as before. */
    private static final class Session implements AutoCloseable {
        private static final int RADIUS = 7;

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        /** In the middle of a chunk. */
        Session(GameTestHelper helper) {
            this(helper, new ChunkPos(helper.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(150));
        }

        Session(GameTestHelper helper, BlockPos pos) {
            this.helper = helper;
            this.pos = pos;
            level = helper.getLevel();
            TestChunks.settle(helper, pos.offset(-16, 0, -16), pos.offset(16, 0, 16));
            float rain = level.getRainLevel(1f);
            GameRules.IntegerValue rule = level.getGameRules().getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT);
            int height = rule.get();
            ServerLevelData data = (ServerLevelData) level.getLevelData();
            long time = data.getGameTime();
            later(() -> {
                TestClimate.fix(null);
                level.setRainLevel(rain);
                rule.set(height, level.getServer());
                data.setGameTime(time);
                clear();
            });
            rule.set(1, level.getServer());
            override(WetterConfig.SNOW, true);
            override(WetterConfig.MAX_LAYERS, 4);
            var biome = level.getBiome(pos);
            later(() -> fillBiome(biome));
            fillBiome(level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
            clear();
        }

        private void fillBiome(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            pos.offset(-RADIUS, -8, -RADIUS),
                            pos.offset(RADIUS, 12, RADIUS),
                            (net.minecraft.core.Holder.Reference<net.minecraft.world.level.biome.Biome>) biome)
                    .orThrow();
        }

        private <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            later(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void later(Runnable undo) {
            restore.push(undo);
        }

        void later(int ticks) {
            ServerLevelData data = (ServerLevelData) level.getLevelData();
            data.setGameTime(data.getGameTime() + ticks);
        }

        List<BlockPos> box(int lowest, int highest) {
            List<BlockPos> places = new ArrayList<>();
            BlockPos.betweenClosed(pos.offset(-RADIUS, lowest, -RADIUS), pos.offset(RADIUS, highest, RADIUS))
                    .forEach(place -> places.add(place.immutable()));
            return places;
        }

        void set(BlockPos place, BlockState state) {
            if (level.getBlockEntity(place) != null) {
                level.removeBlockEntity(place); // so that nothing drops
            }
            level.setBlock(place, state, GroundBlocks.QUIETLY);
        }

        /** From above, or something could lose its floor. */
        private void clear() {
            box(-3, 10).reversed().forEach(place -> set(place, Blocks.AIR.defaultBlockState()));
        }

        /** Ground, place and the one above it, after a turn that begins with these blocks. */
        List<BlockState> after(BlockState ground, BlockState before, Runnable turn) {
            set(pos.below(2), Blocks.STONE.defaultBlockState());
            set(pos.below(), ground);
            set(pos, before);
            turn.run();
            List<BlockState> after =
                    List.of(level.getBlockState(pos.below()), level.getBlockState(pos), level.getBlockState(pos.above()));
            set(pos, Blocks.AIR.defaultBlockState());
            return after;
        }

        // Whether the game will send changes in a chunk. It keeps that to itself.

        private ChunkHolder holder(BlockPos place) throws ReflectiveOperationException {
            Method find = ChunkMap.class.getDeclaredMethod("getVisibleChunkIfPresent", long.class);
            find.setAccessible(true);
            return (ChunkHolder) find.invoke(level.getChunkSource().chunkMap, new ChunkPos(place).toLong());
        }

        private Set<?>[] changes(BlockPos place) {
            try {
                Field changes = ChunkHolder.class.getDeclaredField("changedBlocksPerSection");
                changes.setAccessible(true);
                return (Set<?>[]) changes.get(holder(place));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        void forgetChanges(BlockPos place) {
            changes(place)[level.getSectionIndex(place.getY())] = null;
        }

        boolean hasChanges(BlockPos place) {
            return changes(place)[level.getSectionIndex(place.getY())] != null;
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
