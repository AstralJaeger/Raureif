package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus when the season changes, before the matching {@link DayChangedEvent}. Server only, and
 * never while Raureif is switched off, see {@link ClimateApi#isActive()}.
 */
@ApiStatus.Experimental
public final class SeasonChangedEvent extends Event {
    private final MinecraftServer server;
    private final SeasonInfo previous;
    private final SeasonInfo current;

    @ApiStatus.Internal
    public SeasonChangedEvent(MinecraftServer server, SeasonInfo previous, SeasonInfo current) {
        this.server = server;
        this.previous = previous;
        this.current = current;
    }

    public MinecraftServer getServer() {
        return server;
    }

    /** The date before the change. */
    public SeasonInfo getPrevious() {
        return previous;
    }

    /** The date now. */
    public SeasonInfo getCurrent() {
        return current;
    }
}
