package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/**
 * On cold evenings, villagers stand around a fire that burns near their bell until they go to bed.
 *
 * <p>This only tells their brain where to walk and look, as the bell of the game does. As a part of the brain itself, it would be lost
 * whenever a villager gets another job.
 */
final class VillagersByTheFire extends Goal {
    /** Time of day from which on they meet at the bell. */
    private static final int EVENING = 10_000;

    private static final int BED_TIME = 12_000;

    /** Blocks from the bell to the fire. */
    private static final int RANGE = 24;

    private static final int HEIGHT = 8;

    /** Steps to the fire, at most. So nobody walks out of a trading hall through half of the village. */
    private static final int LONGEST_WAY = 32;

    private static final int MOST_GUESTS = 8;

    /** Blocks to others at the same fire. */
    private static final double COMPANY = 6;

    /** Ticks between two looks of a villager. */
    private static final int PAUSE = 200;

    /** Ticks between two searches for a fire around the same bell. */
    private static final int SEARCH_PAUSE = 1_200;

    /** Ticks after which one that cannot get there gives up. */
    private static final int PATIENCE = 1_200;

    private static final float SPEED = 0.5f;

    /** So many fires they think about. The best one can be on a roof, where nobody gets to. */
    private static final int MOST_FIRES = 3;

    /** What everybody with the same bell knows. */
    private static final Map<GlobalPos, Fires> FIRES = new HashMap<>();

    /** Those who stand at a place or walk there, from all bells. One that has left the world has not said so. */
    private static final Map<GlobalPos, Villager> GUESTS = new HashMap<>();

    private record Fires(long searched, List<BlockPos> best) {}

    private final Villager villager;
    private final ClimateApi climate;
    private int pause;
    private int walked;

    private BlockPos fire = BlockPos.ZERO;
    private BlockPos place = BlockPos.ZERO;

    @Nullable
    private WalkTarget way;

    @Nullable
    private PositionTracker view;

    private VillagersByTheFire(Villager villager, ClimateApi climate) {
        this.villager = villager;
        this.climate = climate;
        pause = reducedTickDelay(villager.getRandom().nextInt(PAUSE)); // not all in the same tick
        setFlags(EnumSet.noneOf(Flag.class)); // the brain does the walking
    }

