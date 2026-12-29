package io.github.astraljaeger.raureif.wasser.api;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right before a drought starts in a dimension. Server only. If it is cancelled, there is no
 * drought until its reason is over, which is the heat or the time without rain.
 */
@ApiStatus.Experimental
public final class DroughtStartingEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;

    @ApiStatus.Internal
    public DroughtStartingEvent(ServerLevel level) {
        this.level = level;
    }

    public ServerLevel getLevel() {
        return level;
    }
}
