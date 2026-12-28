package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Plans the rain of a season around its events. The same input always gives the same rain, like the events.
 *
 * <p>There is no limit and no setting for it. In longer seasons it rains more often, so its share of the time stays the
 * same.
 */
public final class RainPlanner {
    private static final long TICKS_PER_MINUTE = 1_200;

    /** Dry time between rain and whatever rained before, so that the weather does not flicker. */
    private static final long GAP = 5 * TICKS_PER_MINUTE;

    private RainPlanner() {}

    /** @param season the events, which stay as they are */
    public static List<RainSpell> plan(long worldSeed, String dimension, SeasonSchedule season) {
        return switch (Season.ofIndex(season.seasonIndex())) {
            case SPRING -> plan(worldSeed, dimension, season, 5, 7, 6, 12);
            case SUMMER -> plan(worldSeed, dimension, season, 1, 3, 3, 7);
            case FALL -> plan(worldSeed, dimension, season, 3, 4, 12, 20);
            case WINTER -> List.of();
        };
    }

    private static List<RainSpell> plan(
            long worldSeed,
            String dimension,
            SeasonSchedule season,
            int least,
            int most,
            int leastMinutes,
            int mostMinutes) {
        Randomness random = new Randomness(worldSeed + "|" + dimension + "|" + season.seasonIndex() + "|rain");
        // Times without rain, in the order of their start: an event with its warning, or other rain, each with the gap.
        List<long[]> taken = new ArrayList<>();
        taken.add(new long[] {season.start(), season.start() + GAP});
        for (PlannedEvent event : season.events()) {
            taken.add(new long[] {event.warning(), event.end() + GAP});
        }

        // The numbers are for a season of 12 days. A part of a spell becomes a chance.
        long parts = (least + random.next(most - least + 1)) * season.seasonLength();
        long count = parts / WeatherEvent.USUAL_SEASON
                + (random.next(WeatherEvent.USUAL_SEASON) < parts % WeatherEvent.USUAL_SEASON ? 1 : 0);
        List<RainSpell> rain = new ArrayList<>();
        for (; count > 0; count--) {
            long duration = leastMinutes * TICKS_PER_MINUTE
                    + random.next((mostMinutes - leastMinutes) * TICKS_PER_MINUTE + 1);
            // Only matters in a season of one day.
            duration = Math.min(duration, season.end() - season.start() - GAP);
            long start = random.pick(free(taken, season, duration));
            if (start >= 0) {
                rain.add(new RainSpell(start, start + duration));
                taken.add(new long[] {start - GAP, start + duration + GAP});
                taken.sort(Comparator.comparingLong(range -> range[0]));
            }
        }
        rain.sort(Comparator.comparingLong(RainSpell::start));
        return rain;
    }

    /** Every start with enough room. Ranges that are taken can overlap. */
    private static List<long[]> free(List<long[]> taken, SeasonSchedule season, long duration) {
        List<long[]> free = new ArrayList<>();
        long from = season.start();
        for (long[] range : taken) {
            SeasonPlanner.addRange(free, from, range[0] - duration);
            from = Math.max(from, range[1]);
        }
        SeasonPlanner.addRange(free, from, season.end() - duration);
        return free;
    }
}
