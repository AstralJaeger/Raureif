package io.github.astraljaeger.raureif.warte.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Remembers since when a station watches the sky. Everything else is worked out at each look. */
final class StationBlockEntity extends BlockEntity {
    private static final String WATCHING_SINCE = "watching_since";
    private static final String RANG_AT = "rang_at";
    private static final String RANG_FOR = "rang_for";

    /** For {@link #watchingSince}: there is a roof. */
    private static final long NEVER = -1;

    /** Ticks after the bell, when every villager with a bed has come out again. */
    private static final int ALL_CLEAR = 400;

    /** In game time, because no command moves that, and it costs nothing while the chunk is not loaded. */
    private long watchingSince = NEVER;

    /** When the signal went on, in game time, or {@link #NEVER} after the villagers have been freed. */
    private long rangAt = NEVER;

    /** The start of the danger for which the signal went on. Another one can have come while the chunk was not loaded. */
    private long rangFor = StationReading.NO_DANGER;

    StationBlockEntity(BlockPos pos, BlockState state) {
        super(WarteMod.STATION_ENTITY.get(), pos, state);
    }

    /** The game saves the next look with the chunk. There is none yet for a new station, or for one that a tool has put there. */
    @Override
    public void onLoad() {
        super.onLoad();
        Block block = getBlockState().getBlock();
        if (getLevel() instanceof ServerLevel level && !level.getBlockTicks().hasScheduledTick(worldPosition, block)) {
            level.scheduleTick(worldPosition, block, 1);
        }
    }

    /** Looks at the sky, and shows what it sees. */
    StationReading look(ServerLevel level) {
        long now = level.getGameTime();
        BlockState state = getBlockState();
        // In a world that was copied, the saved time can be later than now.
        long since = watchingSince == NEVER || watchingSince > now ? now : watchingSince;
        StationReading reading = StationReading.of(level, worldPosition, now - since, state.getValue(StationBlock.BAROMETER));
        switch (reading.status()) {
            case WATCHING -> watchSince(since);
            case ROOF -> watchSince(NEVER);
            case UNKNOWN, NO_WEATHER -> {} // nothing that a player has done wrong, so nothing is lost
        }
        Sign before = state.getValue(StationBlock.SIGN);
        Sign sign = reading.sign();
        if (before == Sign.DANGER && sign == Sign.DANGER && reading.danger() != rangFor) {
            // A bell only rings when the signal goes on. So it is off until the next look, or a repeater would not notice.
            sign = Sign.COMING;
        }
        if (before != sign) {
            level.setBlockAndUpdate(worldPosition, state.setValue(StationBlock.SIGN, sign));
            if (sign == Sign.DANGER) {
                rangAt = now;
                rangFor = reading.danger();
                setChanged();
            }
        }
        if (rangAt != NEVER && now - rangAt >= ALL_CLEAR) {
            rangAt = NEVER;
            setChanged();
            StuckVillagers.free(level, worldPosition);
        }
        return reading;
    }

    void watchSince(long gameTime) {
        if (watchingSince != gameTime) {
            watchingSince = gameTime;
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(WATCHING_SINCE, watchingSince);
        tag.putLong(RANG_AT, rangAt);
        tag.putLong(RANG_FOR, rangFor);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        watchingSince = tag.contains(WATCHING_SINCE) ? tag.getLong(WATCHING_SINCE) : NEVER;
        rangAt = tag.contains(RANG_AT) ? tag.getLong(RANG_AT) : NEVER;
        rangFor = tag.contains(RANG_FOR) ? tag.getLong(RANG_FOR) : StationReading.NO_DANGER;
    }
}
