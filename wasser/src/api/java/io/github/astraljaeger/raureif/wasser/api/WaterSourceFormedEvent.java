package io.github.astraljaeger.raureif.wasser.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right after a source of water has formed from others. Server only, and only while
 * {@link WaterApi#isActive()}. Not fired for water that somebody places, that melts, or that the world generator makes.
 *
 * <p>It can come many times per tick, so listeners have to be fast.
 */
@ApiStatus.Experimental
public final class WaterSourceFormedEvent extends Event {
    private final ServerLevel level;
    private final BlockPos pos;
    private final boolean free;

    @ApiStatus.Internal
    public WaterSourceFormedEvent(ServerLevel level, BlockPos pos, boolean free) {
        this.level = level;
        this.pos = pos;
        this.free = free;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** The new source. It can also be in a waterlogged block. */
    public BlockPos getPos() {
        return pos;
    }

    /** Whether it has cost nothing, as in a river, an ocean or a large lake. */
    public boolean isFree() {
        return free;
    }
}
