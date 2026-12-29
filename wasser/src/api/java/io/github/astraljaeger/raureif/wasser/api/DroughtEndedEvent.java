package io.github.astraljaeger.raureif.wasser.api;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus when a drought is over in a dimension. Server only. Not fired when the server stops: the drought
 * then goes on when the world is loaded again.
 */
@ApiStatus.Experimental
public final class DroughtEndedEvent extends Event {
    private final ServerLevel level;
    private final boolean rain;

    @ApiStatus.Internal
    public DroughtEndedEvent(ServerLevel level, boolean rain) {
        this.level = level;
        this.rain = rain;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** Whether rain has ended it. Otherwise the summer or the heat is over, or droughts were switched off. */
    public boolean isByRain() {
        return rain;
    }
}
