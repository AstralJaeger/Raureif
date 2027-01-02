package io.github.astraljaeger.raureif.warte.domain;

/**
 * Today and the next two days, as a station sees them. All times are ticks of the calendar.
 *
 * @param morning when today has begun. The sun says that and not the calendar, because nobody sleeps through a day of the calendar.
 * @param reach how far the station sees
 */
public record Days(long now, long morning, long reach) {
    public static final int SHOWN = 3;

    /** How much of a day a station sees. */
    public enum Sight {
        NONE,
        PART,
        WHOLE
    }

    /** @param dayTime of the world, in which 0 is a morning */
    public static Days of(long now, long dayTime, long reach) {
        return new Days(now, now - Math.floorMod(dayTime, Reach.DAY), reach);
    }

    /** @param day 0 for today */
    private long start(int day) {
        return morning + day * Reach.DAY;
    }

    /** Of today, only what is still to come counts. */
    public Sight sight(int day) {
        long seen = now + reach;
        return seen >= start(day + 1) ? Sight.WHOLE : seen > Math.max(now, start(day)) ? Sight.PART : Sight.NONE;
    }

    /** Whether some weather belongs to a day. If it lasts longer than the station sees, nobody is told. */
    public boolean isOn(long start, long end, int day) {
        long first = Math.max(now, start);
        long last = Math.max(first + 1, Math.min(end, now + reach));
        return first < start(day + 1) && last > start(day);
    }

    /** Whether it has begun on an earlier day. */
    public boolean goesOn(long start, int day) {
        return day > 0 && start < start(day);
    }
}
