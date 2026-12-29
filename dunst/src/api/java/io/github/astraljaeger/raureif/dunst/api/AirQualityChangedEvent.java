package io.github.astraljaeger.raureif.dunst.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus after the air of a loaded chunk has become better or worse. Server only. Not fired for what has
 * changed while the chunk was not loaded.
 */
@ApiStatus.Experimental
public final class AirQualityChangedEvent extends Event {
    private final ServerLevel level;
    private final ChunkPos chunk;
    private final AirQuality before;
    private final AirQuality now;

    @ApiStatus.Internal
    public AirQualityChangedEvent(ServerLevel level, ChunkPos chunk, AirQuality before, AirQuality now) {
        this.level = level;
        this.chunk = chunk;
        this.before = before;
        this.now = now;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public ChunkPos getChunk() {
        return chunk;
    }

    public AirQuality getBefore() {
        return before;
    }

    public AirQuality getNow() {
        return now;
    }
}
