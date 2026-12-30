package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * The weather events and the rain of one season in one dimension, and what has become of them. Events never overlap and
 * are over when the season ends.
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
    private final List<RainSpell> rain;

    // Not saved. After loading, the date counts as unchanged.
    private long lastTime = Long.MIN_VALUE;

    /** A season without rain. */
    public SeasonSchedule(long seasonIndex, int seasonLength, List<PlannedEvent> events) {
        this(seasonIndex, seasonLength, events, List.of());
    }

    /**
     * @param seasonIndex starts at 0 for the first spring
     * @param seasonLength days per season
     * @param rain in the order of its start
     * @throws IllegalArgumentException if events or rain overlap among themselves or are not within the season
     */
    public SeasonSchedule(long seasonIndex, int seasonLength, List<PlannedEvent> events, List<RainSpell> rain) {
        if (seasonIndex < 0 || seasonLength < 1) {
            throw new IllegalArgumentException("Not a season: " + seasonIndex + " with " + seasonLength + " days");
        }
        this.seasonIndex = seasonIndex;
        this.seasonLength = seasonLength;
        this.events = new ArrayList<>(events);
        this.rain = new ArrayList<>(rain);
        sort();
        long free = start();
        for (PlannedEvent event : this.events) {
            if (event.warning() < start() || event.start() < free || event.end() > end()) {
                throw new IllegalArgumentException("Overlaps or is not within the season: " + event);
            }
            free = event.end();
        }
        free = start();
        for (RainSpell spell : this.rain) {
            if (spell.start() < free || spell.end() > end()) {
                throw new IllegalArgumentException("Overlaps or is not within the season: " + spell);
            }
            free = spell.end();
        }
    }

    /** The same events with other rain. */
    public SeasonSchedule withRain(List<RainSpell> other) {
        return new SeasonSchedule(seasonIndex, seasonLength, events, other);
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

    /** All rain in the order of its start. An event can keep some of it from falling, see {@link #sky}. */
    public List<RainSpell> rain() {
        return Collections.unmodifiableList(rain);
    }

    /** Whether this is the plan for the season at a time. */
    public boolean covers(long time, int currentSeasonLength) {
        return currentSeasonLength == seasonLength && time >= start() && time < end();
    }

    /** Day of the season, starting at 1. */
    public long dayOfSeason(long time) {
        return (time - start()) / TICKS_PER_DAY + 1;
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

    /** The next event that has not been announced yet, if any is left in this season. */
    public Optional<PlannedEvent> next(long time) {
        for (PlannedEvent event : events) {
            if (event.phase(time) == PlannedEvent.Phase.PLANNED) {
                return Optional.of(event);
            }
        }
        return Optional.empty();
    }

    /**
     * The event that {@link #start} would add.
     *
     * @param warningTicks 0 to start at once
     * @throws IllegalArgumentException if the season ends before the event could start
     */
    public PlannedEvent manual(WeatherEvent type, long time, int warningTicks) {
        long start = time + warningTicks;
        return new PlannedEvent(
                type, time, start, Math.min(start + type.averageTicks(seasonLength), end()), true, true);
    }

    /**
     * Starts an event now, or only its warning, and ends it with the season at the latest. An active event ends first.
     * Events that would now be too close are removed.
     *
     * @return number of removed events that would still have taken place
     */
    public int start(WeatherEvent type, long time, int warningTicks) {
        PlannedEvent started = manual(type, time, warningTicks);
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

    /** An active event decides alone. Without one, it rains when that is planned. */
    public Sky sky(long time) {
        return sky(time, time);
    }

    /** @param now current time, which decides what events can still take place */
    private Sky sky(long time, long now) {
        int index = firstAfter(events, PlannedEvent::end, time);
        if (index < events.size()) {
            PlannedEvent event = events.get(index);
            if (event.start() <= time && event.phase(now) != PlannedEvent.Phase.SKIPPED) {
                return event.type().sky();
            }
        }
        index = firstAfter(rain, RainSpell::end, time);
        return index < rain.size() && rain.get(index).covers(time) ? Sky.RAIN : Sky.DRY;
    }

    /**
     * Index of the first entry that is not over yet, or the size of the list. Nothing overlaps, so the ends are in order
     * too. A binary search, because a very long season has hundreds of entries, and {@link #nextChange} asks for many
     * times in every tick.
     */
    private static <T> int firstAfter(List<T> entries, ToLongFunction<T> end, long time) {
        int low = 0;
        int high = entries.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (end.applyAsLong(entries.get(middle)) > time) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        return low;
    }

    /**
     * When something about the sky changes next, if nobody interferes.
     *
     * @param property for example whether it rains
     * @return the time, or the end of the season if it stays the same until then
     */
    public long nextChange(long now, Predicate<Sky> property) {
        boolean current = property.test(sky(now));
        // Rain cannot change whether it thunders.
        boolean rainMatters = property.test(Sky.RAIN) != property.test(Sky.DRY);
        long time = now;
        do {
            time = nextBorder(time, rainMatters);
        } while (time < end() && property.test(sky(time, now)) == current);
        return time;
    }

    /** The next start or end of an event, or also of rain, or the end of the season. */
    private long nextBorder(long time, boolean withRain) {
        long next = end();
        int index = firstAfter(events, PlannedEvent::end, time);
        if (index < events.size()) {
            PlannedEvent event = events.get(index);
            next = event.start() > time ? event.start() : event.end();
        }
        index = withRain ? firstAfter(rain, RainSpell::end, time) : rain.size();
        if (index < rain.size()) {
            RainSpell spell = rain.get(index);
            next = Math.min(next, spell.start() > time ? spell.start() : spell.end());
        }
        return next;
    }

    /** The rain that will fall from now on, without that of an event and without what one keeps from falling. */
    public List<RainSpell> rainFrom(long now) {
        List<RainSpell> coming = new ArrayList<>();
        long start = -1;
        for (long time = now; time < end(); time = nextBorder(time, true)) {
            boolean falls = sky(time, now) == Sky.RAIN;
            if (falls && start < 0) {
                start = time;
            } else if (!falls && start >= 0) {
                coming.add(new RainSpell(start, time));
                start = -1;
            }
        }
        if (start >= 0) {
            coming.add(new RainSpell(start, end()));
        }
        return coming;
    }

    /**
     * Ends the rain, thunderstorm, hail or blizzard that is falling now, for example because the players have slept. Everything later
     * stays.
     *
     * @return whether there was any
     */
    public boolean clearSky(long time) {
        if (!sky(time).isRaining()) {
            return false;
        }
        if (current(time).filter(event -> event.phase(time) == PlannedEvent.Phase.ACTIVE).isPresent()) {
            stop(time);
        }
        for (int i = 0; i < rain.size(); i++) {
            RainSpell spell = rain.get(i);
            if (spell.start() == time) {
                rain.remove(i);
                break;
            }
            if (spell.covers(time)) {
                rain.set(i, new RainSpell(spell.start(), time));
                break;
            }
        }
        return true;
    }

    private void sort() {
        events.sort(Comparator.comparingLong(PlannedEvent::start));
    }

    /** First tick of the season. */
    public long start() {
        return Math.multiplyExact(seasonIndex, seasonLength * TICKS_PER_DAY);
    }

    /** First tick after the season. */
    public long end() {
        return Math.addExact(start(), seasonLength * TICKS_PER_DAY);
    }
}
