package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.SnowCover;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lets snow build up and melt by temperature, instead of the rule of the game. Public only because the mixins run inside
 * classes of the game. Only used on the server thread.
 */
public final class SnowLayers {
    /** Blocks that snow may replace. Everything else stays, except for air. */
    static final TagKey<Block> REPLACEABLE = tag("snow_replaceable");

    /** Blocks that snow never lies on, in addition to those that {@link #carriesSnow} rules out. */
    static final TagKey<Block> NO_SNOW = tag("no_snow");

    /** Block changes per tick in each dimension, snow and ice together. Only reached if many players see their first snowfall far apart. */
    static final int CHANGES_PER_TICK = 64;

    /** As in vanilla, where existing snow melts from a light level of 12. */
    private static final int BRIGHTEST_LIGHT = 9;

    static final SnowLayers INSTANCE = new SnowLayers(ClimateApi.get(), Snowfall.INSTANCE, GroundMixinPlugin::isInPlace);

    private final ClimateApi climate;
    private final Snowfall snowfall;
    private final Predicate<Part> inPlace;
    private final PerLevel<ChangeBudget> budgets = new PerLevel<>(level -> new ChangeBudget(CHANGES_PER_TICK));

    /** @param inPlace whether the mixins for a part have found their place */
    SnowLayers(ClimateApi climate, Snowfall snowfall, Predicate<Part> inPlace) {
        this.climate = climate;
        this.snowfall = snowfall;
        this.inPlace = inPlace;
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, name));
    }

    /** Called by the mixin when the game is about to place snow by its own rule. */
    public static boolean placesSnowItself(ServerLevel level, boolean vanilla) {
        return vanilla && !INSTANCE.isOn(level);
    }

    /**
     * Called by the mixin when the game thinks that a grass block gets no light. It lets grass die below more than one
     * layer of snow. This does not depend on the setting for snow, because snow stays when it is switched off.
     */
    public static boolean keepsGrass(LevelReader level, BlockPos grass) {
        if (!INSTANCE.climate.isActive()) {
            return false;
        }
        BlockState above = level.getBlockState(grass.above());
        return above.is(Blocks.SNOW) && above.getValue(SnowLayerBlock.LAYERS) <= SnowCover.MOST_LAYERS;
    }

    /**
     * Called by the mixins when the game wants to spawn a mob. In vanilla, none has room in more than one layer of snow,
     * so nothing would spawn outdoors in winter. All other rules stay, such as those for light and distance.
     *
     * @return how much higher the mob must stand
     */
    public static double spawnLift(Level level, double x, double y, double z) {
        if (!(level instanceof ServerLevel server) || !INSTANCE.inPlace.test(Part.SPAWNING)) {
            return 0;
        }
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState snow = server.getBlockState(pos);
        // Snow that players use below a roof or in a warm dimension still keeps mobs away.
        return snow.is(Blocks.SNOW)
                        && snow.getValue(SnowLayerBlock.LAYERS) > 1
                        && snow.getValue(SnowLayerBlock.LAYERS) <= WetterConfig.MAX_LAYERS.getAsInt()
                        && INSTANCE.isOn(server)
                        && server.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) == pos.getY()
                ? snow.getCollisionShape(server, pos).max(Direction.Axis.Y)
                : 0;
    }

    /** Whether Wetter places and melts snow here. Otherwise the game does it by its own rule. */
    boolean isOn(ServerLevel level) {
        return inPlace.test(Part.SNOW) && snowfall.isByTemperature(level);
    }

    ChangeBudget budget(ServerLevel level) {
        return budgets.of(level);
    }

    /**
     * One turn of a column: at most one layer more or less. It can be called for any column and any number of times, also
     * within one tick. It never loads a chunk.
     */
    void turn(ServerLevel level, int x, int z, RandomSource random, ChangeBudget budget) {
        if (!isOn(level)) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk != null) {
            BlockPos highest = GroundTurn.highest(chunk, x, z);
            turn(level, chunk, highest, chunk.getBlockState(highest), random, budget);
        }
    }

    /**
     * The same where it is on, for a column in a chunk that is loaded.
     *
     * @param highest the highest block that keeps off rain, see {@link GroundTurn#highest}
     */
    void turn(
            ServerLevel level, LevelChunk chunk, BlockPos highest, BlockState state, RandomSource random, ChangeBudget budget) {
        // Snow does not count for the height, so it lies there and not below.
        turn(level, chunk, highest.above(), state, Blizzard.falling(climate, level), random, budget);
        if (state.is(BlockTags.LEAVES)) {
            // Old snow below a tree that has grown since.
            BlockPos ground = GroundTurn.belowLeaves(chunk, highest);
            if (ground.getY() < highest.getY()) {
                turn(level, chunk, ground.above(), chunk.getBlockState(ground), Falling.NOTHING, random, budget);
            }
        }
    }

    private void turn(
            ServerLevel level,
            LevelChunk chunk,
            BlockPos pos,
            BlockState ground,
            Falling falling,
            RandomSource random,
            ChangeBudget budget) {
        BlockState before = chunk.getBlockState(pos);
        boolean snow = before.is(Blocks.SNOW);
        // Most columns end here on most days. The biome and its temperature take the longest, so they come last.
        if (!snow && falling == Falling.NOTHING || level.isOutsideBuildHeight(pos) || !snow && !hasRoom(before, ground)) {
            return;
        }
        int layers = snow ? before.getValue(SnowLayerBlock.LAYERS) : 0;
        float temperature = climate.temperature(level, pos);
        // A heatwave melts nothing, as for chunks that are not loaded. Rain that a command brings then is still rain.
        int next = SnowCover.next(
                layers,
                WetterConfig.MAX_LAYERS.getAsInt(),
                temperature - Heatwave.heat(climate, level),
                SnowRule.isSnow(temperature) ? falling : Falling.NOTHING,
                random.nextFloat());
        if (next != layers && level.getBiome(pos).value().hasPrecipitation()) {
            change(level, chunk, pos, before, next, random, budget);
        }
    }

    /**
     * Brings the snow in a place to another depth, if it may change there.
     *
     * @param before the block there now: snow, air, or something that snow may replace
     * @param next any number of layers up to the limit
     * @return whether it has changed
     */
    boolean change(
            ServerLevel level,
            LevelChunk chunk,
            BlockPos pos,
            BlockState before,
            int next,
            RandomSource random,
            ChangeBudget budget) {
        boolean snow = before.is(Blocks.SNOW);
        int layers = snow ? before.getValue(SnowLayerBlock.LAYERS) : 0;
        if (!(next > layers ? canBuildUp(level, chunk, pos, before) : canMelt(chunk, pos))) {
            return false;
        }
        if (next > 1 && next > layers && !inPlace.test(Part.GRASS)) {
            next = 1; // only bare ground gets here
        }
        BlockState ground = chunk.getBlockState(pos.below());
        boolean changesGround = ground.hasProperty(BlockStateProperties.SNOWY)
                && ground.getValue(BlockStateProperties.SNOWY) != next > 0;
        if (!budget.take(level.getGameTime(), changesGround ? 2 : 1, random.nextFloat())) {
            return false;
        }
        BlockState after = next == 0
                ? Blocks.AIR.defaultBlockState()
                : Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, next);
        if (next > layers) {
            Block.pushEntitiesUp(before, after, level, pos);
        }
        // What a pack lets snow replace may consist of two blocks, such as tall grass.
        if (snow || before.isAir()) {
            GroundBlocks.set(level, pos, after);
        } else {
            level.setBlock(pos, after, Block.UPDATE_ALL);
        }
        if (changesGround) {
            GroundBlocks.set(level, pos.below(), ground.setValue(BlockStateProperties.SNOWY, next > 0));
        }
        return true;
    }

    private boolean canBuildUp(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState before) {
        return (before.isAir() || inPlace.test(Part.GRASS))
                && level.getGameRules().getInt(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT) > 0
                && hasRoom(before, chunk.getBlockState(pos.below()))
                && level.getBrightness(LightLayer.BLOCK, pos) <= BRIGHTEST_LIGHT
                && Blocks.SNOW.defaultBlockState().canSurvive(level, pos);
    }

    /** Whether snow can lie there at all, as far as the two blocks themselves decide it. */
    private static boolean hasRoom(BlockState before, BlockState ground) {
        return (before.isAir() || before.is(Blocks.SNOW) || isReplaceable(before)) && carriesSnow(ground);
    }

    private static boolean isReplaceable(BlockState state) {
        return state.is(REPLACEABLE) && !state.hasBlockEntity() && state.getFluidState().isEmpty();
    }

    /**
     * Snow lets no light through, so it must not lie on glass or anything else that players can use as a window. Crops
     * below would lose their light and break. The leaves of trees are the exception, but not those of a hedge.
     */
    private static boolean carriesSnow(BlockState ground) {
        return !ground.hasBlockEntity()
                && !ground.is(NO_SNOW)
                && (ground.canOcclude()
                        || ground.is(BlockTags.LEAVES)
                                && !(ground.hasProperty(LeavesBlock.PERSISTENT)
                                        && ground.getValue(LeavesBlock.PERSISTENT)));
    }

    /** Not if something lies on it, such as a carpet, and not on snow blocks, as on high mountains and in builds. */
    private static boolean canMelt(LevelChunk chunk, BlockPos pos) {
        BlockState above = chunk.getBlockState(pos.above());
        return (above.isAir() || above.is(BlockTags.LEAVES))
                && !chunk.getBlockState(pos.below()).is(BlockTags.SNOW);
    }
}
