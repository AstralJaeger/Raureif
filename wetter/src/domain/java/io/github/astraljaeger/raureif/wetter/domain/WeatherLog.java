package io.github.astraljaeger.raureif.wetter.domain;

import java.util.Arrays;

/**
 * Writes down when night and rain have really begun and ended, also after a command or when players have slept. It only
 * knows the last {@value #DAYS} days, because older snow makes no difference any more.
 */
public final class WeatherLog {
    public static final int DAYS = 144;

    /** What {@link #entries()} looks like. Raise this with every change of it. */
    public static final int FORMAT = 1;

    /** A normal year has about 400. More only come from commands or other mods, and then the oldest are given up. */
    static final int MOST_ENTRIES = 2_048;

    private static final int NIGHT = 1;
    private static final int WET = 2;

    /** Nobody was there to write it down, such as after the date was moved forward. */
    private static final int UNKNOWN = 4;

    private static final int KIND_BITS = 3;

    private int era;
    private int seasonLength;
    private long last = -1;

    /** Time and kind of each change, in the order of time. */
    private long[] entries = new long[64];

    private int size;

    /** @param era any number, best a random one, so that it is not the same as in a log that was lost */
    public WeatherLog(int era) {
        this.era = era;
    }

    /**
     * Brings back a saved log.
     *
     * @throws IllegalArgumentException if the entries make no sense
     */
    public static WeatherLog restore(int era, int seasonLength, long last, long[] entries) {
        WeatherLog log = new WeatherLog(era);
        long before = -1;
        for (long entry : entries) {
            long time = entry >> KIND_BITS;
            if (time <= before || time > last || kind(entry) > UNKNOWN) {
                throw new IllegalArgumentException("Not a log of the weather: " + time + " after " + before);
            }
            before = time;
        }
        if (seasonLength < 1 || entries.length > MOST_ENTRIES || entries.length == 0) {
            throw new IllegalArgumentException("Not a log of the weather: " + entries.length + " entries");
        }
        log.seasonLength = seasonLength;
        log.last = last;
        log.entries = entries.clone();
        log.size = entries.length;
        return log;
    }

    /**
     * Changes whenever older times mean nothing any more: the date has moved back, or seasons have another length. A time
     * from another era must not be compared with the current one.
     */
    public int era() {
        return era;
    }

    public int seasonLength() {
        return seasonLength;
    }

    /** The last time that was written down. */
    public long last() {
        return last;
    }

    public long[] entries() {
        return Arrays.copyOf(entries, size);
    }

    /** Must be called once per tick, also while the calendar stands still. */
    public void record(long time, int currentSeasonLength, boolean night, boolean wet) {
        if (currentSeasonLength != seasonLength || time < last) {
            era++;
            size = 0;
            seasonLength = currentSeasonLength;
        } else if (size > 0 && time > last + 1) {
            add(last + 1, UNKNOWN);
        }
        add(time, (night ? NIGHT : 0) | (wet ? WET : 0));
        last = time;
    }

    private void add(long time, int kind) {
        if (size > 0 && time(size - 1) == time) {
            size--; // the calendar stands still
        }
        if (size > 0 && kind(entries[size - 1]) == kind) {
            return;
        }
        int old = size == MOST_ENTRIES ? 1 : 0;
        while (old + 1 < size && time(old + 1) <= time - DAYS * SeasonSchedule.TICKS_PER_DAY) {
            old++;
        }
        if (old > 0) {
            System.arraycopy(entries, old, entries, 0, size - old);
            size -= old;
        }
        if (size == entries.length) {
            entries = Arrays.copyOf(entries, Math.min(MOST_ENTRIES, 2 * size));
        }
        entries[size++] = time << KIND_BITS | kind;
    }

    /** @param unknown for all times that are not written down */
    public PastWeather orElse(PastWeather unknown) {
        return (from, to, visitor) -> {
            long time = from;
            if (time < to && (size == 0 || time < time(0))) {
                long end = size == 0 ? to : Math.min(to, time(0));
                unknown.visit(time, end, visitor);
                time = end;
            }
            for (int i = 0; i < size && time < to; i++) {
                long end = i + 1 < size ? Math.min(to, time(i + 1)) : to;
                if (end <= time) {
                    continue;
                }
                int kind = kind(entries[i]);
                if (kind == UNKNOWN) {
                    unknown.visit(time, end, visitor);
                } else {
                    visitor.accept(time, end, (kind & NIGHT) != 0, (kind & WET) != 0);
                }
                time = end;
            }
        };
    }

    private long time(int index) {
        return entries[index] >> KIND_BITS;
    }

    private static int kind(long entry) {
        return (int) (entry & (1 << KIND_BITS) - 1);
    }
}
