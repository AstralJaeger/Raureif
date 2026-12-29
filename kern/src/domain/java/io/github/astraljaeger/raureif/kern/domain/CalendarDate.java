package io.github.astraljaeger.raureif.kern.domain;

/**
 * A date in the world calendar. All numbers start at 1.
 *
 * @param year goes up on each day 1 of spring, and is 1 in a new world
 * @param season current season
 * @param dayOfSeason day within the season
 * @param seasonLength number of days in a season
 */
public record CalendarDate(long year, Season season, int dayOfSeason, int seasonLength) {
    public CalendarDate {
        if (year < 1) {
            throw new IllegalArgumentException("year must be at least 1: " + year);
        }
        if (seasonLength < 1) {
            throw new IllegalArgumentException("seasonLength must be at least 1: " + seasonLength);
        }
        if (dayOfSeason < 1 || dayOfSeason > seasonLength) {
            throw new IllegalArgumentException("dayOfSeason must be 1 to " + seasonLength + ": " + dayOfSeason);
        }
    }

    /** Day within the year. */
    public int dayOfYear() {
        return season.ordinal() * seasonLength + dayOfSeason;
    }

    /** Calendar ticks from day 1 of the first spring to the start of this day. */
    public long startTick() {
        long days = (year - 1) * Season.COUNT * seasonLength + dayOfYear() - 1;
        return days * WorldCalendar.TICKS_PER_DAY;
    }
}
