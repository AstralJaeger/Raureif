package io.github.astraljaeger.raureif.zeit.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right before a block turns mossy or cracks, by itself or by the command of an operator. Server only.
 * If it is cancelled, the block stays as it is for now, and Zeit tries again after an hour or more. To protect a place for ever,
 * {@link AgingApi#registerProtection} is better, because players also see it in the command and the preview.
 *
 * <p>Do not change blocks or load chunks from here.
 */
@ApiStatus.Experimental
public final class BlockAgingEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState before;
    private final BlockState after;

    @ApiStatus.Internal
    public BlockAgingEvent(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
        this.level = level;
        this.pos = pos;
        this.before = before;
        this.after = after;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getBefore() {
        return before;
    }

    public BlockState getAfter() {
        return after;
    }
}
