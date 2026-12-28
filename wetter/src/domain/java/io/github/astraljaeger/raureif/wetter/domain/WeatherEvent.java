package io.github.astraljaeger.raureif.wetter.domain;

import java.util.Map;

/**
 * The kinds of weather that are planned for a season, with the numbers for a season of 12 days. Rain is not one of
 * them, because it has no limit and does no harm. {@link RainPlanner} plans it around them.
 *
 * <p>They are planned in this order, so those with the shortest window find a place first. All harmful ones have to come
 * before the others, because the planner only looks at the next event when it leaves room for a calm day.
 */
public enum WeatherEvent {
    /** Follows the natural frost, which ends after day 3 of spring, and is over by the end of day 6. */
    LATE_FROST("late_frost", true, 1, 3, 6, 1200, 1200, Map.of(Season.SPRING, 0)),

    /** Over before the natural frost begins on day 10 of fall. */
    EARLY_FROST("early_frost", true, 1, 5, 9, 1200, 1200, Map.of(Season.FALL, 0)),

    HEATWAVE("heatwave", true, 2, 0, 12, 1200, 1800, Map.of(Season.SUMMER, 1)),

    BLIZZARD("blizzard", true, 3, 0, 12, 600, 1200, Map.of(Season.WINTER, 1)),

    HAIL("hail", true, 2, 0, 12, 120, 240, Map.of(Season.SPRING, 0, Season.SUMMER, 0)),

    /** More lightning, but a lightning rod is enough against it. So it needs no calm day. */
    THUNDERSTORM("thunderstorm", false, 3, 0, 12, 300, 600, Map.of(Season.SUMMER, 1, Season.FALL, 0));

    /** Length of a season that all numbers are made for, in days. */
    static final int USUAL_SEASON = 12;

    /** Shorter events keep their length in short seasons. */
    private static final int LONG_EVENT_SECONDS = 600;

    private final String id;
    private final boolean harmful;
    private final int defaultMaximum;
    private final int firstDay;
    private final int lastDay;
    private final int leastSeconds;
    private final int mostSeconds;
    private final Map<Season, Integer> leastPerSeason;

    /**
     * @param firstDay start of the window, in days after the start of the season
     * @param lastDay end of the window, when the event must be over
     * @param leastPerSeason smallest number in each season in which the event can happen
     */
    WeatherEvent(
            String id,
            boolean harmful,
            int defaultMaximum,
            int firstDay,
            int lastDay,
            int leastSeconds,
            int mostSeconds,
            Map<Season, Integer> leastPerSeason) {
        this.id = id;
        this.harmful = harmful;
        this.defaultMaximum = defaultMaximum;
        this.firstDay = firstDay;
        this.lastDay = lastDay;
        this.leastSeconds = leastSeconds;
        this.mostSeconds = mostSeconds;
        this.leastPerSeason = leastPerSeason;
    }

    /** Name in saved data and commands. Must never change. */
    public String id() {
        return id;
    }

    /** Harmful events have at least one calm day between them. */
    public boolean isHarmful() {
        return harmful;
    }

    /** Usual limit per season. */
    public int defaultMaximum() {
        return defaultMaximum;
    }

    /** Whether there can never be more than one in a season, because its window is too short. */
    public boolean isFrost() {
        return this == LATE_FROST || this == EARLY_FROST;
    }

    /**
     * Whether the event does something in the game yet. Only then are players warned, or it would be a false alarm. Each
     * step that adds effects adds its events here. Once all have some, this method can go.
     */
    public boolean hasEffect() {
        return this == THUNDERSTORM;
    }

    /** What the sky looks like during the event. It decides alone then, so there is no other rain. */
    Sky sky() {
        return this == THUNDERSTORM ? Sky.THUNDERSTORM : Sky.DRY;
    }

    /** An event of average length, for one that is not planned. */
    public long averageTicks(int seasonLength) {
        return (leastTicks(seasonLength) + mostTicks(seasonLength)) / 2;
    }

    boolean occursIn(Season season) {
        return leastPerSeason.containsKey(season);
    }

    int least(Season season) {
        return leastPerSeason.get(season);
    }

    /**
     * In short seasons there is less room, so the limit shrinks with them. But a low limit never switches an event off
     * that would take place with the usual one. For a frost, only its length and window shrink.
     */
    int scaleMaximum(int maximum, int seasonLength) {
        if (maximum == 0 || isFrost() || seasonLength >= USUAL_SEASON) {
            return maximum;
        }
        int usual = defaultMaximum * seasonLength / USUAL_SEASON;
        return Math.max(maximum * seasonLength / USUAL_SEASON, Math.min(1, usual));
    }

    long windowStart(int seasonLength) {
        return SeasonSchedule.TICKS_PER_DAY * seasonLength * firstDay / USUAL_SEASON;
    }

    long windowEnd(int seasonLength) {
        return SeasonSchedule.TICKS_PER_DAY * seasonLength * lastDay / USUAL_SEASON;
    }

    long leastTicks(int seasonLength) {
        return ticks(leastSeconds, seasonLength);
    }

    long mostTicks(int seasonLength) {
        return ticks(mostSeconds, seasonLength);
    }

    private long ticks(int seconds, int seasonLength) {
        long ticks = seconds * 20L;
        return leastSeconds < LONG_EVENT_SECONDS || seasonLength >= USUAL_SEASON
                ? ticks
                : ticks * seasonLength / USUAL_SEASON;
    }
}
