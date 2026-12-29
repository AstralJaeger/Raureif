package io.github.astraljaeger.raureif.wetter.api;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus in the first tick of a weather event, after its {@link WeatherAnnouncedEvent}. Server only,
 * and never while Raureif is switched off.
 *
 * <p>Not fired for an event that is already running when a world is loaded, because it has not just started. Ask
 * {@link WeatherApi#currentEvent} for those.
 */
@ApiStatus.Experimental
public final class WeatherStartedEvent extends Event {
    private final ServerLevel level;
    private final WeatherEventInfo event;

    @ApiStatus.Internal
    public WeatherStartedEvent(ServerLevel level, WeatherEventInfo event) {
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