    /** Only those of the game. Other mods have villagers with a mind of their own. */
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Villager villager && villager.getType() == EntityType.VILLAGER) {
            villager.goalSelector.addGoal(0, new VillagersByTheFire(villager, ClimateApi.get()));
        }
    }

    static void onStop(ServerStoppedEvent event) {
        FIRES.clear();
        GUESTS.clear();
    }

    /** They push each other, and would run around in panic. */
    static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Villager villager
                && event.getSource().is(DamageTypes.CAMPFIRE)
                && villager.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof VillagersByTheFire)) {
            event.setCanceled(true);
        }
    }

    @Override
    public boolean canUse() {
        if (--pause > 0) {
            return false;
        }
        pause = reducedTickDelay(PAUSE);
        ServerLevel level = (ServerLevel) villager.level();
        if (!hasTime(level) || villager.isBaby()) {
            return false;
        }
        GlobalPos bell = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT).orElse(null);
        if (bell == null || bell.dimension() != level.dimension() || !isCold(level, bell.pos())) {
            return false;
        }
        return fires(level, bell).stream().anyMatch(each -> isFire(level, each) && findPlace(level, each));
    }

    /** The cheap questions first. Work, trade, sleep and every danger are more important. */
    private boolean hasTime(ServerLevel level) {
        long time = level.getDayTime() % 24_000;
        Brain<Villager> brain = villager.getBrain();
        return time >= EVENING
                && time < BED_TIME
                && WetterConfig.VILLAGERS.getAsBoolean()
                && !villager.isTrading()
                && !villager.isPassenger()
                && !brain.hasMemoryValue(MemoryModuleType.BREED_TARGET)
                && (brain.isActive(Activity.MEET) || brain.isActive(Activity.IDLE));
    }

    /** In a blizzard, everybody should rather be at home. */
    private boolean isCold(ServerLevel level, BlockPos bell) {
        PlannedEvent event = WeatherSchedules.INSTANCE.visibleEvent(level);
        return climate.hasSeasons(level) && climate.temperature(level, bell) <= 0 && (event == null || event.type() != WeatherEvent.BLIZZARD);
    }

    private List<BlockPos> fires(ServerLevel level, GlobalPos bell) {
        long now = level.getGameTime();
        FIRES.values().removeIf(old -> now - old.searched >= SEARCH_PAUSE);
        return FIRES.computeIfAbsent(bell, key -> new Fires(now, findFires(level, key.pos()))).best;
    }

    /** Those under the open sky first, and then the closest ones. */
    private List<BlockPos> findFires(ServerLevel level, BlockPos bell) {
        List<BlockPos> fires = new ArrayList<>();
        SectionPos from = SectionPos.of(bell.offset(-RANGE, -HEIGHT, -RANGE));
        SectionPos to = SectionPos.of(bell.offset(RANGE, HEIGHT, RANGE));
        SectionPos.betweenClosedStream(from.x(), from.y(), from.z(), to.x(), to.y(), to.z()).forEach(pos -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            int index = level.getSectionIndexFromSectionY(pos.y());
            if (chunk == null || index < 0 || index >= level.getSectionsCount()) {
                return;
            }
            LevelChunkSection section = chunk.getSection(index);
            if (section.hasOnlyAir() || !section.maybeHas(this::burns)) {
                return;
            }
            for (BlockPos each : BlockPos.betweenClosed(pos.origin(), pos.origin().offset(15, 15, 15))) {
                if (burns(chunk.getBlockState(each)) && each.closerThan(bell, RANGE)) {
                    fires.add(each.immutable());
                }
            }
        });
        fires.sort(Comparator.<BlockPos, Boolean>comparing(each -> climate.isSheltered(level, each))
                .thenComparing(each -> each.distSqr(bell)));
        return fires.stream().filter(each -> !places(level, each).isEmpty()).limit(MOST_FIRES).toList();
    }

    private boolean isFire(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && burns(level.getBlockState(pos));
    }

    /** Not lava, which nobody should be pushed into. */
    private boolean burns(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.LIT).orElse(false) && climate.isHeatSource(state);
    }

    /** Up to eight, two or three blocks away from the fire, and never two side by side. */
    private List<BlockPos> places(ServerLevel level, BlockPos fire) {
        List<BlockPos> places = new ArrayList<>();
        for (BlockPos pos : BlockPos.withinManhattan(fire, 4, 1, 4)) {
            int x = Math.abs(pos.getX() - fire.getX());
            int z = Math.abs(pos.getZ() - fire.getZ());
            if (Math.max(x, z) == 2 && (x + z) % 2 == 0 && places.size() < MOST_GUESTS && isGoodPlace(level, pos, fire)) {
                places.add(pos.immutable());
            }
        }
        return places;
    }

    /** With enough room, in front of a furnace, and not behind a wall. */
    private boolean isGoodPlace(ServerLevel level, BlockPos pos, BlockPos fire) {
        if (!level.isAreaLoaded(pos, 1)
                || WalkNodeEvaluator.getPathTypeStatic(villager, pos) != PathType.WALKABLE
                || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            return false;
        }
        BlockState state = level.getBlockState(fire);
        if (state.isCollisionShapeFullBlock(level, fire) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction front = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            BlockPos away = pos.subtract(fire);
            if (away.getX() * front.getStepX() + away.getZ() * front.getStepZ() <= 0) {
                return false;
            }
        }
        return CatsByTheFire.isOpen(level, pos, fire, BlockStateBase::isCollisionShapeFullBlock);
    }

    /** With a single search for a way to all free places at once. */
    private boolean findPlace(ServerLevel level, BlockPos fire) {
        Set<BlockPos> free = new HashSet<>(places(level, fire));
        GUESTS.values().removeIf(Villager::isRemoved);
        free.removeIf(pos -> GUESTS.containsKey(GlobalPos.of(level.dimension(), pos)));
        Path path = free.isEmpty() ? null : villager.getNavigation().createPath(free, 0);
        if (path == null || !path.canReach() || path.getNodeCount() > LONGEST_WAY) {
            return false;
        }
        this.fire = fire;
        place = path.getTarget();
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        ServerLevel level = (ServerLevel) villager.level();
        return walked < PATIENCE && hasTime(level) && isFire(level, fire) && isCold(level, fire);
    }

    @Override
    public void start() {
        walked = 0;
        way = new WalkTarget(place, SPEED, 0);
        view = new BlockPosTracker(fire);
        GUESTS.put(key(), villager);
    }

    private GlobalPos key() {
        return GlobalPos.of(villager.level().dimension(), place);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /** In every tick, or the brain would have other ideas. Once it is there, the brain forgets the way at once. */
    @Override
    public void tick() {
        Brain<Villager> brain = villager.getBrain();
        brain.setMemory(MemoryModuleType.WALK_TARGET, way);
        if (!villager.blockPosition().equals(place)) {
            walked++;
            return;
        }
        walked = 0;
        if (villager.getRandom().nextInt(120) == 0) {
            view = nextView();
        }
        brain.setMemory(MemoryModuleType.LOOK_TARGET, view);
    }

    /** Mostly into the fire, and sometimes at somebody else. */
    private PositionTracker nextView() {
        List<Villager> others = GUESTS.values().stream()
                .filter(guest -> guest != villager && guest.level() == villager.level() && guest.distanceToSqr(villager) < COMPANY * COMPANY)
                .toList();
        if (others.isEmpty() || villager.getRandom().nextInt(3) > 0) {
            return new BlockPosTracker(fire);
        }
        return new EntityTracker(others.get(villager.getRandom().nextInt(others.size())), true);
    }

    @Override
    public void stop() {
        GUESTS.remove(key(), villager);
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        // Otherwise, the game could later think that it has long been unable to reach its bed.
        villager.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }
}
