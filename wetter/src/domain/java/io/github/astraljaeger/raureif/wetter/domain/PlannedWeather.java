package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The weather as it is planned from the seed, for times that nobody has written down. It takes every rain and
 * thunderstorm as planned and every night at its usual time. Before the world was created, the weather of its first year
 * repeats.
 */
public final class PlannedWeather implements PastWeather {
    private static final long DAY = SeasonSchedule.TICKS_PER_DAY;

    /** Night for the temperature, as long as nobody sleeps. */
    private static final long NIGHT_START = 13_000;

    private static final long NIGHT_END = 23_000;

    private static final long YEAR = Season.values().length;

    private final long worldSeed;
    private final String dimension;
    private final int seasonLength;
    private final int warningTicks;
    private final ToIntFunction<WeatherEvent> maximum;

    /** Start and end of everything wet in a season, in ticks since its start. By the index of the season. */
    private final Map<Long, List<long[]>> seasons = new HashMap<>();

    /** The same as for {@link SeasonPlanner#plan}. */
    public PlannedWeather(
            long worldSeed,
            String dimension,
            int seasonLength,
            int warningTicks,
            ToIntFunction<WeatherEvent> maximum) {
        this.worldSeed = worldSeed;
        this.dimension = dimension;
        this.seasonLength = seasonLength;
        this.warningTicks = warningTicks;
        this.maximum = maximum;
    }

    @Override
    public void visit(long from, long to, Visitor visitor) {
        long length = seasonLength * DAY;
        for (long time = from; time < to; ) {
            long index = Math.floorDiv(time, length);
            long start = index * length;
            long inSeason = time - start;
            long inDay = Math.floorMod(time, DAY);
            boolean night = inDay >= NIGHT_START && inDay < NIGHT_END;
            long next = Math.min(
                    start + length, time - inDay + (night ? NIGHT_END : inDay < NIGHT_START ? NIGHT_START : DAY));
            boolean wet = false;
            for (long[] spell : wet(index)) {
                if (spell[1] > inSeason) {
                    wet = spell[0] <= inSeason;
                    next = Math.min(next, start + spell[wet ? 1 : 0]);
                    break;
                }
            }
            next = Math.min(next, to);
            visitor.accept(time, next, night, wet);
            time = next;
        }
    }

    private List<long[]> wet(long index) {
        return seasons.computeIfAbsent(index < 0 ? Math.floorMod(index, YEAR) : index, this::plan);
    }

    private List<long[]> plan(long index) {
        SeasonSchedule season =
                SeasonPlanner.plan(worldSeed, dimension, index, seasonLength, warningTicks, maximum);
        List<long[]> wet = new ArrayList<>();
        for (RainSpell spell : RainPlanner.plan(worldSeed, dimension, season)) {
            wet.add(new long[] {spell.start() - season.start(), spell.end() - season.start()});
        }
        for (PlannedEvent event : season.events()) {
            if (event.type().sky().isRaining()) {
                wet.add(new long[] {event.start() - season.start(), event.end() - season.start()});
            }
        }
        wet.sort(Comparator.comparingLong(spell -> spell[0]));
        return wet;
    }
}
