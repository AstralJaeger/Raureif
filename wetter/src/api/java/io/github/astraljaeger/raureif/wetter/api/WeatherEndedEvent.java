package io.github.astraljaeger.raureif.wetter.api;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus when a weather event is over, or when it was announced and then does not take place, for
 * example because of a command. So each {@link WeatherAnnouncedEvent} that nobody cancels is followed by this one, and
 * before the next one is announced. Only if an operator starts an event while another one runs, the new one is announced
 * first. Server only, and never while Raureif is switched off.
 *
 * <p>Not fired when the server stops. The event then goes on when the world is loaded again.
 */
@ApiStatus.Experimental
public final class WeatherEndedEvent extends Event {
    private final ServerLevel level;
    private final WeatherEventInfo event;
    private final boolean started;

    @ApiStatus.Internal
    public WeatherEndedEvent(ServerLevel level, WeatherEventInfo event, boolean started) {
        this.level = level;
        this.event = event;
        this.started = started;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** As it was planned. It can have ended earlier. */
    public WeatherEventInfo getEvent() {
        return event;
    }

    /** Whether it had started. False if it was only announced. */
    public boolean hasStarted() {
        return started;
    }
}
