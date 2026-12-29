package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.Absence;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.IceCover;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/**
 * Brings snow and ice of one chunk up to date, as if the game had given it its turns all the time. Everything goes
 * through the checks of {@link SnowLayers} and {@link WaterIce}, so what is protected there is protected here.
 */
final class ChunkCatchUp {
    /** Unlike a turn, this is not limited by the number of blocks, but by time. */
    private static final ChangeBudget NO_LIMIT = new ChangeBudget(Integer.MAX_VALUE);

    private static final int COLUMNS = 256;

    /** Following a frozen stream is slow. If it cannot thaw yet, there is no use in trying each of its blocks. */
    private static final int MOST_FAILED_STREAMS = 4;

    /** Blocks to look at on the way to the beginning of a stream. */
    private static final int MOST_UPSTREAM = 256;

    /** Ticks near a player. Then nobody has been there long enough to build something. */
    private static final int UNTOUCHED = 1_200;

    /** Structures of these steps are below the ground, where they cannot have surface ice. */
    private static final Set<GenerationStep.Decoration> UNDERGROUND = Set.of(
            GenerationStep.Decoration.UNDERGROUND_STRUCTURES, GenerationStep.Decoration.UNDERGROUND_DECORATION);

    private final ClimateApi climate;
    private final SnowLayers snowLayers;
    private final WaterIce waterIce;

    /** What has changed. */
    record Result(boolean snow, boolean ice) {}

    /**
     * What a chunk still knows while its neighbours are brought up to date too. Lakes and streams go on across the border
     * then, without getting the same turns twice.
     */
    static final class Rest {
        /** Water that may still freeze, by column. */
        private final Water[] liquid = new Water[COLUMNS];

        /** Where water has frozen just now: how many turns were left then, plus 1. By column. */
        private final byte[] turnsLeft = new byte[COLUMNS];

        /** Ice of streams that should have thawed. */
        private List<BlockPos> blocked = List.of();

        /** Whether it makes no difference, neither for this chunk nor for its neighbours. */
        private boolean isEmpty() {
            if (hasWater() || !blocked.isEmpty()) {
                return false;
            }
            for (byte turns : turnsLeft) {
                if (turns != 0) {
                    return false;
                }
            }
            return true;
        }

