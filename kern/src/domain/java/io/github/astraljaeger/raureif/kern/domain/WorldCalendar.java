package io.github.astraljaeger.raureif.kern.domain;

/**
 * The date of a world, counted in game ticks and not in time of day, so sleeping never skips growing time.
 *
 * <p>Time only moves forward, except through {@link #moveTo(CalendarDate)}, which exists for commands.
 */
public final class WorldCalendar {
    public static final int TICKS_PER_DAY = 24_000;

    /** Days a season takes to replace the temperature of the one before. */
    public static final int BLEND_DAYS = 2;

    private long elapsedTicks;

    /** Creates the calendar of a new world, on day 1 of spring. */
    public WorldCalendar() {
        this(0);
    }

    public WorldCalendar(long elapsedTicks) {
        if (elapsedTicks < 0) {
            throw new IllegalArgumentException("elapsedTicks must not be negative: " + elapsedTicks);
        }
        this.elapsedTicks = elapsedTicks;
    }

    public long elapsedTicks() {
        return elapsedTicks;
    }

    /**
     * Moves time forward by one tick.
     *
     * @return whether a new day has started
     */
    public boolean advance() {
        elapsedTicks++;
        return elapsedTicks % TICKS_PER_DAY == 0;
    }

    /** Jumps to the start of a day, forward or backward. */
    public void moveTo(CalendarDate date) {
        elapsedTicks = date.startTick();
    }

    /** Whole days since the world was created, starting at 0. */
    public long day() {
        return elapsedTicks / TICKS_PER_DAY;
    }

    public CalendarDate date(int seasonLength) {
        long day = day();
        long season = day / seasonLength;
        return new CalendarDate(
                season / Season.COUNT + 1, Season.ofIndex(season), (int) (day % seasonLength) + 1, seasonLength);
    }

    /**
     * Temperature the season adds right now, in degrees Celsius. It blends in from the previous season over the
     * first {@value #BLEND_DAYS} days. The first spring of a world has no previous season and starts at full value.
     */
    public float seasonOffset(int seasonLength) {
        long seasonTicks = (long) seasonLength * TICKS_PER_DAY;
        long index = elapsedTicks / seasonTicks;
        float current = Season.ofIndex(index).temperatureOffset();
        long blendTicks = (long) Math.min(BLEND_DAYS, seasonLength) * TICKS_PER_DAY;
        long ticksIntoSeason = elapsedTicks % seasonTicks;
        if (index == 0 || ticksIntoSeason >= blendTicks) {
            return current;
        }
        float previous = Season.ofIndex(index - 1).temperatureOffset();
        return previous + (current - previous) * ticksIntoSeason / blendTicks;
    }
}
