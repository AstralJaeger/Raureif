package io.github.astraljaeger.raureif.dunst.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus before rain becomes acid in a chunk, up to a minute earlier if a player is there to be warned.
 * Server only, once for each chunk and rain, and once more if the chunk or the world was loaded again. If it is cancelled, this rain stays ordinary rain in this chunk.
 *
 * <p>Do not change blocks or load chunks from here: it can come while a crop tries to grow.
 */
@ApiStatus.Experimental
public final class AcidRainStartingEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final ChunkPos chunk;

    @ApiStatus.Internal
    public AcidRainStartingEvent(ServerLevel level, ChunkPos chunk) {
        this.level = level;
        this.chunk = chunk;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public ChunkPos getChunk() {
        return chunk;
    }
}
