package io.github.astraljaeger.raureif.zeit.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus after a block has turned mossy or has cracked, by itself or by the command of an operator. Server
 * only. Not fired if a player makes a block new again.
 */
@ApiStatus.Experimental
public final class BlockAgedEvent extends Event {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState before;
    private final BlockState after;

    @ApiStatus.Internal
    public BlockAgedEvent(ServerLevel level, BlockPos pos, BlockState before, BlockState after) {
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
