package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Plans the weather events of a season. The same input always gives the same plan, on every platform and Java version.
 *
 * <p>Events never overlap. After a harmful one comes a calm day, and only then the warning of the next one. That also
 * holds from one season to the next, because every season ends its events in time and begins with a calm day.
 */
public final class SeasonPlanner {
    private static final long CALM = SeasonSchedule.TICKS_PER_DAY;

    /** Nothing harmful happens before day 5 of a new world. */
    private static final long PEACEFUL_START = 4 * SeasonSchedule.TICKS_PER_DAY;

    private SeasonPlanner() {}

    /**
     * @param dimension ID of the dimension, so that each has its own weather
     * @param seasonIndex seasons since the world was created, starting at 0 for the first spring
     * @param seasonLength days per season
     * @param warningTicks time between the warning and the start of an event
     * @param maximum limit per season for each event, 0 for none
     */
    public static SeasonSchedule plan(
            long worldSeed,
            String dimension,
            long seasonIndex,
            int seasonLength,
            int warningTicks,
            ToIntFunction<WeatherEvent> maximum) {
        Season season = Season.ofIndex(seasonIndex);
        long seasonStart = seasonIndex * seasonLength * SeasonSchedule.TICKS_PER_DAY;
        List<PlannedEvent> plan = new ArrayList<>();
        for (WeatherEvent type : WeatherEvent.values()) {
            int most = type.scaleMaximum(maximum.applyAsInt(type), seasonLength);
            if (most <= 0 || !type.occursIn(season)) {
                continue;
            }
            Randomness random = new Randomness(worldSeed + "|" + dimension + "|" + seasonIndex + "|" + type.id());
            for (int count = count(type, season, most, random); count > 0; count--) {
                long leastTicks = type.leastTicks(seasonLength);
                long duration = leastTicks + random.next(type.mostTicks(seasonLength) - leastTicks + 1);
                long earliest = seasonStart
                        + Math.max(type.windowStart(seasonLength), (type.isHarmful() ? CALM : 0) + warningTicks);
                if (type.isHarmful()) {
                    earliest = Math.max(earliest, PEACEFUL_START);
                }
                long latest = seasonStart + type.windowEnd(seasonLength) - duration;
                place(plan, type, duration, earliest, latest, warningTicks, random);
            }
        }
        return new SeasonSchedule(seasonIndex, seasonLength, plan);
    }

    /** Calm time that both events need between them. */
    static long calmBetween(WeatherEvent first, WeatherEvent second) {
        return first.isHarmful() && second.isHarmful() ? CALM : 0;
    }

    private static int count(WeatherEvent type, Season season, int most, Randomness random) {
        if (type.isFrost()) {
            return random.next(100) < 75 ? most : 0;
        }
        int least = Math.min(type.least(season), most);
        return least + (int) random.next(most - least + 1);
    }

    /** Every start that keeps the distances is equally likely. Without one, the event is left out. */
    private static void place(
            List<PlannedEvent> plan,
            WeatherEvent type,
            long duration,
            long earliest,
            long latest,
            long warningTicks,
            Randomness random) {
        // Pairs of first and last possible start.
        List<long[]> free = new ArrayList<>();
        long from = earliest;
        for (PlannedEvent other : plan) {
            long calm = calmBetween(type, other.type());
            addRange(free, from, Math.min(latest, other.warning() - calm - duration));
            from = Math.max(from, other.end() + calm + warningTicks);
        }
        addRange(free, from, latest);

        long possible = 0;
        for (long[] range : free) {
            possible += range[1] - range[0] + 1;
        }
        if (possible == 0) {
            return;
        }
        long chosen = random.next(possible);
        for (long[] range : free) {
            long size = range[1] - range[0] + 1;
            if (chosen < size) {
                long start = range[0] + chosen;
                plan.add(new PlannedEvent(type, start - warningTicks, start, start + duration, false));
                plan.sort(Comparator.comparingLong(PlannedEvent::start));
                return;
            }
            chosen -= size;
        }
    }

    private static void addRange(List<long[]> ranges, long first, long last) {
        if (first <= last) {
            ranges.add(new long[] {first, last});
        }
    }

    /**
     * Random numbers that depend on a text: FNV-1a turns it into the first state, and SplitMix64 makes the numbers. Not
     * a class of Java, so that no other version of it can change the plans.
     */
    private static final class Randomness {
        private long state = 0xCBF29CE484222325L;

        Randomness(String source) {
            for (int i = 0; i < source.length(); i++) {
                state = (state ^ source.charAt(i)) * 0x100000001B3L;
            }
        }

        /** From 0 to the bound, without the bound itself. */
        long next(long bound) {
            state += 0x9E3779B97F4A7C15L;
            long mixed = (state ^ state >>> 30) * 0xBF58476D1CE4E5B9L;
            mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
            return Long.remainderUnsigned(mixed ^ mixed >>> 31, bound);
        }
    }
}