        private boolean hasWater() {
            for (Water water : liquid) {
                if (water != null) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * @param turns that it has had in the frost
     * @param all whether it freezes wherever it is, and not only next to land or ice
     */
    private record Water(BlockPos pos, int turns, boolean all) {}

    ChunkCatchUp(ClimateApi climate, SnowLayers snowLayers, WaterIce waterIce) {
        this.climate = climate;
        this.snowLayers = snowLayers;
        this.waterIce = waterIce;
    }

    /**
     * All chunks around it must be loaded.
     *
     * @param history prepared for now
     */
    Result run(ServerLevel level, LevelChunk chunk, GroundTime time, ClimateHistory history, RandomSource random) {
        long start = history.start(time.ground);
        boolean passed = history.hasTurns() && start < history.end();
        boolean snow = passed && snowLayers.isOn(level) && snow(level, chunk, history, start, random);
        boolean ice = false;
        if (waterIce.isOn(level)) {
            if (time.generated) {
                adoptIce(level, chunk);
                time.generated = false;
                chunk.setUnsaved(true);
            }
            if (passed) {
                Rest rest = new Rest();
                long streams = history.start(time.streams);
                ice = thaw(level, chunk, rest, history, start, streams, random);
                BitSet water = findWater(level, chunk, rest, history, start, streams, random);
                ice |= freeze(level, chunk, rest, water, random);
                time.keep(rest.isEmpty() ? null : rest, isStreamLeft(level, chunk, rest, history));
            }
        }
        time.reach(history.end());
        return new Result(snow, ice);
    }

    /**
     * Goes on with streams and lakes after a neighbour has changed. Only does what was left before.
     *
     * @return whether anything has changed
     */
    boolean goOn(ServerLevel level, LevelChunk chunk, GroundTime time, ClimateHistory history, RandomSource random) {
        if (!waterIce.isOn(level) || !history.hasTurns()) {
            return false;
        }
        Rest rest = time.rest;
        boolean changed = false;
        BitSet water = new BitSet(COLUMNS);
        if (rest != null) {
            // The beginning of the stream comes first.
            for (BlockPos pos : rest.blocked.subList(0, Math.min(MOST_FAILED_STREAMS, rest.blocked.size()))) {
                changed |= FrozenWater.kind(chunk, pos) != FrozenWater.NONE && WaterIce.thawAll(level, pos);
            }
            rest.blocked = rest.blocked.stream()
                    .filter(pos -> FrozenWater.kind(chunk, pos) != FrozenWater.NONE)
                    .toList();
        } else if (time.streamsWait) {
            // The neighbour has come much later, or the server was stopped in between.
            rest = new Rest();
            long streams = history.start(time.streams);
            changed = thaw(level, chunk, rest, history, history.end(), streams, random);
            water = findWater(level, chunk, rest, history, history.end(), streams, random);
        } else {
            return false;
        }
        changed |= freeze(level, chunk, rest, water, random);
        // Not the time of the ground, because snow was not looked at.
        time.keep(rest.isEmpty() ? null : rest, isStreamLeft(level, chunk, rest, history));
        return changed;
    }

    // Snow

    private boolean snow(
            ServerLevel level, LevelChunk chunk, ClimateHistory history, long start, RandomSource random) {
        boolean falls = level.getGameRules().getInt(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT) > 0;
        ClimateHistory.Snow open = history.snow(start, falls);
        ClimateHistory.Snow covered = history.snow(start, false);
        Surface surface = Surface.of(level, chunk, history);
        // In summer, this ends the work for most chunks.
        boolean bare = !falls || surface.isBare(open);
        boolean changed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < COLUMNS; i++) {
            int x = chunk.getPos().getBlockX(i & 15);
            int z = chunk.getPos().getBlockZ(i >> 4);
            // The same two places as in a turn.
            int top = surface.tops[i];
            changed |= snow(level, chunk, pos.set(x, top + 1, z), history, open, surface, !bare, random);
            if (chunk.getBlockState(pos.set(x, top, z)).is(BlockTags.LEAVES)) {
                int ground = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                changed |= snow(level, chunk, pos.set(x, ground + 1, z), history, covered, surface, false, random);
            }
        }
        return changed;
    }

    /** @param canGrow false if there will be no snow where there is none now */
    private boolean snow(
            ServerLevel level,
            LevelChunk chunk,
            BlockPos.MutableBlockPos pos,
            ClimateHistory history,
            ClimateHistory.Snow odds,
            Surface surface,
            boolean canGrow,
            RandomSource random) {
        BlockState before = chunk.getBlockState(pos);
        boolean snow = before.is(Blocks.SNOW);
        if (!snow && !canGrow
                || level.isOutsideBuildHeight(pos)
                || !surface.biome(level, pos).hasPrecipitation()) {
            return false;
        }
        int layers = snow ? before.getValue(SnowLayerBlock.LAYERS) : 0;
        int next = odds.at(surface.offset(level, pos, history), random.nextFloat())
                .draw(layers, random.nextFloat());
        return next != layers && snowLayers.change(level, chunk, pos.immutable(), before, next, random, NO_LIMIT);
    }

    /** The tops of all columns, and their biome if it is the same for all. Asking for it 256 times would be slow. */
    private static final class Surface {
        private final int[] tops = new int[COLUMNS];

        /** Null if there are several near the surface. */
        @Nullable
        private Biome biome;

        /** By height, if there is only one biome. The usual temperature depends on nothing else. */
        private final Int2FloatMap offsets = new Int2FloatOpenHashMap();

        private float coldest;

        static Surface of(ServerLevel level, LevelChunk chunk, ClimateHistory history) {
            Surface surface = new Surface();
            int lowest = Integer.MAX_VALUE;
            int highest = Integer.MIN_VALUE;
            for (int i = 0; i < COLUMNS; i++) {
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, i & 15, i >> 4);
                surface.tops[i] = top;
                lowest = Math.min(lowest, Math.min(top, chunk.getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, i & 15, i >> 4)));
                highest = Math.max(highest, top);
            }
            surface.biome = onlyBiome(level, chunk.getPos(), lowest, highest + 1);
            if (surface.biome != null) {
                surface.coldest = surface.offset(
                        level, chunk.getPos().getMiddleBlockPosition(highest + 1), history);
            }
            return surface;
        }

        /** The game takes the biome of a place from the stored ones up to four blocks around it. */
        @Nullable
        private static Biome onlyBiome(ServerLevel level, ChunkPos pos, int lowest, int highest) {
            Biome only = null;
            for (int x = QuartPos.fromBlock(pos.getMinBlockX() - 2); x <= QuartPos.fromBlock(pos.getMaxBlockX() + 2); x++) {
                for (int z = QuartPos.fromBlock(pos.getMinBlockZ() - 2);
                        z <= QuartPos.fromBlock(pos.getMaxBlockZ() + 2);
                        z++) {
                    for (int y = QuartPos.fromBlock(lowest - 2); y <= QuartPos.fromBlock(highest + 2); y++) {
                        Biome biome = level.getNoiseBiome(x, y, z).value();
                        if (only != null && only != biome) {
                            return null;
                        }
                        only = biome;
                    }
                }
            }
            return only;
        }

