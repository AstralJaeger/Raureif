package io.github.astraljaeger.raureif.wetter.api;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right before players are warned of a weather event. Server only, and never while Raureif is
 * switched off.
 *
 * <p>If it is cancelled, the event does not take place: it is removed from the saved plan, no player hears of it, and
 * nothing comes in its place. {@link WeatherStartedEvent} and {@link WeatherEndedEvent} do not follow.
 *
 * <p>If an operator or another mod starts an event, this comes at once, when nothing has changed yet. If it is cancelled then, the event
 * that was running goes on. A thunderstorm that was kept away for a while, for example by {@code /weather clear}, is
 * announced again when it comes back.
 */
@ApiStatus.Experimental
public final class WeatherAnnouncedEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final WeatherEventInfo event;

    @ApiStatus.Internal
    public WeatherAnnouncedEvent(ServerLevel level, WeatherEventInfo event) {
        this.level = level;
        this.event = event;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public WeatherEventInfo getEvent() {
        return event;
    }
}
