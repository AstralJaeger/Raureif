package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Cats know that a blizzard is coming. From its warning until its end, they look for a warm fire below a roof and curl up there. A
 * tamed cat that was told to sit stays where it is, and one that follows its owner does not stay behind.
 */
final class CatsByTheFire extends Goal {
    /** Warm blocks that are no heat source for everybody else, such as the oven of another mod that only warms a room. */
    private static final TagKey<Block> ALSO_WARM =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "cats_like"));

    /** The cats of the maintainer. They get the best place. With an underscore, they also look like them, see {@link RealCats}. */
    private static final Set<String> SPECIAL = Set.of("findus", "aristoteles", "_findus", "_aristoteles");

    /** As for lying on a bed. Only fish is more important. */
    private static final int PRIORITY = 5;

    private static final double SPEED = 1.1;

    /** Blocks that a cat looks around for a fire. */
    private static final int RANGE = 12;

    private static final int HEIGHT = 4;

    /** Blocks from the fire to the last place around it. */
    private static final int AROUND = 3;

    /** So many fires and places a cat thinks about. The closest ones can be behind a wall. */
    private static final int MOST_FIRES = 4;

    /** Of all fires together. */
    private static final int MOST_PLACES = 24;

    /** Ticks between two looks, because most cats have no fire. */
    private static final int PAUSE = 200;

    /** Ticks after which a cat that cannot get there gives up. */
    private static final int PATIENCE = 600;

    /** As far as a cat of the game lets its owner go. */
    private static final double NEAR_OWNER = 10;

    private final Cat cat;
    private final ClimateApi climate;
    private int pause;
    private int walked;

    /** Where it lies or goes. Nobody else may have it. */
    @Nullable
    private BlockPos place;

    @Nullable
    private BlockPos fire;

    CatsByTheFire(Cat cat, ClimateApi climate) {
        this.cat = cat;
        this.climate = climate;
        pause = reducedTickDelay(cat.getRandom().nextInt(PAUSE)); // not all in the same tick
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Cat cat) {
            cat.goalSelector.addGoal(PRIORITY, new CatsByTheFire(cat, ClimateApi.get()));
        }
    }

    /**
     * The best places touch the fire, and a cat cuts corners and is pushed by others. In the game, it would get hurt, run around in
     * panic, often through the fire again, and sometimes die.
     */
    static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Cat cat
                && (event.getSource().is(DamageTypes.CAMPFIRE) || event.getSource().is(DamageTypes.IN_FIRE))
                && cat.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof CatsByTheFire)) {
            event.setCanceled(true);
            cat.clearFire(); // flames without logs have already set it alight
        }
    }

    @Override
    public boolean canUse() {
        if (--pause > 0) {
            return false;
        }
        pause = reducedTickDelay(PAUSE);
        if (!wantsWarmth()) {
            return false;
        }
        return findPlace((ServerLevel) cat.level());
    }

    /** The cheap questions first. */
    private boolean wantsWarmth() {
        return WetterConfig.CATS.getAsBoolean()
                && !cat.isOrderedToSit()
                && !cat.isLeashed()
                && !cat.isPassenger()
                && !ownerLeaves()
                && isBlizzard((ServerLevel) cat.level());
    }

    private boolean ownerLeaves() {
        LivingEntity owner = cat.getOwner();
        return owner != null && owner.distanceToSqr(cat) > NEAR_OWNER * NEAR_OWNER;
    }

    /** Also while it is only announced. */
    private static boolean isBlizzard(ServerLevel level) {
        PlannedEvent event = WeatherSchedules.INSTANCE.visibleEvent(level);
        return event != null && event.type() == WeatherEvent.BLIZZARD;
    }

    /** With a single search for a way to all places at once, because most of the time there is none. */
    private boolean findPlace(ServerLevel level) {
        List<BlockPos> fires = new ArrayList<>();
        for (BlockPos pos : BlockPos.withinManhattan(cat.blockPosition(), RANGE, HEIGHT, RANGE)) {
            if (isFire(level, pos)) {
                fires.add(pos.immutable());
                if (fires.size() == MOST_FIRES) {
                    break;
                }
            }
        }
        if (fires.isEmpty()) {
            return false;
        }
        Set<BlockPos> taken = takenPlaces(level);
        return isSpecial() && goTo(level, fires, taken, 1, 1) || goTo(level, fires, taken, 2, AROUND);
    }

    /** What other cats have chosen, also while they are still on their way. */
    private Set<BlockPos> takenPlaces(ServerLevel level) {
        Set<BlockPos> taken = new HashSet<>();
        for (Cat other : level.getEntitiesOfClass(Cat.class, cat.getBoundingBox().inflate(2 * RANGE), other -> other != cat)) {
            taken.add(other.blockPosition());
            for (WrappedGoal goal : other.goalSelector.getAvailableGoals()) {
                if (goal.getGoal() instanceof CatsByTheFire same && same.place != null) {
                    taken.add(same.place);
                }
            }
        }
        return taken;
    }

    /** The place right at a fire is for two special cats, even if nobody lies there. */
    private boolean goTo(ServerLevel level, List<BlockPos> fires, Set<BlockPos> taken, int from, int to) {
        Map<BlockPos, BlockPos> places = new HashMap<>();
        for (BlockPos each : fires) {
            int found = 0;
            for (BlockPos pos : BlockPos.withinManhattan(each, to, 1, to)) {
                int distance = pos.distManhattan(each);
                if (found < MOST_PLACES / MOST_FIRES
                        && distance >= from
                        && distance <= to
                        && !taken.contains(pos)
                        && isGoodPlace(level, pos)
                        && (isOpen(level, pos, each, BlockState::isSolidRender)
                                || isOpen(level, pos.above(), each.above(), BlockState::isCollisionShapeFullBlock))) {
                    places.putIfAbsent(pos.immutable(), each);
                    found++;
                }
            }
        }
        Path path = places.isEmpty() ? null : cat.getNavigation().createPath(places.keySet(), 0);
        if (path == null || !path.canReach()) {
            return false;
        }
        place = path.getTarget();
        fire = places.get(place);
        return true;
    }

    private boolean isFire(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return !state.isAir()
                && (climate.isHeatSource(state)
                        || state.is(ALSO_WARM) && state.getOptionalValue(BlockStateProperties.LIT).orElse(true))
                && climate.isSheltered(level, pos.above());
    }

    /** On firm ground, not in a fire, and not too far from its owner, or it would walk to and fro. */
    private boolean isGoodPlace(ServerLevel level, BlockPos pos) {
        LivingEntity owner = cat.getOwner();
        return level.isLoaded(pos)
                && level.isEmptyBlock(pos)
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && !climate.isHeatSource(level.getBlockState(pos.below()))
                && climate.isSheltered(level, pos)
                && (owner == null || owner.distanceToSqr(pos.getBottomCenter()) <= NEAR_OWNER * NEAR_OWNER);
    }

    /**
     * Whether no wall is between a place and a fire, or a cat would lie outside of the house in which it burns. Asked for the blocks
     * above them too, because one can lie behind the low edge of a fireplace. Glass right before the fire is no wall, but a window
     * above one is.
     */
    private static boolean isOpen(ServerLevel level, BlockPos place, BlockPos fire, BlockBehaviour.StatePredicate isWall) {
        return BlockGetter.traverseBlocks(
                place.getCenter(),
                fire.getCenter(),
                level,
                (blocks, pos) -> !pos.equals(fire) && (!blocks.isLoaded(pos) || isWall.test(blocks.getBlockState(pos), blocks, pos)) ? false : null,
                blocks -> true);
    }

    private boolean isSpecial() {
        return cat.hasCustomName() && SPECIAL.contains(cat.getCustomName().getString().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean canContinueToUse() {
        return walked < PATIENCE && wantsWarmth() && cat.level().isEmptyBlock(place) && isFire((ServerLevel) cat.level(), fire);
    }

    @Override
    public void start() {
        walked = 0;
        cat.setInSittingPose(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        boolean isThere = cat.blockPosition().equals(place); // and not in that of another cat
        cat.setLying(isThere);
        if (isThere) {
            walked = 0;
            cat.getNavigation().stop();
        } else if (walked++ % 40 == 0) {
            // With a position instead of a path, the game would already be content with a block beside it.
            cat.getNavigation().moveTo(cat.getNavigation().createPath(place, 0), SPEED);
        }
    }

    @Override
    public void stop() {
        cat.setLying(false);
        cat.getNavigation().stop();
        place = null;
        fire = null;
    }
}
