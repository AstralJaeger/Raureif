package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The weather as it is planned from the seed, for times that nobody has written down. It takes every rain, thunderstorm
 * and blizzard as planned and every night at its usual time. Before the first spring, the weather of the first year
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
    private final long calendarStart;
    private final int warningTicks;
    private final ToIntFunction<WeatherEvent> maximum;

    /** Something wet, in ticks since the start of its season. */
    private record Spell(long start, long end, Falling falling) {}

    /** By the index of the season, in the order of their start. */
    private final Map<Long, List<Spell>> seasons = new HashMap<>();

    /** The same as for {@link SeasonPlanner#plan}. */
    public PlannedWeather(
            long worldSeed,
            String dimension,
            int seasonLength,
            long calendarStart,
            int warningTicks,
            ToIntFunction<WeatherEvent> maximum) {
        this.worldSeed = worldSeed;
        this.dimension = dimension;
        this.seasonLength = seasonLength;
        this.calendarStart = calendarStart;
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
            Falling falling = Falling.NOTHING;
            for (Spell spell : wet(index)) {
                if (spell.end() > inSeason) {
                    boolean now = spell.start() <= inSeason;
                    falling = now ? spell.falling() : Falling.NOTHING;
                    next = Math.min(next, start + (now ? spell.end() : spell.start()));
                    break;
                }
            }
            next = Math.min(next, to);
            visitor.accept(time, next, night, falling);
            time = next;
        }
    }

    private List<Spell> wet(long index) {
        return seasons.computeIfAbsent(index < 0 ? Math.floorMod(index, YEAR) : index, this::plan);
    }

    private List<Spell> plan(long index) {
        SeasonSchedule season =
                SeasonPlanner.plan(worldSeed, dimension, index, seasonLength, calendarStart, warningTicks, maximum);
        List<Spell> wet = new ArrayList<>();
        for (RainSpell spell : RainPlanner.plan(worldSeed, dimension, season)) {
            wet.add(new Spell(spell.start() - season.start(), spell.end() - season.start(), Falling.USUAL));
        }
        for (PlannedEvent event : season.events()) {
            Falling falling = event.type().sky().falling();
            if (falling != Falling.NOTHING) {
                wet.add(new Spell(event.start() - season.start(), event.end() - season.start(), falling));
            }
        }
        wet.sort(Comparator.comparingLong(Spell::start));
        return wet;
    }
}
