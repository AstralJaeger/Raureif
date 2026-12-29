package io.github.astraljaeger.raureif.wetter.domain;

import java.util.Map;

/**
 * The kinds of weather that are planned for a season, with the numbers for a season of 36 days. Rain is not one of
 * them, because it has no limit and does no harm. {@link RainPlanner} plans it around them.
 *
 * <p>They are planned in this order, so those with the shortest window find a place first. All harmful ones have to come
 * before the others, because the planner only looks at the next event when it leaves room for a calm day.
 */
public enum WeatherEvent {
    /** Follows the natural frost, which ends after day 9 of spring, and is over by the end of day 18. */
    LATE_FROST("late_frost", true, 1, 9, 18, 1200, 1200, Map.of(Season.SPRING, 0)),

    /** Over before the natural frost begins on day 28 of fall. */
    EARLY_FROST("early_frost", true, 1, 15, 27, 1200, 1200, Map.of(Season.FALL, 0)),

    /** Good for watered fields, bad for dry ones, and a danger for players with Hitze. */
    HEATWAVE("heatwave", true, 6, 0, 36, 1200, 1800, Map.of(Season.SUMMER, 3)),

    /** Cold, little to see, and fast snow. A danger for players with Hitze. */
    BLIZZARD("blizzard", true, 9, 0, 36, 600, 1200, Map.of(Season.WINTER, 3)),

    /** Takes one growth stage from each crop under the open sky, wherever rain would fall. */
    HAIL("hail", true, 6, 0, 36, 120, 240, Map.of(Season.SPRING, 0, Season.SUMMER, 0)),

    /** More lightning, but a lightning rod is enough against it. So it needs no calm day. */
    THUNDERSTORM("thunderstorm", false, 9, 0, 36, 300, 600, Map.of(Season.SUMMER, 3, Season.FALL, 0));

    /**
     * Length of a season that all numbers and limits are made for, in days. The same as the default of Kern's calendar,
     * which a test compares, because Wetter does not know the settings of Kern.
     */
    public static final int USUAL_SEASON = 36;

    /** Degrees Celsius that a frost adds to the temperature. It stops crops in plains in all of both windows. */
    public static final float FROST = -8f;

    /** Degrees Celsius that a heatwave adds to the temperature. */
    public static final float HEAT = 12f;

    /** Degrees Celsius that a blizzard adds to the temperature. */
    public static final float COLD = -10f;

    /** No event takes more than this part of its season. That only matters for seasons of less than 12 days. */
    private static final int LARGEST_PART = 8;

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

    /** Usual limit for a season of the usual length. */
    public int defaultMaximum() {
        return defaultMaximum;
    }

    /** Whether there is at most one per season, however long that is. */
    public boolean isFrost() {
        return this == LATE_FROST || this == EARLY_FROST;
    }

    /**
     * Whether the event only exists while players can see it in the sky. A command, a setting or sleeping players can keep
     * it away, and then nothing of it may stay.
     */
    public boolean needsSky() {
        return this == THUNDERSTORM || this == BLIZZARD;
    }

    /** What the sky looks like during the event. It decides alone then, so there is no other rain. */
    Sky sky() {
        return switch (this) {
            case THUNDERSTORM -> Sky.THUNDERSTORM;
            case HAIL -> Sky.HAIL;
            case BLIZZARD -> Sky.BLIZZARD;
            default -> Sky.DRY;
        };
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
     * The limit for a season of another length. It is rounded down, so that short seasons are not too hard. But a low
     * limit never switches an event off that would take place with the usual one. Not for frosts, which do not scale.
     *
     * @param maximum at least 1, for a season of the usual length
     */
    int scaleMaximum(int maximum, int seasonLength) {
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

    private static long ticks(int seconds, int seasonLength) {
        return Math.min(seconds * 20L, SeasonSchedule.TICKS_PER_DAY * seasonLength / LARGEST_PART);
    }
}
