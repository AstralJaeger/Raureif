package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.api.HailDamageCropEvent;
import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import io.github.astraljaeger.raureif.wetter.domain.HailColumns;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * What hail does on the server. Each column of blocks near a player is hit once per storm, and there each crop under the
 * open sky loses a stage. Some ice is left on the ground. Never loads a chunk.
 */
final class HailStorm {
    static final HailStorm INSTANCE = new HailStorm(Snowfall.INSTANCE, 512);

    /** Blocks from a player to the middle of a chunk. The game gives crops their turns within the same distance. */
    static final int RANGE = 128;

    private static final int CHUNKS = RANGE / 16;

    /**
     * Only the plant itself changes. Neither its neighbours nor an observer or the other half of a plant notice it, so
     * nothing next to it can break or start.
     */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** The pitcher crop has an upper half from this age on. */
    private static final int TALL_PITCHER = 3;

    /** Ticks between two pieces of ice for each player. */
    static final int ICE_INTERVAL = 300;

    /** Blocks from the player in each direction, also up and down. */
    static final int ICE_RANGE = 16;

    /** Pieces of ice around a player, from which on there are no more. */
    static final int MOST_ICE = 16;

    private static final int ICE_ATTEMPTS = 4;

    private final Snowfall snowfall;
    private final int mostColumns;
    private final Map<ServerLevel, Storm> storms = new WeakHashMap<>();

    /** What has to be remembered in one dimension while hail falls. */
    private final class Storm {
        private final ChangeBudget budget = new ChangeBudget(mostColumns);
        private final LongSet chunks = new LongOpenHashSet();
        private long lastTime = -1;
    }

    /**
     * @param mostColumns columns per tick in a dimension. If more are due, chance leaves some out. 512 is enough for more
     *     than 20 players far apart from each other.
     */
    HailStorm(Snowfall snowfall, int mostColumns) {
        this.snowfall = snowfall;
        this.mostColumns = mostColumns;
    }

