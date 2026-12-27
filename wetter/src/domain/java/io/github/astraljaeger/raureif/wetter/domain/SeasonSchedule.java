package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The weather events of one season in one dimension, and what has become of them. They never overlap and are over when
 * the season ends.
 *
 * <p>An event only takes place if its warning has begun at the planned time. So an event is skipped if a command, a
 * setting or a late installation moves the date past that moment.
 */
public final class SeasonSchedule {
    /** The same as in Kern's calendar. */
    public static final long TICKS_PER_DAY = 24_000;

    private final long seasonIndex;
    private final int seasonLength;
    private final List<PlannedEvent> events;

    // Not saved. After loading, the date counts as unchanged.
    private long lastTime = Long.MIN_VALUE;

    /**
     * @param seasonIndex seasons since the world was created, starting at 0
     * @param seasonLength days per season
     * @throws IllegalArgumentException if the events overlap or are not within the season
     */
    public SeasonSchedule(long seasonIndex, int seasonLength, List<PlannedEvent> events) {
        if (seasonIndex < 0 || seasonLength < 1) {
            throw new IllegalArgumentException("Not a season: " + seasonIndex + " with " + seasonLength + " days");
        }
        this.seasonIndex = seasonIndex;
        this.seasonLength = seasonLength;
        this.events = new ArrayList<>(events);
        sort();
        long free = seasonStart();
        for (PlannedEvent event : this.events) {
            if (event.warning() < seasonStart() || event.start() < free || event.end() > seasonEnd()) {
                throw new IllegalArgumentException("Overlaps or is not within the season: " + event);
            }
            free = event.end();
        }
    }

    public long seasonIndex() {
        return seasonIndex;
    }

    public int seasonLength() {
        return seasonLength;
    }

    /** All events in the order of their start. */
    public List<PlannedEvent> events() {
        return Collections.unmodifiableList(events);
    }

    /** Whether this is the plan for the season at a time. */
    public boolean covers(long time, int currentSeasonLength) {
        return currentSeasonLength == seasonLength && time >= seasonStart() && time < seasonEnd();
    }

    /** Day of the season, starting at 1. */
    public long dayOfSeason(long time) {
        return (time - seasonStart()) / TICKS_PER_DAY + 1;
    }

    /**
     * Follows the calendar. Has to be called for every tick of it, or a warning is missed.
     *
     * @param enabled events that are switched off are removed
     * @return whether something has changed that must be saved
     */
    public boolean update(long time, Predicate<WeatherEvent> enabled) {
        boolean changed = false;
        for (int i = events.size() - 1; i >= 0; i--) {
            PlannedEvent event = events.get(i);
            if (!enabled.test(event.type())) {
                events.remove(i);
                changed = true;
                continue;
            }
            // The date can also go back. Then the event needs a new warning.
            boolean wasOver = event.end() <= lastTime && time < event.end();
            boolean announced = event.announced() && time >= event.warning() && !wasOver || time == event.warning();
            if (announced != event.announced()) {
                if (event.isManual()) {
                    events.remove(i);
                } else {
                    events.set(i, event.withAnnounced(announced));
                }
                changed = true;
            }
        }
        lastTime = time;
        return changed;
    }

    /** The event that is announced or active. There is never more than one. */
    public Optional<PlannedEvent> current(long time) {
        for (PlannedEvent event : events) {
            PlannedEvent.Phase phase = event.phase(time);
            if (phase == PlannedEvent.Phase.ANNOUNCED || phase == PlannedEvent.Phase.ACTIVE) {
                return Optional.of(event);
            }
        }
        return Optional.empty();
    }

    /**
     * Starts an event now, without a warning, and ends it with the season at the latest. An active event ends first.
     * Events that would now be too close are removed.
     *
     * @return number of removed events that would still have taken place
     */
    public int start(WeatherEvent type, long time) {
        PlannedEvent started = new PlannedEvent(
                type, time, time, Math.min(time + type.averageTicks(seasonLength), seasonEnd()), true);
        if (current(time).filter(event -> event.phase(time) == PlannedEvent.Phase.ACTIVE).isPresent()) {
            stop(time);
        }
        int removed = 0;
        for (int i = events.size() - 1; i >= 0; i--) {
            PlannedEvent other = events.get(i);
            if (other.end() > time
                    && other.warning() < started.end() + SeasonPlanner.calmBetween(type, other.type())) {
                removed += other.phase(time) == PlannedEvent.Phase.SKIPPED ? 0 : 1;
                events.remove(i);
            }
        }
        events.add(started);
        sort();
        return removed;
    }

    /**
     * Ends the active event, or cancels the announced one.
     *
     * @return the event as it was, if there is one
     */
    public Optional<PlannedEvent> stop(long time) {
        Optional<PlannedEvent> current = current(time);
        current.ifPresent(event -> {
            if (event.start() < time) {
                events.set(events.indexOf(event), event.withEnd(time));
            } else {
                events.remove(event);
            }
        });
        return current;
    }

    private void sort() {
        events.sort(Comparator.comparingLong(PlannedEvent::start));
    }

    private long seasonStart() {
        return Math.multiplyExact(seasonIndex, seasonLength * TICKS_PER_DAY);
    }

    private long seasonEnd() {
        return Math.addExact(seasonStart(), seasonLength * TICKS_PER_DAY);
    }
}