        Biome biome(ServerLevel level, BlockPos pos) {
            return biome != null ? biome : level.getBiome(pos).value();
        }

        float offset(ServerLevel level, BlockPos pos, ClimateHistory history) {
            if (biome == null) {
                return history.offset(level, pos);
            }
            return offsets.computeIfAbsent(pos.getY(), y -> history.offset(level, pos));
        }

        /** Whether no snow can lie anywhere now. It is never colder than at the highest place. */
        boolean isBare(ClimateHistory.Snow odds) {
            return biome != null && (!biome.hasPrecipitation() || odds.staysBare(coldest));
        }
    }

    // Ice

    /** Whether there is water that may freeze now. */
    boolean isWaterFreezing(ServerLevel level, LevelChunk chunk) {
        if (!waterIce.isOn(level)) {
            return false;
        }
        for (int i = 0; i < COLUMNS; i++) {
            int x = chunk.getPos().getBlockX(i & 15);
            int z = chunk.getPos().getBlockZ(i >> 4);
            BlockPos top = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            // Flowing water only freezes where still water would freeze too.
            if (!level.isOutsideBuildHeight(top)
                    && chunk.getBlockState(top).is(Blocks.WATER)
                    && IceCover.freezesStill(waterIce.dayTemperature(level, top))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The world generator freezes the surface of water. Without an entry, it would stay for ever where the water is
     * shallow. If there is any doubt whether it has made this ice from water, it is left alone.
     */
    private static void adoptIce(ServerLevel level, LevelChunk chunk) {
        if (chunk.getInhabitedTime() > UNTOUCHED || mayHaveBuildings(chunk)) {
            return;
        }
        for (int i = 0; i < COLUMNS; i++) {
            int x = chunk.getPos().getBlockX(i & 15);
            int z = chunk.getPos().getBlockZ(i >> 4);
            BlockPos pos = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            if (level.isOutsideBuildHeight(pos)
                    || !chunk.getBlockState(pos).is(Blocks.ICE)
                    || !level.getBiome(pos).value().coldEnoughToSnow(pos)
                    || chunk.getBlockState(pos.below()).is(BlockTags.ICE)
                    || !holdsWater(level, pos.below())) {
                continue;
            }
            boolean closed = true;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                closed &= holdsWater(level, pos.relative(side));
            }
            if (closed) {
                FrozenWater.adopt(chunk, pos);
            }
        }
    }

    private static boolean holdsWater(ServerLevel level, BlockPos pos) {
        BlockState state = WaterIce.look(level, pos);
        return state != null && (WaterIce.stopsWater(state) || WaterIce.isSourceOfWater(state.getFluidState()));
    }

    /** Whether a structure on the surface, such as an igloo, may reach into the chunk. */
    private static boolean mayHaveBuildings(LevelChunk chunk) {
        for (Structure structure : chunk.getAllReferences().keySet()) {
            if (!UNDERGROUND.contains(structure.step())) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param start for still water
     * @param streams the same for streams, which can be earlier
     */
    private boolean thaw(
            ServerLevel level,
            LevelChunk chunk,
            Rest rest,
            ClimateHistory history,
            long start,
            long streams,
            RandomSource random) {
        // With the beginning of a stream first, because all of it thaws together.
        List<BlockPos> ice = new ArrayList<>(FrozenWater.positions(chunk));
        for (int i = 0; i < COLUMNS; i++) {
            BlockPos top = top(chunk, i);
            if (!level.isOutsideBuildHeight(top)
                    && chunk.getBlockState(top).is(Blocks.ICE)
                    && FrozenWater.kind(chunk, top) == FrozenWater.NONE) {
                ice.add(top);
            }
        }
        List<BlockPos> blocked = new ArrayList<>();
        boolean changed = false;
        int failed = 0;
        for (BlockPos pos : ice) {
            if (!FrozenWater.isIce(chunk.getBlockState(pos))) {
                continue; // thawed with the beginning of its stream
            }
            byte kind = FrozenWater.kind(chunk, pos);
            boolean flowing = kind != FrozenWater.NONE && kind != FrozenWater.STILL;
            long since = flowing ? streams : start;
            double anyTurn = 1 - Math.exp(-history.turns(history.end() - since));
            if (random.nextFloat() >= history.thawed(since, history.offset(level, pos), flowing)
                    && (random.nextFloat() >= anyTurn || !waterIce.isHeated(level, pos))) {
                continue;
            }
            if (kind == FrozenWater.NONE) {
                WaterIce.thawUnknown(level, chunk, pos, random, NO_LIMIT);
                changed |= chunk.getBlockState(pos).is(Blocks.WATER);
            } else if (failed < MOST_FAILED_STREAMS && WaterIce.thawAll(level, pos)) {
                changed = true;
            } else if (flowing) {
                failed++;
                blocked.add(pos);
            }
            // Still ice only stays if something stands on it. Then it thaws in its usual turns afterwards.
        }
        rest.blocked = blocked;
        return changed;
    }

    /** @return the columns with water that may have frozen */
    private BitSet findWater(
            ServerLevel level,
            LevelChunk chunk,
            Rest rest,
            ClimateHistory history,
            long start,
            long streams,
            RandomSource random) {
        BitSet found = new BitSet(COLUMNS);
        for (int i = 0; i < COLUMNS; i++) {
            BlockPos top = top(chunk, i);
            if (level.isOutsideBuildHeight(top) || !chunk.getBlockState(top).is(Blocks.WATER)) {
                continue;
            }
            boolean flowing = !chunk.getFluidState(top).isSource();
            double turns = history.turnsInFrost(flowing ? streams : start, history.offset(level, top), flowing);
            int whole = (int) (turns + random.nextFloat());
            if (whole > 0
                    && chunk.getBlockState(top.above()).isAir()
                    && (flowing
                            ? waterIce.hasLongFrost(level, top)
                            : IceCover.freezesStill(waterIce.dayTemperature(level, top)))) {
                rest.liquid[i] = new Water(top, whole, turns >= Absence.TURNS_FOR_ALL);
                found.set(i);
            }
        }
        return found;
    }

    private static BlockPos top(LevelChunk chunk, int column) {
        int x = chunk.getPos().getBlockX(column & 15);
        int z = chunk.getPos().getBlockZ(column >> 4);
        return new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
    }

    /**
     * Freezes in rounds, one for each turn, so ice grows from the shore and streams from their beginning.
     *
     * @param first columns to look at in the first round
     */
    private boolean freeze(ServerLevel level, LevelChunk chunk, Rest rest, BitSet first, RandomSource random) {
        if (!rest.hasWater()) {
            return false;
        }
        BitSet[] rounds = new BitSet[Absence.MOST_TURNS + 1];
        Arrays.setAll(rounds, round -> new BitSet(COLUMNS));
        rounds[0].or(first);
        for (int i = 0; i < COLUMNS; i++) {
            if (rest.liquid[i] != null) {
                followNeighbours(level, chunk, i, rest.liquid[i], rounds);
            }
        }
        boolean changed = false;
        for (int round = 0; round < Absence.MOST_TURNS; round++) {
            // First decide for all, so that ice does not run through the chunk in a single round.
            List<Water> freezing = new ArrayList<>();
            List<Byte> kinds = new ArrayList<>();
            BitSet now = rounds[round];
            for (int column = now.nextSetBit(0); column >= 0; column = now.nextSetBit(column + 1)) {
                Water each = rest.liquid[column];
                byte kind = each == null || round >= each.turns() ? FrozenWater.NONE : kindToFreeze(level, chunk, each);
                if (kind != FrozenWater.NONE) {
                    rest.liquid[column] = null;
                    if (waterIce.mayFreeze(level, each.pos())) {
                        freezing.add(each);
                        kinds.add(kind);
                    }
                }
            }
            for (int i = 0; i < freezing.size(); i++) {
                BlockPos pos = freezing.get(i).pos();
                if (FrozenWater.isSource(kinds.get(i))) {
                    FrozenWater.freeze(level, chunk, pos, kinds.get(i));
                } else if (!waterIce.freezeStream(level, chunk, pos, random, NO_LIMIT)) {
                    continue;
                }
                changed = true;
                int column = column(pos);
                rest.turnsLeft[column] = (byte) (freezing.get(i).turns() - round);
                BitSet next = rounds[round + 1];
                mark(next, (column & 15) > 0, column - 1);
                mark(next, (column & 15) < 15, column + 1);
                mark(next, column >= 16, column - 16);
                mark(next, column < COLUMNS - 16, column + 16);
            }
        }
        return changed;
    }

    private static void mark(BitSet next, boolean inChunk, int column) {
        if (inChunk) {
            next.set(column);
        }
    }

    private static int column(BlockPos pos) {
        return (pos.getX() & 15) + (pos.getZ() & 15) * 16;
    }

    /**
     * Ice that has just grown in a neighbour has needed some turns to get there. So it only goes on here with what was
     * left then, and not from the beginning.
     */
    private static void followNeighbours(ServerLevel level, LevelChunk chunk, int column, Water water, BitSet[] rounds) {
        boolean flowing = !chunk.getFluidState(water.pos()).isSource();
        if (water.all() && !flowing) {
            return; // does not need any ice beside it
        }
        int most = 0;
        boolean atShore = false;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = water.pos().relative(side);
            int left = turnsLeft(level, chunk, next);
            most = Math.max(most, left);
            BlockState state = left > 0 ? null : WaterIce.look(level, next);
            atShore |= state != null && !state.is(Blocks.WATER);
        }
        if (most > 0) {
            if (flowing || !atShore) {
                rounds[0].clear(column);
            }
            // One less, because the number of turns left is stored plus 1.
            rounds[Math.clamp(water.turns() - (most - 1), 0, Absence.MOST_TURNS)].set(column);
        }
    }

    /** From {@link Rest#turnsLeft}, if the place is in a neighbour. */
    private static int turnsLeft(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        ChunkPos other = new ChunkPos(pos);
        LevelChunk neighbour =
                other.equals(chunk.getPos()) ? null : level.getChunkSource().getChunkNow(other.x, other.z);
        GroundTime time = neighbour == null ? null : neighbour.getExistingDataOrNull(GroundTime.TYPE);
        return time == null || time.rest == null ? 0 : time.rest.turnsLeft[column(pos)];
    }

    /** What the water becomes, or {@link FrozenWater#NONE} if something beside it keeps it liquid for now. */
    private byte kindToFreeze(ServerLevel level, LevelChunk chunk, Water water) {
        BlockState state = chunk.getBlockState(water.pos());
        if (!state.is(Blocks.WATER)) {
            return FrozenWater.NONE;
        }
        if (state.getFluidState().isSource()) {
            return waterIce.kindToFreeze(level, chunk, water.pos(), !water.all());
        }
        return WaterIce.isCutOff(level, water.pos(), state.getFluidState())
                ? state.getValue(LiquidBlock.LEVEL).byteValue()
                : FrozenWater.NONE;
    }

    /**
     * Whether a stream could not freeze or thaw because of something that can still change. Not if it has only had too few
     * turns, or it would get them again. A lake is no reason to wait either.
     */
    private static boolean isStreamLeft(ServerLevel level, LevelChunk chunk, Rest rest, ClimateHistory history) {
        if (!rest.blocked.isEmpty()) {
            return true;
        }
        for (Water water : rest.liquid) {
            if (water == null || !chunk.getBlockState(water.pos()).is(Blocks.WATER)) {
                continue;
            }
            FluidState fluid = chunk.getFluidState(water.pos());
            if (fluid.isSource()) {
                continue;
            }
            int x = water.pos().getX() & 15;
            int z = water.pos().getZ() & 15;
            if ((x == 0 || x == 15 || z == 0 || z == 15) && isFedByOldChunk(level, chunk, water.pos(), history)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether this water comes from a chunk that is not up to date yet, maybe through others that are. It looks at the
     * water and not at whether those wait, or two chunks could wait for each other for ever.
     */
    private static boolean isFedByOldChunk(
            ServerLevel level, LevelChunk chunk, BlockPos start, ClimateHistory history) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> next = new ArrayDeque<>();
        seen.add(start);
        next.add(start);
        while (!next.isEmpty() && seen.size() <= MOST_UPSTREAM) {
            BlockPos pos = next.poll();
            FluidState water = level.getFluidState(pos);
            for (Direction side : Direction.values()) {
                if (side == Direction.DOWN) {
                    continue;
                }
                BlockPos beside = pos.relative(side);
                LevelChunk other = level.getChunkSource().getChunkNow(beside.getX() >> 4, beside.getZ() >> 4);
                if (other == null) {
                    return true;
                }
                FluidState from = other.getFluidState(beside);
                if (!WaterIce.feeds(from, side, water) || !seen.add(beside)) {
                    continue;
                }
                if (other != chunk && !history.isDone(other.getExistingDataOrNull(GroundTime.TYPE))) {
                    return true;
                }
                if (!from.isSource()) {
                    next.add(beside);
                }
            }
        }
        return false;
    }
}
