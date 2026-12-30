package io.github.astraljaeger.raureif.wetter.api;

import java.util.ServiceLoader;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The weather events of Raureif: Wetter, such as hail and frosts. Only call it on the server thread. New and not used by
 * other mods yet, so it can still change.
 *
 * <p>To be told when something changes, listen to {@link WeatherAnnouncedEvent}, {@link WeatherStartedEvent} and
 * {@link WeatherEndedEvent}. For the temperature, ask Raureif: Kern, which already includes a frost.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_wetter} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface WeatherApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Wetter is not installed
     */
    static WeatherApi get() {
        return Holder.INSTANCE;
    }

    /**
     * The event that is announced or running in a dimension, as its players see it. There is never more than one. Fast
     * enough to ask in every tick.
     *
     * <p>A planned thunderstorm that a command or another mod keeps away is not returned. A dimension that shows the
     * thunderstorms of the Overworld only returns events of its own.
     *
     * @return the event, or null if there is none, in dimensions without weather, and while Raureif is switched off
     */
    @Nullable
    WeatherEventInfo currentEvent(ServerLevel level);

    /**
     * The next event that is planned and not announced yet.
     *
     * <p><b>Do not show this to players for free.</b> In Raureif, a forecast has to be earned, for example with a weather
     * station that must be built first. Without one, players only get the warning a few minutes ahead, see
     * {@link #currentEvent}.
     *
     * <p>Only the current season is planned, so near its end there may be nothing to return. The first harmful event of a
     * season never starts on its first day. A plan can still change, by a command, a setting or another mod.
     *
     * @return the event, or null if none is left in this season, in dimensions without weather, and while Raureif is
     *     switched off
     */
    @Nullable
    WeatherEventInfo nextEvent(ServerLevel level);

    /**
     * Starts an event, by the same rules as {@code /raureif event start}: it has an average length and ends with the season at
     * the latest. An event that is running ends, and planned ones that would now be too close are removed. It does not count
     * for advancements. {@link WeatherAnnouncedEvent} comes at once, and {@link WeatherStartedEvent} in the next tick or after
     * the warning.
     *
     * @param warn whether players are warned first, for as long as the settings say. Otherwise it starts at once.
     */
    WeatherStartResult start(ServerLevel level, WeatherEventType type, boolean warn);

    /**
     * Ends the event that is running, or calls off the one that is announced, as {@code /raureif event stop}.
     *
     * @return the event as it was, or null if there is none
     */
    @Nullable
    WeatherEventInfo stop(ServerLevel level);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final WeatherApi INSTANCE = ServiceLoader.load(
                        WeatherApi.class, WeatherApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Wetter is not installed"));

        private Holder() {}
    }
}
