package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariants;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** In the heat, dogs go into shallow water or sit down in the shade until it is cooler. Those from hot places do not mind. */
final class DogsInTheHeat extends DogGoal {
    private static final double SPEED = 1;

    /** Blocks that it looks around. */
    private static final int RANGE = 12;

    private static final int HEIGHT = 2;

    /** Columns of blocks per look. It looks again soon, so it need not see everything at once. */
    private static final int COLUMNS = 40;

    /** Ticks after which a dog that cannot get there gives up. */
    private static final int PATIENCE = 600;

    /** Ticks between two times that one hears it pant, on average. */
    private static final int PANTING = 200;

    private BlockPos place = BlockPos.ZERO;
    private int walked;

    DogsInTheHeat(Wolf wolf, ClimateApi climate) {
        super(wolf, climate);
    }

    @Override
    boolean findSomething(ServerLevel level) {
        if (!isTooHot(level)) {
            return false;
        }
        Set<BlockPos> water = new HashSet<>();
        Set<BlockPos> shade = new HashSet<>();
        BlockPos here = wolf.blockPosition();
        if (isShade(level, here)) {
            shade.add(here);
        }
        RandomSource random = wolf.getRandom();
        for (int i = 0; i < COLUMNS; i++) {
            BlockPos column = here.offset(random.nextIntBetweenInclusive(-RANGE, RANGE), 0, random.nextIntBetweenInclusive(-RANGE, RANGE));
            if (!level.isLoaded(column) || !isNearOwner(column)) {
                continue;
            }
            for (int y = -HEIGHT; y <= HEIGHT; y++) {
                BlockPos pos = column.above(y);
                if (isShallowWater(level, pos)) {
                    water.add(pos);
                } else if (isShade(level, pos)) {
                    shade.add(pos);
                }
            }
        }
        return choose(water) || choose(shade);
    }

    /** The cheap questions first. */
    private boolean isTooHot(ServerLevel level) {
        return WetterConfig.DOGS_SEEK_SHADE.getAsBoolean()
                && climate.hasSeasons(level)
                && Stream.of(WolfVariants.RUSTY, WolfVariants.SPOTTED, WolfVariants.STRIPED).noneMatch(wolf.getVariant()::is)
                && climate.temperature(level, wolf.blockPosition()) >= ClimateApi.COOL_ENOUGH;
    }

    /** Only still water. A stream would carry it away. */
    private static boolean isShallowWater(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER)
                && fluid.isSource()
                && level.isEmptyBlock(pos.above())
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    private boolean isShade(ServerLevel level, BlockPos pos) {
        return WalkNodeEvaluator.getPathTypeStatic(wolf, pos) == PathType.WALKABLE && climate.isSheltered(level, pos);
    }

    /** With a single search for a way to all places at once. */
    private boolean choose(Set<BlockPos> places) {
        Path path = places.isEmpty() ? null : wolf.getNavigation().createPath(places, 0);
        if (path == null || !path.canReach()) {
            return false;
        }
        place = path.getTarget();
        return true;
    }

    @Override
    public void start() {
        walked = 0;
    }

    @Override
    public boolean canContinueToUse() {
        return walked < PATIENCE && isFree() && isTooHot(level());
    }

    @Override
    public void tick() {
        // In water, it swims a little above the ground.
        boolean isThere = wolf.blockPosition().equals(place) || wolf.isInWater() && wolf.blockPosition().below().equals(place);
        wolf.setInSittingPose(isThere && !wolf.isInWater());
        if (!isThere) {
            if (walked++ % 40 == 0) {
                wolf.getNavigation().moveTo(wolf.getNavigation().createPath(place, 0), SPEED);
            }
            return;
        }
        walked = 0;
        wolf.getNavigation().stop();
        if (wolf.getRandom().nextInt(PANTING) == 0) {
            wolf.playSound(SoundEvents.WOLF_PANT, 0.4f, wolf.getVoicePitch());
        }
    }
}
