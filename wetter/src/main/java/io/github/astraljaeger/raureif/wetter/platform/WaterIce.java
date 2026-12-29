package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.IceCover;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Lets water freeze and thaw by temperature, instead of the rule of the game. Public only because the mixins run inside
 * classes of the game. Only used on the server thread.
 *
 * <p>A stream freezes from its beginning, so that no running water ever meets ice that it would have to flow around. Its
 * level is remembered, so it comes back as it was, together with everything downstream. {@link FrozenWater} has the
 * positions.
 */
public final class WaterIce {
    /** Blocks that keep the water next to them liquid. */
    static final TagKey<Block> KEEPS_WATER_LIQUID = TagKey.create(Registries.BLOCK, id("keeps_water_liquid"));

    /** Biomes where water never freezes, such as most oceans. */
    static final TagKey<Biome> WATER_STAYS_LIQUID = TagKey.create(Registries.BIOME, id("water_stays_liquid"));

    /** Blocks between water or ice and a heat source, the same as for crops. */
    static final int HEAT_RADIUS = CropGrowth.HEAT_RADIUS;

    private static final int TICKS_PER_DAY = 24_000;

    /** As in vanilla. */
    private static final int BRIGHTEST_LIGHT = 9;

    /** Blocks around swimmers and boats that stay liquid. */
    private static final int ROOM_TO_SWIM = 4;

    /** Blocks from the middle of a creature to its side at most, as the game assumes when it searches for creatures. */
    private static final int WIDEST_CREATURE = 2;

    /** Blocks of water above a diver, up to which the way up stays open. */
    private static final int DEEPEST_DIVER = 32;

    /** Blocks that a dolphin jumps out of the water. */
    private static final int HIGHEST_JUMP = 4;

    /** Blocks that freeze or thaw together at most. More follow in the next turns. */
    private static final int MOST_AT_ONCE = 32;

    /** Limits for following water, so that a turn never takes long. */
    private static final int LONGEST_STREAM = 2_048;

    private static final int MOST_GAPS_SEARCHED = 1_024;

    private static final int CLOSE_WATER = 64;

    /** Blocks that water runs on flat ground, with one to spare. */
    private static final int FURTHEST_FLOW = 8;

    /** Water looks four blocks ahead for a way down. Further away, nothing can change its way. */
    private static final int WAY_AHEAD = 5;

    static final WaterIce INSTANCE =
            new WaterIce(ClimateApi.get(), Snowfall.INSTANCE, GroundMixinPlugin::isInPlace);

    private final ClimateApi climate;
    private final Snowfall snowfall;
    private final Predicate<Part> inPlace;

    /** Where something else has replaced ice of Wetter in this tick. */
    private final Set<GlobalPos> lost = new LinkedHashSet<>();

    /** @param inPlace whether the mixins for a part have found their place */
    WaterIce(ClimateApi climate, Snowfall snowfall, Predicate<Part> inPlace) {
        this.climate = climate;
        this.snowfall = snowfall;
        this.inPlace = inPlace;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(WetterMod.ID, name);
    }

    /** Called by the mixin when the game gives a random column its turn. */
    public static void onTurn(ServerLevel level, BlockPos column) {
        INSTANCE.turn(level, column.getX(), column.getZ(), level.random, SnowLayers.INSTANCE.budget(level));
    }

    /** Called by the mixin when the game is about to freeze water by its own rule. */
    public static boolean freezesItself(ServerLevel level, boolean vanilla) {
        return vanilla && !INSTANCE.isOn(level);
    }

    /** Whether Wetter freezes and thaws water here. Otherwise the game does it by its own rule. */
    boolean isOn(ServerLevel level) {
        return inPlace.test(Part.ICE) && inPlace.test(Part.POSITIONS) && snowfall.isByTemperature(level);
    }

