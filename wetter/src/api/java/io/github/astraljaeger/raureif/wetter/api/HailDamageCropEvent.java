package io.github.astraljaeger.raureif.wetter.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right before hail takes a growth stage from a crop. Server only, and never while Raureif is
 * switched off. Not fired for crops that hail cannot harm, such as those in their first stage or below a roof.
 *
 * <p>If it is cancelled, the crop stays as it is, and this storm does not hit it again. The new state cannot be changed
 * here. To do something else to the crop, change the block yourself: if it is no longer {@link #getState()} after this
 * event, Wetter leaves it alone, also if the event is not cancelled.
 *
 * <p>It can come many times per tick, so listeners have to be fast.
 */
@ApiStatus.Experimental
public final class HailDamageCropEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState state;
    private final BlockState newState;

    @ApiStatus.Internal
    public HailDamageCropEvent(ServerLevel level, BlockPos pos, BlockState state, BlockState newState) {
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.newState = newState;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** Position of the crop, or of its lower half. */
    public BlockPos getPos() {
        return pos;
    }

    /** The crop now. */
    public BlockState getState() {
        return state;
    }

    /** The crop one stage earlier, which it becomes if nobody cancels this. */
    public BlockState getNewState() {
        return newState;
    }
}
