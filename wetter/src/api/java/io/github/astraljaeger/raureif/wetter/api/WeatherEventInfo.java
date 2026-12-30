package io.github.astraljaeger.raureif.wetter.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * One weather event of a dimension. All times are ticks of Kern's calendar, as returned by {@code
 * ClimateApi.calendarTime}. Two of them are the same event if type and start are equal, because the end can still change.
 *
 * @param warning when players are told about it. The same as the start if somebody has started it without a warning.
 * @param start first tick of the event
 * @param end first tick after the event, if nobody ends it earlier
 */
@ApiStatus.Experimental
public record WeatherEventInfo(WeatherEventType type, long warning, long start, long end) {
    /** Whether it is running at a time, and not only announced. */
    public boolean isRunning(long calendarTime) {
        return start <= calendarTime && calendarTime < end;
    }
}
