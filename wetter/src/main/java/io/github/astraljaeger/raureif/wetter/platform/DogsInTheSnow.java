package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Dogs love snow. They run in circles until it flies, and then shake it off. Others nearby join in. On some nights, a tame one sits
 * down in it instead, like a guard.
 */
final class DogsInTheSnow extends DogGoal {
    /** One look in so many leads to something. */
    private static final int CHANCE = 4;

    private static final double SPEED = 1.4;

    /** Blocks. Others this close join in. */
    private static final int COMPANY = 8;

    /** Ticks that the game takes to let it shake. */
    private static final int SHAKING = 40;

    /** Ticks until it wants to play again, at least, and up to twice as many. */
    private static final int REST = 3_600;

    private boolean isInvited;
    private boolean isTired;
    private boolean isGuard;

    /** The circle. */
    private Vec3 middle = Vec3.ZERO;

    private float radius;
    private float angle;
    private float turn;

    /** Where it runs now. */
    private Vec3 next = Vec3.ZERO;

    /** Parts of the circle that are left. */
    private int left;

    /** Ticks until it has shaken off everything, or 0 while it runs. */
    private int shaking;

    private boolean isDone;

    DogsInTheSnow(Wolf wolf, ClimateApi climate) {
        super(wolf, climate);
    }

    @Override
    boolean findSomething(ServerLevel level) {
        boolean wants = isInvited || wolf.getRandom().nextInt(CHANCE) == 0;
        isInvited = false;
        isTired = false;
        if (!wants || !WetterConfig.DOGS_PLAY.getAsBoolean() || !isSnow(level, wolf.blockPosition())) {
            return false;
        }
        isGuard = wolf.isTame() && climate.isNight(level);
        return true;
    }

    /** @param ticks until it joins in */
    void invite(int ticks) {
        isInvited = true;
        rest(ticks);
    }

    /** At the feet, or below them. Not the snow that it would sink into. */
    private static boolean isSnow(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockState snow = state.isAir() ? level.getBlockState(pos.below()) : state;
        return snow.is(BlockTags.SNOW) && !snow.is(Blocks.POWDER_SNOW);
    }

    @Override
    public void start() {
        if (isGuard) {
            wolf.getNavigation().stop();
            wolf.setInSittingPose(true);
            return;
        }
        RandomSource random = wolf.getRandom();
        radius = 2.5f + random.nextFloat();
        angle = random.nextFloat() * Mth.TWO_PI;
        turn = random.nextBoolean() ? Mth.PI / 3 : -Mth.PI / 3;
        middle = wolf.position().subtract(Mth.cos(angle) * radius, 0, Mth.sin(angle) * radius);
        next = wolf.position();
        left = 8 + random.nextInt(6);
        shaking = 0;
        isDone = false;
        for (Wolf other : level().getEntitiesOfClass(Wolf.class, wolf.getBoundingBox().inflate(COMPANY), other -> other != wolf)) {
            for (WrappedGoal goal : other.goalSelector.getAvailableGoals()) {
                if (goal.getGoal() instanceof DogsInTheSnow same && !same.isTired) {
                    same.invite(random.nextInt(SHAKING));
                }
            }
        }
    }

    @Override
    public boolean canContinueToUse() {
        return WetterConfig.DOGS_PLAY.getAsBoolean() && isFree() && (isGuard ? climate.isNight(level()) && isSnow(level(), wolf.blockPosition()) : !isDone);
    }

    @Override
    public void tick() {
        if (isGuard) {
            return;
        }
        if (shaking > 0) {
            isDone = --shaking == 0;
        } else if (wolf.getNavigation().isDone() || wolf.distanceToSqr(next) < 2) {
            if (!runOn()) {
                shake();
            }
        } else if (wolf.tickCount % 2 == 0 && isSnow(level(), wolf.blockPosition())) {
            throwSnow(3, 0.1);
        }
    }

    /** To the next place on the circle that has snow. */
    private boolean runOn() {
        while (left-- > 0) {
            angle += turn;
            BlockPos pos = BlockPos.containing(middle.add(Mth.cos(angle) * radius, 0, Mth.sin(angle) * radius));
            for (int y : new int[] {0, 1, -1}) {
                BlockPos place = pos.above(y);
                if (isSnow(level(), place)
                        && isNearOwner(place)
                        && wolf.getNavigation().moveTo(place.getX() + 0.5, place.getY(), place.getZ() + 0.5, SPEED)) {
                    next = place.getBottomCenter();
                    return true;
                }
            }
        }
        return false;
    }

    /** As if it were wet. In the game, this also makes the sound. */
    private void shake() {
        shaking = SHAKING;
        wolf.getNavigation().stop();
        wolf.handleEntityEvent(EntityEvent.SHAKE_WETNESS);
        level().broadcastEntityEvent(wolf, EntityEvent.SHAKE_WETNESS);
        throwSnow(12, 0.3);
    }

    private void throwSnow(int count, double height) {
        level().sendParticles(ParticleTypes.ITEM_SNOWBALL, wolf.getX(), wolf.getY() + height, wolf.getZ(), count, 0.25, 0.1, 0.25, 0.05);
    }

    @Override
    public void stop() {
        super.stop();
        isTired = true;
        rest(REST + wolf.getRandom().nextInt(REST));
    }
}
