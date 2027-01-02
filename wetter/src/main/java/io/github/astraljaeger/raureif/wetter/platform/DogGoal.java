package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** What a dog does by itself while nobody wants anything of it. Wild wolves do the same. */
abstract class DogGoal extends Goal {
    /** Just before strolling. Sitting on command, fighting and following come first. */
    private static final int PRIORITY = 7;

    /** Ticks between two looks around. */
    static final int PAUSE = 400;

    /** As far as a dog of the game lets its owner go. */
    private static final double NEAR_OWNER = 10;

    final Wolf wolf;
    final ClimateApi climate;
    private int pause;

    DogGoal(Wolf wolf, ClimateApi climate) {
        this.wolf = wolf;
        this.climate = climate;
        rest(wolf.getRandom().nextInt(PAUSE)); // not all in the same tick
        setFlags(EnumSet.of(Flag.MOVE));
    }

    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Wolf wolf) {
            wolf.goalSelector.addGoal(PRIORITY, new DogsInTheHeat(wolf, ClimateApi.get()));
            wolf.goalSelector.addGoal(PRIORITY, new DogsInTheSnow(wolf, ClimateApi.get()));
        }
    }

    final void rest(int ticks) {
        pause = reducedTickDelay(ticks);
    }

    final ServerLevel level() {
        return (ServerLevel) wolf.level();
    }

    @Override
    public final boolean canUse() {
        if (--pause > 0) {
            return false;
        }
        rest(PAUSE);
        return isFree() && findSomething(level());
    }

    /** @return whether there is something to do now */
    abstract boolean findSomething(ServerLevel level);

    final boolean isFree() {
        return !wolf.isOrderedToSit()
                && !wolf.isLeashed()
                && !wolf.isPassenger()
                && !wolf.isInLove()
                && !wolf.isInterested()
                && wolf.getTarget() == null
                && isNearOwner(wolf.blockPosition());
    }

    /** In the game, a tame dog sits down by itself while its owner is not there. */
    final boolean isNearOwner(BlockPos pos) {
        LivingEntity owner = wolf.getOwner();
        return owner == null ? !wolf.isTame() : owner.distanceToSqr(pos.getBottomCenter()) <= NEAR_OWNER * NEAR_OWNER;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        wolf.getNavigation().stop();
        wolf.setInSittingPose(false);
    }
}