    /**
     * Must be called once per tick.
     *
     * @param hail the storm that is running, or null
     * @param time of the calendar. While it stands still, so does the storm.
     */
    void tick(ServerLevel level, @Nullable PlannedEvent hail, long time) {
        if (hail == null) {
            storms.remove(level);
            return;
        }
        Storm storm = storms.computeIfAbsent(level, key -> new Storm());
        if (time == storm.lastTime) {
            return;
        }
        storm.lastTime = time;
        storm.chunks.clear();
        boolean ice = level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
        // A copy, because a listener can move or remove a player.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isSpectator() || player.isRemoved() || player.level() != level) {
                continue;
            }
            hitAround(level, storm, player, hail, time);
            if (ice && player.level() == level && (time - hail.start() + player.getId() * 37L) % ICE_INTERVAL == 0) {
                leaveIce(level, player);
            }
        }
    }

    // Crops

    private void hitAround(ServerLevel level, Storm storm, ServerPlayer player, PlannedEvent hail, long time) {
        long elapsed = time - hail.start();
        long duration = hail.end() - hail.start();
        ChunkPos center = player.chunkPosition();
        for (int x = center.x - CHUNKS; x <= center.x + CHUNKS; x++) {
            for (int z = center.z - CHUNKS; z <= center.z + CHUNKS; z++) {
                double distanceX = SectionPos.sectionToBlockCoord(x, 8) - player.getX();
                double distanceZ = SectionPos.sectionToBlockCoord(z, 8) - player.getZ();
                if (distanceX * distanceX + distanceZ * distanceZ >= RANGE * RANGE) {
                    continue;
                }
                long seed = HailColumns.seed(hail.start(), x, z);
                int first = HailColumns.reached(seed, elapsed, duration);
                int end = HailColumns.reached(seed, elapsed + 1, duration);
                // Two players can be near the same chunk.
                if (first < end && storm.chunks.add(ChunkPos.asLong(x, z))) {
                    hit(level, storm, x, z, seed, first, end, time);
                }
            }
        }
    }

    private void hit(ServerLevel level, Storm storm, int x, int z, long seed, int first, int end, long time) {
        LevelChunk chunk = tickingChunk(level, x, z);
        for (int turn = first; chunk != null && turn < end; turn++) {
            if (storm.budget.take(time, 1, level.random.nextFloat())) {
                int column = HailColumns.column(seed, turn);
                hitColumn(level, chunk, column & 15, column >> 4);
            }
        }
    }

    /** Only where crops can grow too. */
    @Nullable
    private static LevelChunk tickingChunk(ServerLevel level, int x, int z) {
        return level.shouldTickBlocksAt(ChunkPos.asLong(x, z))
                ? level.getChunkSource().getChunkNow(x, z)
                : null;
    }

    /**
     * Everything above the highest block that keeps off rain is under the open sky, the same as for Kern. That block
     * itself is too.
     */
    void hitColumn(ServerLevel level, LevelChunk chunk, int x, int z) {
        int roof = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int highest = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(
                chunk.getPos().getBlockX(x), 0, chunk.getPos().getBlockZ(z));
        for (int y = Math.max(roof, level.getMinBuildHeight()); y <= highest; y++) {
            BlockState state = chunk.getBlockState(pos.setY(y));
            BlockState earlier = state.isAir() ? null : CropStages.earlier(state);
            if (earlier != null && snowfall.isRainy(level, pos)) {
                damage(level, pos.immutable(), state, earlier);
            }
        }
    }

    private static void damage(ServerLevel level, BlockPos pos, BlockState state, BlockState earlier) {
        HailDamageCropEvent event = NeoForge.EVENT_BUS.post(new HailDamageCropEvent(level, pos, state, earlier));
        // Another mod may have done something of its own.
        if (event.isCanceled() || level.getBlockState(pos) != state) {
            return;
        }
        level.setBlock(pos, earlier, FLAGS);
        if (state.is(Blocks.PITCHER_CROP)) {
            BlockPos above = pos.above();
            BlockState upper = level.getBlockState(above);
            if (upper.is(Blocks.PITCHER_CROP) && upper.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.UPPER) {
                level.setBlock(
                        above,
                        earlier.getValue(PitcherCropBlock.AGE) >= TALL_PITCHER
                                ? earlier.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER)
                                : Blocks.AIR.defaultBlockState(),
                        FLAGS);
            }
        }
    }

    // Ice

    /** At most one piece, lying still in the middle of a free block. */
    private void leaveIce(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.random;
        for (int attempt = 0; attempt < ICE_ATTEMPTS; attempt++) {
            int x = player.getBlockX() + random.nextInt(2 * ICE_RANGE + 1) - ICE_RANGE;
            int z = player.getBlockZ() + random.nextInt(2 * ICE_RANGE + 1) - ICE_RANGE;
            LevelChunk chunk =
                    tickingChunk(level, SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
            if (chunk == null) {
                continue;
            }
            BlockPos pos = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1, z);
            if (Math.abs(pos.getY() - player.getBlockY()) <= ICE_RANGE && takesIce(level, pos)) {
                AABB around = player.getBoundingBox().inflate(ICE_RANGE);
                int lying = level.getEntitiesOfClass(
                                ItemEntity.class, around, item -> item.getItem().is(Items.ICE))
                        .size();
                if (lying < MOST_ICE) {
                    ItemEntity ice = new ItemEntity(
                            level, x + 0.5, pos.getY(), z + 0.5, new ItemStack(Items.ICE), 0, 0, 0);
                    ice.setDefaultPickUpDelay();
                    level.addFreshEntity(ice);
                }
                return;
            }
        }
    }

    /**
     * Whether ice can lie here. Not in water, on leaves or fields, not on anything with a block entity, such as a
     * machine, a belt or a hopper. They would collect it.
     */
    boolean takesIce(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        return level.getBlockState(pos).isAir()
                && !ground.hasBlockEntity()
                && ground.isFaceSturdy(level, below, Direction.UP)
                && snowfall.isRainy(level, pos);
    }
}
