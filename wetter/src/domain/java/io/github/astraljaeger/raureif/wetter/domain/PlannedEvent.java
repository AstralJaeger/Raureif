package io.github.astraljaeger.raureif.wetter.domain;

/**
 * One event in the plan of a season. All times are calendar ticks since day 1 of the first spring.
 *
 * @param warning when it is announced. The same as the start for an event without a warning.
 * @param start first tick of the event
 * @param end first tick after the event
 * @param announced whether the warning has begun as planned. Without it, the event does not take place.
 * @param isManual whether an operator or another mod has started it. It is not a part of the plan, and nobody earns anything
 *     with it.
 */
public record PlannedEvent(
        WeatherEvent type, long warning, long start, long end, boolean announced, boolean isManual) {
    public PlannedEvent {
        if (warning < 0 || start < warning || end < start) {
            throw new IllegalArgumentException("Times are not in order: " + warning + ", " + start + ", " + end);
        }
    }

    /** Planned if there is a warning, and started by somebody if not. */
    public PlannedEvent(WeatherEvent type, long warning, long start, long end, boolean announced) {
        this(type, warning, start, end, announced, warning == start);
    }

    /** What is happening with the event. */
    public enum Phase {
        PLANNED,
        ANNOUNCED,
        ACTIVE,
        OVER,
        /** It did not take place, because its warning time was jumped over. */
        SKIPPED
    }

    public Phase phase(long time) {
        if (time < warning) {
            return Phase.PLANNED;
        }
        if (!announced) {
            return Phase.SKIPPED;
        }
        if (time < start) {
            return Phase.ANNOUNCED;
        }
        return time < end ? Phase.ACTIVE : Phase.OVER;
    }

    PlannedEvent withAnnounced(boolean value) {
        return new PlannedEvent(type, warning, start, end, value, isManual);
    }

    PlannedEvent withEnd(long value) {
        return new PlannedEvent(type, warning, start, value, announced, isManual);
    }
}