    /**
     * One turn of a column. It can be called for any column and any number of times, also within one tick. It never loads
     * a chunk: where a neighbour that matters is not loaded, nothing changes.
     */
    void turn(ServerLevel level, int x, int z, RandomSource random, ChangeBudget budget) {
        if (!isOn(level)) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) {
            return;
        }
        BlockPos top = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
        if (level.isOutsideBuildHeight(top)) {
            return; // an empty column
        }
        BlockState state = chunk.getBlockState(top);
        if (state.is(Blocks.WATER)) {
            freeze(level, chunk, top, random, budget);
        } else if (FrozenWater.isIce(state)) {
            iceTurn(level, chunk, top, state, random, budget);
        }
        // Someone may have built a roof or a bridge above ice.
        BlockPos covered = FrozenWater.highest(chunk, x, z);
        if (covered != null && covered.getY() < top.getY() && FrozenWater.kind(chunk, covered) != FrozenWater.NONE) {
            iceTurn(level, chunk, covered, chunk.getBlockState(covered), random, budget);
        }
    }

    private void iceTurn(
            ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState ice, RandomSource random, ChangeBudget budget) {
        byte kind = FrozenWater.kind(chunk, pos);
        if (kind == FrozenWater.NONE && !ice.is(Blocks.ICE)) {
            return; // packed ice of the world or of a player
        }
        boolean flowing = kind != FrozenWater.NONE && kind != FrozenWater.STILL;
        float day = flowing
                ? climate.usualDayTemperature(level, pos, climate.calendarTime(level))
                : dayTemperature(level, pos);
        if (IceCover.thaws(day, flowing, random.nextFloat()) || isHeated(level, pos)) {
            if (kind == FrozenWater.NONE) {
                thawUnknown(level, chunk, pos, random, budget);
            } else {
                thaw(level, pos, random, budget);
            }
        } else if (flowing && hasLongFrost(level, pos)) {
            // The rest of a waterfall.
            BlockPos below = pos.below();
            while (FrozenWater.kind(chunk, below) != FrozenWater.NONE) {
                below = below.below();
            }
            if (chunk.getBlockState(below).is(Blocks.WATER) && !chunk.getFluidState(below).isSource()) {
                freezeStream(level, chunk, below, random, budget);
            }
        }
    }

    // Freezing

    private void freeze(ServerLevel level, LevelChunk chunk, BlockPos pos, RandomSource random, ChangeBudget budget) {
        FluidState water = chunk.getFluidState(pos);
        // The temperature first, because it ends most turns.
        if (!(water.isSource()
                ? IceCover.freezesStill(dayTemperature(level, pos))
                : hasLongFrost(level, pos))) {
            return;
        }
        // A lily pad or something else can float on it.
        if (!chunk.getBlockState(pos.above()).isAir()) {
            return;
        }
        if (!water.isSource()) {
            freezeStream(level, chunk, pos, random, budget);
            return;
        }
        // A blizzard closes a whole lake. Otherwise ice grows from the shore.
        byte kind = kindToFreeze(level, chunk, pos, !Blizzard.isRaging(climate, level, pos));
        if (kind != FrozenWater.NONE
                && mayFreeze(level, pos)
                && budget.take(level.getGameTime(), 1, random.nextFloat())) {
            FrozenWater.freeze(level, chunk, pos, kind);
        }
    }

    /**
     * What a source would be as ice, or {@link FrozenWater#NONE} if its surroundings keep it liquid for now.
     *
     * @param fromShore whether it only freezes next to land or ice
     */
    byte kindToFreeze(ServerLevel level, LevelChunk chunk, BlockPos pos, boolean fromShore) {
        FluidState below = chunk.getFluidState(pos.below());
        boolean feeds = isWater(below) && !below.isSource();
        boolean atEdge = false;
        boolean fillsSoon = chunk.getBlockState(pos.below()).isAir();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState next = look(level, pos.relative(side));
            if (next == null) {
                return FrozenWater.NONE;
            }
            fillsSoon |= next.isAir();
            atEdge |= !isWater(next.getFluidState());
            feeds |= isWater(next.getFluidState()) && !next.getFluidState().isSource();
        }
        if (feeds) {
            return hasLongFrost(level, pos) ? FrozenWater.SPRING : FrozenWater.NONE;
        }
        return fillsSoon || fromShore && !atEdge ? FrozenWater.NONE : FrozenWater.STILL;
    }

    /**
     * Freezes flowing water, and what falls below it.
     *
     * @return whether any of it has frozen
     */
    boolean freezeStream(
            ServerLevel level, LevelChunk chunk, BlockPos start, RandomSource random, ChangeBudget budget) {
        BlockPos pos = start;
        for (int i = 0; i < MOST_AT_ONCE; i++, pos = pos.below()) {
            BlockState state = chunk.getBlockState(pos);
            if (!state.is(Blocks.WATER)
                    || state.getFluidState().isSource()
                    || !isCutOff(level, pos, state.getFluidState())
                    || !mayFreeze(level, pos)
                    || !budget.take(level.getGameTime(), 1, random.nextFloat())) {
                return i > 0;
            }
            FrozenWater.freeze(level, chunk, pos, state.getValue(LiquidBlock.LEVEL).byteValue());
        }
        return true;
    }

    /**
     * What counts for still water and its ice. Without the warmth of a heatwave, which is too short to thaw a lake that is
     * frozen all year, and which chunks that are not loaded do not notice either.
     */
    float dayTemperature(ServerLevel level, BlockPos pos) {
        return climate.dayTemperature(level, pos) - Heatwave.heat(climate, level);
    }

    /** Whether it was -5 °C or colder by day for some days. The usual temperature, because events are too short. */
    boolean hasLongFrost(ServerLevel level, BlockPos pos) {
        long now = climate.calendarTime(level);
        for (int day = 0; day <= IceCover.DAYS_OF_FROST; day++) {
            if (!IceCover.isHardFrost(climate.usualDayTemperature(level, pos, now - (long) day * TICKS_PER_DAY))) {
                return false;
            }
        }
        return true;
    }

    /** Whether no light, block, creature or heat source keeps this water liquid. The slowest check comes last. */
    boolean mayFreeze(ServerLevel level, BlockPos pos) {
        return level.getBrightness(LightLayer.BLOCK, pos) <= BRIGHTEST_LIGHT
                && !level.getBiome(pos).is(WATER_STAYS_LIQUID)
                && !isKeptByBlock(level, pos)
                && !isKeptByBlockEntity(level, pos)
                && !isInUse(level, pos)
                && !isHeated(level, pos);
    }

    boolean isHeated(ServerLevel level, BlockPos pos) {
        return climate.hasHeatSourceNearby(level, pos, HEAT_RADIUS);
    }

    private static boolean isKeptByBlock(ServerLevel level, BlockPos pos) {
        for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            BlockState state = look(level, next);
            if (state == null || state.is(KEEPS_WATER_LIQUID)) {
                return true;
            }
        }
        return false;
    }

    /** At any height above, because pipes and hoses can hang down. */
    private static boolean isKeptByBlockEntity(ServerLevel level, BlockPos pos) {
        int distance = WetterConfig.ICE_DISTANCE.getAsInt();
        if (distance == 0) {
            return false;
        }
        for (int x = pos.getX() - distance >> 4; x <= pos.getX() + distance >> 4; x++) {
            for (int z = pos.getZ() - distance >> 4; z <= pos.getZ() + distance >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                // Before that, a chunk does not know all of its block entities.
                if (chunk == null || !chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)) {
                    return true;
                }
                for (BlockPos machine : chunk.getBlockEntities().keySet()) {
                    if (Math.abs(machine.getX() - pos.getX()) <= distance
                            && Math.abs(machine.getZ() - pos.getZ()) <= distance
                            && machine.getY() >= pos.getY() - distance) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Nothing gets stuck in the ice, and nobody who has to breathe is caught below it. Fish in water that is only one
     * block deep would have no room left.
     */
    private static boolean isInUse(ServerLevel level, BlockPos pos) {
        // The game gives a chunk its turns before it has loaded the creatures. Until then, there could be any.
        int reach = ROOM_TO_SWIM + WIDEST_CREATURE;
        for (int x = pos.getX() - reach >> 4; x <= pos.getX() + 1 + reach >> 4; x++) {
            for (int z = pos.getZ() - reach >> 4; z <= pos.getZ() + 1 + reach >> 4; z++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
                    return true;
                }
            }
        }
        AABB block = new AABB(pos);
        if (!level.getEntities((Entity) null, block, entity -> !entity.isSpectator()).isEmpty()) {
            return true;
        }
        int depth = 0;
        while (depth < DEEPEST_DIVER && isWater(level.getFluidState(pos.below(depth + 1)))) {
            depth++;
        }
        boolean shallow = depth == 0;
        AABB around = block.inflate(ROOM_TO_SWIM, 0, ROOM_TO_SWIM)
                .expandTowards(0, HIGHEST_JUMP, 0)
                .expandTowards(0, -2 * ROOM_TO_SWIM - depth, 0);
        return !level.getEntities(
                        (Entity) null,
                        around,
                        entity -> (entity.isInWater() || entity instanceof WaterAnimal)
                                && !entity.isSpectator()
                                && (entity instanceof Boat
                                        || entity instanceof LivingEntity living
                                                && (shallow || living.canDrownInFluidType(NeoForgeMod.WATER_TYPE.value()))))
                .isEmpty();
    }

    /**
     * Whether nothing flows into this water any more, so that ice here holds nothing back. Water that does flow in is
     * fine if it cannot go anywhere else, such as in a channel or from a spring in the rock.
     */
    static boolean isCutOff(ServerLevel level, BlockPos pos, FluidState water) {
        List<BlockPos> feeding = new ArrayList<>();
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) {
                continue;
            }
            BlockPos next = pos.relative(side);
            BlockState state = look(level, next);
            if (state == null) {
                return false;
            }
            if (feeds(state.getFluidState(), side, water)) {
                feeding.add(next);
            }
        }
        return feeding.isEmpty() || isClosed(level, feeding, pos);
    }

    static boolean feeds(FluidState from, Direction side, FluidState water) {
        return isWater(from)
                && (side == Direction.UP || from.isSource() || from.getAmount() > water.getAmount());
    }

    /** Whether water has filled everything that it can reach from here, except for one block. */
    private static boolean isClosed(ServerLevel level, List<BlockPos> start, BlockPos except) {
        Set<BlockPos> seen = new HashSet<>(start);
        seen.add(except);
        List<BlockPos> current = start;
        for (int step = 0; step < WAY_AHEAD && !current.isEmpty(); step++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos pos : current) {
                for (Direction side : Direction.values()) {
                    BlockPos beside = pos.relative(side);
                    if (side == Direction.UP || !seen.add(beside)) {
                        continue;
                    }
                    BlockState state = look(level, beside);
                    if (state == null || seen.size() > CLOSE_WATER) {
                        return false;
                    }
                    if (isWater(state.getFluidState())) {
                        next.add(beside);
                    } else if (!stopsWater(state)) {
                        return false;
                    }
                }
            }
            current = next;
        }
        return true;
    }

    // Thawing

    /** Ice that was there before Wetter, or that Wetter has lost sight of. Only where water cannot run away. */
    static void thawUnknown(
            ServerLevel level, LevelChunk chunk, BlockPos pos, RandomSource random, ChangeBudget budget) {
        if (!chunk.getBlockState(pos.above()).isAir() || !isSourceOfWater(chunk.getFluidState(pos.below()))) {
            return;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState next = look(level, pos.relative(side));
            if (next == null || !stopsWater(next) && !isSourceOfWater(next.getFluidState())) {
                return;
            }
        }
        if (budget.take(level.getGameTime(), 1, random.nextFloat())) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), SnowLayers.QUIETLY);
        }
    }

    /** Thaws a block together with everything that it feeds. Otherwise its water would have to flow around the ice. */
    private static void thaw(ServerLevel level, BlockPos start, RandomSource random, ChangeBudget budget) {
        List<BlockPos> stream = frozenBelow(level, List.of(start), true);
        if (stream == null) {
            return;
        }
        // The far end first, if it is too much for one turn. It stays as it is until the beginning follows.
        List<BlockPos> now = stream.subList(Math.max(0, stream.size() - MOST_AT_ONCE), stream.size());
        if (budget.take(level.getGameTime(), now.size(), random.nextFloat())) {
            thaw(level, now);
        }
    }

    /**
     * Thaws a block and everything that it feeds at once.
     *
     * @return whether it was possible. If not, a chunk is not loaded, or something stands on the ice.
     */
    static boolean thawAll(ServerLevel level, BlockPos start) {
        List<BlockPos> stream = frozenBelow(level, List.of(start), true);
        if (stream == null) {
            return false;
        }
        thaw(level, stream);
        return true;
    }

    private static void thaw(ServerLevel level, List<BlockPos> stream) {
        for (BlockPos pos : stream) {
            LevelChunk chunk = level.getChunkAt(pos); // loaded, because frozenBelow has looked at it
            byte kind = FrozenWater.kind(chunk, pos);
            int water = FrozenWater.isSource(kind) ? 0 : kind;
            FrozenWater.thaw(
                    level, chunk, pos, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, water));
        }
        Set<BlockPos> running = running(level, stream);
        for (BlockPos pos : stream) {
            if (!running.contains(pos)) {
                // Without a beginning, it would disappear again at once.
                level.getFluidTicks().clearArea(new BoundingBox(pos));
            }
        }
        // Parts that have dried up in winter fill again.
        for (BlockPos pos : running) {
            level.scheduleTick(pos, level.getFluidState(pos).getType(), 5);
        }
    }

    /**
     * Called when something else has replaced ice of Wetter: a player who breaks it, or a light that melts it. If water can
     * run there now, the stream below must thaw before the water moves, which takes a few ticks.
     */
    void onIceLost(ServerLevel level, BlockPos pos) {
        lost.add(GlobalPos.of(level.dimension(), pos.immutable()));
    }

    void onServerTick(ServerTickEvent.Post event) {
        if (lost.isEmpty()) {
            return;
        }
        // One search for all, because an explosion can take many at once.
        Map<ServerLevel, List<BlockPos>> starts = new HashMap<>();
        for (GlobalPos place : lost) {
            ServerLevel level = event.getServer().getLevel(place.dimension());
            if (level != null && isOn(level) && isWaterAbout(level, place.pos())) {
                starts.computeIfAbsent(level, key -> new ArrayList<>()).add(place.pos());
            }
        }
        lost.clear();
        // Without a limit for changes, because it cannot wait. It only happens where someone changes a stream.
        starts.forEach((level, places) -> thaw(level, frozenBelow(level, places, false)));
    }

    /** Whether there is water in a place, or next to it so that it will run there. */
    private static boolean isWaterAbout(ServerLevel level, BlockPos pos) {
        BlockState state = look(level, pos);
        if (state == null || stopsWater(state)) {
            return false;
        }
        for (Direction side : Direction.values()) {
            BlockState next = side == Direction.DOWN ? state : look(level, pos.relative(side));
            if (next != null && isWater(next.getFluidState())) {
                return true;
            }
        }
        return false;
    }

    /**
     * All ice that water from these blocks would meet, the blocks themselves first. Also behind a gap, where someone has taken a
     * block out of the frozen stream. The search through gaps is limited, so it can miss ice behind a gap that is far down a
     * very long stream. Water can then run around that ice until it thaws in its own turn.
     *
     * @param careful gives up with null if a chunk is not loaded, something stands on the ice, or there is too much of it.
     *     The ice further down then thaws first, in its own turns. Otherwise that part stays.
     */
    @Nullable
    private static List<BlockPos> frozenBelow(ServerLevel level, List<BlockPos> starts, boolean careful) {
        List<BlockPos> found = new ArrayList<>();
        // With the number of empty blocks to the side since the last water or ice.
        Map<BlockPos, Integer> seen = new HashMap<>();
        // All ice first, so that the search through gaps cannot use up its share.
        Queue<BlockPos> ice = new ArrayDeque<>();
        Queue<BlockPos> gaps = new ArrayDeque<>();
        for (BlockPos start : starts) {
            seen.put(start, 0);
            ice.add(start);
        }
        for (int searched = 0; !ice.isEmpty() || !gaps.isEmpty() && searched < MOST_GAPS_SEARCHED; ) {
            searched += ice.isEmpty() ? 1 : 0;
            BlockPos pos = ice.isEmpty() ? gaps.remove() : ice.remove();
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            byte kind = chunk == null ? FrozenWater.NONE : FrozenWater.kind(chunk, pos);
            boolean isIce = kind != FrozenWater.NONE;
            if (chunk == null
                    || isIce
                            && (found.size() >= LONGEST_STREAM
                                    || !isFreeAbove(level, pos.above(), chunk.getBlockState(pos.above())))) {
                if (careful) {
                    return null;
                }
                continue;
            }
            if (isIce) {
                found.add(pos);
                if (kind == FrozenWater.STILL) {
                    continue;
                }
            }
            // Water that can fall does not run to the side.
            boolean falls = canRunThrough(chunk.getBlockState(pos.below()));
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (side == Direction.UP || seen.containsKey(next)) {
                    continue;
                }
                LevelChunk nextChunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
                if (nextChunk == null) {
                    if (careful) {
                        return null;
                    }
                    continue;
                }
                byte other = FrozenWater.kind(nextChunk, next);
                if (other != FrozenWater.NONE) {
                    if (!FrozenWater.isSource(other)
                            && (!isIce || side == Direction.DOWN || amount(other) < amount(kind))) {
                        seen.put(next, 0);
                        ice.add(next);
                    }
                    continue;
                }
                BlockState state = nextChunk.getBlockState(next);
                if (!canRunThrough(state)) {
                    continue;
                }
                // It starts again with its full range where it lands, and water that is there already has its own.
                if (side == Direction.DOWN || isWater(state.getFluidState())) {
                    seen.put(next, 0);
                    gaps.add(next);
                } else if (!falls && seen.get(pos) < FURTHEST_FLOW) {
                    seen.put(next, seen.get(pos) + 1);
                    gaps.add(next);
                }
            }
        }
        return found;
    }

    /** Empty, or flowing water, or something that water washes away. */
    private static boolean canRunThrough(BlockState state) {
        return !stopsWater(state) && !isSourceOfWater(state.getFluidState());
    }

    /** What stands on the ice would fall or float: a rail, a carpet or a torch, but not a full block. */
    private static boolean isFreeAbove(ServerLevel level, BlockPos pos, BlockState above) {
        return above.isAir()
                || above.is(Blocks.WATER)
                || FrozenWater.isIce(above)
                || above.isCollisionShapeFullBlock(level, pos) && !(above.getBlock() instanceof Fallable);
    }

    /** Of these blocks and everything downstream, the water that has a beginning. */
    private static Set<BlockPos> running(ServerLevel level, Collection<BlockPos> thawed) {
        Set<BlockPos> own = new HashSet<>(thawed);
        Set<BlockPos> running = new LinkedHashSet<>();
        Queue<BlockPos> open = new ArrayDeque<>();
        for (BlockPos pos : thawed) {
            if (hasBeginning(level, pos, own) && running.add(pos)) {
                open.add(pos);
            }
        }
        while (!open.isEmpty() && running.size() < LONGEST_STREAM) {
            BlockPos pos = open.remove();
            FluidState water = level.getFluidState(pos);
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                BlockState state = side == Direction.UP ? null : look(level, next);
                if (state != null
                        && isWater(state.getFluidState())
                        && !state.getFluidState().isSource()
                        && (side == Direction.DOWN
                                || state.getFluidState().getAmount() < water.getAmount()
                                || water.isSource())
                        && running.add(next)) {
                    open.add(next);
                }
            }
        }
        return running;
    }

    private static boolean hasBeginning(ServerLevel level, BlockPos pos, Set<BlockPos> own) {
        FluidState water = level.getFluidState(pos);
        if (water.isSource()) {
            return true;
        }
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            BlockState state = side == Direction.DOWN || own.contains(next) ? null : look(level, next);
            if (state != null && feeds(state.getFluidState(), side, water)) {
                return true;
            }
        }
        return false;
    }

    /** From 1 to 8, as in the game. */
    private static int amount(byte kind) {
        return FrozenWater.isSource(kind) || kind >= 8 ? 8 : 8 - kind;
    }

    private static boolean isWater(FluidState fluid) {
        return fluid.is(FluidTags.WATER);
    }

    /** As the game itself decides it, apart from doors, signs and ladders. */
    @SuppressWarnings("deprecation")
    static boolean stopsWater(BlockState state) {
        return state.blocksMotion();
    }

    static boolean isSourceOfWater(FluidState fluid) {
        return isWater(fluid) && fluid.isSource();
    }

    /** Null if the chunk is not loaded. */
    @Nullable
    static BlockState look(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }
}
