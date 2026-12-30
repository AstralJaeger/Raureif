package io.github.astraljaeger.raureif.wetter.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * What {@link WeatherApi#start} has done. If it is not {@link #STARTED}, nothing has changed. More reasons can follow.
 */
@ApiStatus.Experimental
public enum WeatherStartResult {
    /** The event or its warning has begun. */
    STARTED,

    /** The dimension has no weather, or Raureif is switched off. */
    NO_WEATHER,

    /** The settings of the server do not allow this event. */
    SWITCHED_OFF,

    /** This event needs a sky that only the Overworld has. Others show the rain of the Overworld. */
    NO_OWN_SKY,

    /** A command, another mod or the game rule keeps the sky clear, so a blizzard would be over at once. */
    SKY_HELD,

    /** There is not enough time left in the season for a warning and the event after it. */
    SEASON_ENDS,

    /**
     * Called by a listener that is just being told of an event that somebody starts, or that another one replaces. It would never
     * end. Also after 8 starts in one tick, for the same reason.
     */
    BUSY,

    /** Another mod has cancelled {@link WeatherAnnouncedEvent}. */
    CANCELLED
}
