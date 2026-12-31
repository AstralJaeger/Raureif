package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Compares the calculated chances with many columns that really get their random turns, one after the other. */
class AbsenceTest {
    private static final long DAY = 24_000;
    private static final int LENGTH = 36;
    private static final int YEAR = 4 * LENGTH;
    private static final float NIGHT = -6;
    private static final double USUAL = 1.0 / SnowCover.TICKS_PER_TURN;

    /** Columns for each number. The standard error of a share is then 0.009 at most. */
    private static final int COLUMNS = 3_000;

    private static final double TOLERANCE = 0.035;

    /** The curve is slow, and the turns need it millions of times. It changes by less than 0.003 degrees in a step. */
    private static final int CURVE_STEP = 100;

    private static final float[] CURVE = new float[(int) (3 * YEAR * DAY / CURVE_STEP)];

    static {
        for (int i = 0; i < CURVE.length; i++) {
            CURVE[i] = curve((long) i * CURVE_STEP + CURVE_STEP / 2);
        }
    }

    @ParameterizedTest
    @CsvSource({
        // average of the biome, first day, days, limit
        "11, 111, 0.05, 4", // minutes
        "11, 111, 0.25, 4", // between two looks at distant chunks
        "11, 113, 1, 4",
        "11, 108, 10, 4", // the first snow in plains
        "11, 120, 24, 4", // midwinter to spring
        "11, 144, 4, 4", // it melts, with cold nights
        "11, 100, 80, 4", // all of the winter
        "11, 126, 72, 4", // winter to summer
        "0, 80, 15, 4",
        "0, 160, 10, 4",
        "-5, 40, 60, 4",
        "-5, 72, 20, 7",
        "-19, 10, 60, 4", // it never melts
        "5, 130, 30, 1"
    })
    void sameAsRealTurns(float average, int firstDay, double days, int limit) {
        long from = (YEAR + firstDay) * DAY + 5_000;
        long to = from + (long) (days * DAY);
        PlannedWeather weather = weather(42);
        SnowOdds odds = new Absence(weather, AbsenceTest::curve, NIGHT, USUAL).snow(from, to, average, true, limit);
        List<Part> parts = new ArrayList<>();
        weather.visit(from, to, (start, end, night, falling) -> parts.add(new Part(start, end, night, falling)));
        SplittableRandom random = new SplittableRandom(1);
        for (int before = 0; before <= limit; before++) {
            int[] after = new int[limit + 1];
            for (int column = 0; column < COLUMNS; column++) {
                after[turns(before, parts, average, limit, random)]++;
            }
            double sum = 0;
            for (int layers = 0; layers <= limit; layers++) {
                double chance = odds.chance(before, layers);
                assertEquals(after[layers] / (double) COLUMNS, chance, TOLERANCE, before + " to " + layers + " layers");
                sum += chance;
            }
            assertEquals(1, sum, 1e-9);
        }
    }

    private record Part(long start, long end, boolean night, Falling falling) {}

    private static int turns(int layers, List<Part> parts, float average, int limit, SplittableRandom random) {
        for (Part part : parts) {
            double time = part.start();
            while (true) {
                // Turns have no memory, so each part can begin with a new wait.
                time -= Math.log(1 - random.nextDouble()) * SnowCover.TICKS_PER_TURN;
                if (time >= part.end()) {
                    break;
                }
                if (layers == 0 && part.falling() == Falling.NOTHING) {
                    break; // nothing falls and nothing melts until the next part
                }
                float temperature = average
                        + CURVE[(int) (time / CURVE_STEP)]
                        + (part.night() ? NIGHT : 0)
                        + (part.falling() == Falling.HEAVY ? WeatherEvent.COLD : 0);
                layers = SnowCover.next(layers, limit, temperature, part.falling(), (float) random.nextDouble());
            }
        }
        return layers;
    }

    /** Neighbours that were left at different times must look the same in the end. */
    @ParameterizedTest
    @CsvSource({"11, 125", "11, 145", "0, 110", "-5, 170", "-19, 60"})
    void wayDoesNotMatter(float average, int day) {
        long to = (2 * YEAR + day) * DAY;
        Absence absence = new Absence(weather(7), AbsenceTest::curve, NIGHT, USUAL);
        SnowOdds year = absence.snow(to - 144 * DAY, to, average, true, 4);
        for (long middle : new long[] {to - 100 * DAY - 777, to - 20 * DAY, to - 3 * DAY, to - 1_234}) {
            SnowOdds first = absence.snow(to - 144 * DAY, middle, average, true, 4);
            SnowOdds second = absence.snow(middle, to, average, true, 4);
            for (int layers = 0; layers <= 4; layers++) {
                double chance = 0;
                for (int between = 0; between <= 4; between++) {
                    chance += first.chance(0, between) * second.chance(between, layers);
                }
                assertEquals(year.chance(0, layers), chance, 0.002, layers + " layers");
            }
        }
    }

    /** After a year, nobody can see any more what was there before, also with other lengths of the seasons. */
    @ParameterizedTest
    @CsvSource({"11, 125", "11, 160", "0, 100", "0, 20", "-5, 90", "-19, 30"})
    void longAbsenceForgetsTheStart(float average, int day) {
        long to = (YEAR + day) * DAY;
        SnowOdds odds = new Absence(weather(3), AbsenceTest::curve, NIGHT, USUAL)
                .snow(to - WeatherLog.DAYS * DAY, to, average, true, 4);
        for (int layers = 0; layers <= 4; layers++) {
            assertEquals(odds.chance(0, layers), odds.chance(4, layers), 0.001);
        }
    }

    @Test
    void coveredGroundOnlyMelts() {
        long from = (YEAR + 110) * DAY;
        Absence absence = new Absence(weather(42), AbsenceTest::curve, NIGHT, USUAL);
        SnowOdds winter = absence.snow(from, from + 25 * DAY, 11, false, 4);
        assertEquals(1, winter.chance(0, 0), 1e-9);
        SnowOdds summer = absence.snow(from, from + 80 * DAY, 11, false, 4);
        assertEquals(1, summer.chance(4, 0), 1e-6);
    }

    /** With faster random ticks everything goes faster, and at 0 it stands still. */
    @Test
    void followsTheSpeedOfRandomTicks() {
        long from = (YEAR + 150) * DAY;
        Absence still = new Absence(weather(42), AbsenceTest::curve, NIGHT, 0);
        assertEquals(1, still.snow(from, from + 90 * DAY, 11, true, 4).chance(3, 3));
        SnowOdds slow = new Absence(weather(42), AbsenceTest::curve, NIGHT, USUAL).snow(from, from + 500, 20, true, 4);
        SnowOdds fast =
                new Absence(weather(42), AbsenceTest::curve, NIGHT, 1_000 * USUAL).snow(from, from + 500, 20, true, 4);
        assertTrue(slow.chance(4, 4) > 0.8 && fast.chance(4, 0) > 0.999, "fast: " + fast.chance(4, 0));
    }

    @Test
    void drawFollowsTheChances() {
        SnowOdds odds = new SnowOdds(4);
        odds.pass(3, -5, Falling.USUAL);
        Random random = new Random(5);
        int[] drawn = new int[5];
        for (int i = 0; i < 100_000; i++) {
            drawn[odds.draw(0, random.nextFloat())]++;
        }
        for (int layers = 0; layers <= 4; layers++) {
            assertEquals(odds.chance(0, layers), drawn[layers] / 100_000.0, 0.006, layers + " layers");
        }
        assertEquals(0, odds.draw(0, 0f));
        assertEquals(4, odds.draw(4, Math.nextDown(1f)));
        assertEquals(6, odds.draw(6, 0.5f), "deeper snow is from a player");
    }

    /** The chance that a block of ice has thawed, against real turns. */
    @ParameterizedTest
    @CsvSource({"11, 142, 0.5, false", "11, 143, 1, false", "11, 144, 2, false", "11, 200, 0.1, false", "0, 153, 1, true", "0, 150, 0.5, true"})
    void iceThawsLikeInRealTurns(float average, int firstDay, double days, boolean flowing) {
        long from = (YEAR + firstDay) * DAY;
        long to = from + (long) (days * DAY);
        double chance = new Absence(weather(1), AbsenceTest::curve, NIGHT, USUAL).thawed(from, to, average, flowing);
        Random random = new Random(2);
        int thawed = 0;
        for (int column = 0; column < COLUMNS; column++) {
            boolean ice = true;
            for (double time = from; ice; ) {
                time -= Math.log(1 - random.nextDouble()) * SnowCover.TICKS_PER_TURN;
                if (time >= to) {
                    break;
                }
                ice = !IceCover.thaws(average + curve((long) time), flowing, random.nextFloat());
            }
            thawed += ice ? 0 : 1;
        }
        assertEquals(thawed / (double) COLUMNS, chance, TOLERANCE);
    }

    @Test
    void frostCountsFromItsBeginning() {
        Absence absence = new Absence(weather(1), AbsenceTest::curve, NIGHT, USUAL);
        long far = 0;
        // Plains cross 0 degrees 32.3 days after the middle of fall, on day 114.3 of the year.
        long frost = (long) ((YEAR + 18 + 72 + 23.09) * DAY);
        assertEquals(0, absence.turnsInFrost(far, frost - DAY, 11, false));
        assertEquals(2 * DAY * USUAL, absence.turnsInFrost(far, frost + 2 * DAY, 11, false), 1.6);
        assertEquals(Absence.MOST_TURNS, absence.turnsInFrost(far, frost + 20 * DAY, 11, false));
        assertEquals(DAY * USUAL, absence.turnsInFrost(frost + 9 * DAY, frost + 10 * DAY, 11, false), 0.01, "away");
        // Streams never freeze in plains, and wait for three days elsewhere.
        assertEquals(0, absence.turnsInFrost(far, (YEAR + 126) * DAY, 11, true));
        long hardFrost = (long) ((YEAR + 18 + 72 + 9.05) * DAY);
        assertEquals(0, absence.turnsInFrost(far, hardFrost + 2 * DAY, 0, true));
        assertEquals(2 * DAY * USUAL, absence.turnsInFrost(far, hardFrost + 5 * DAY, 0, true), 1.6);
    }

    /** The plan for unknown times is the same as the one that the seasons really follow, whenever the world has started. */
    @ParameterizedTest
    @ValueSource(longs = {0, LENGTH / 2 * DAY, 3 * LENGTH * DAY})
    void plannedWeatherIsThePlan(long calendarStart) {
        long worldSeed = 42;
        for (int index = 0; index < 8; index++) {
            SeasonSchedule events = SeasonPlanner.plan(
                    worldSeed, "minecraft:overworld", index, LENGTH, calendarStart, 2_400, WeatherEvent::defaultMaximum);
            SeasonSchedule season = events.withRain(RainPlanner.plan(worldSeed, "minecraft:overworld", events));
            long[] next = {season.start()};
            weather(worldSeed, calendarStart).visit(season.start(), season.end(), (from, to, night, falling) -> {
                assertEquals(next[0], from);
                assertTrue(to > from);
                next[0] = to;
                for (long time : new long[] {from, (from + to) / 2, to - 1}) {
                    Set<WeatherEvent> now = season.events().stream()
                            .filter(event -> event.start() <= time && time < event.end())
                            .map(PlannedEvent::type)
                            .collect(Collectors.toSet());
                    boolean rain = season.rain().stream().anyMatch(spell -> spell.covers(time));
                    boolean storm = now.contains(WeatherEvent.THUNDERSTORM) || now.contains(WeatherEvent.HAIL);
                    Falling expected = now.contains(WeatherEvent.BLIZZARD)
                            ? Falling.HEAVY
                            : storm || rain ? Falling.USUAL : Falling.NOTHING;
                    assertEquals(expected, falling, "at " + time);
                    assertEquals(time % DAY >= 13_000 && time % DAY < 23_000, night, "night at " + time);
                }
            });
            assertEquals(season.end(), next[0]);
        }
    }

    /** New chunks in a new world also need a past. */
    @Test
    void thereWasWeatherBeforeTheWorld() {
        long[] wet = new long[1];
        long[] next = {-YEAR * DAY - 50};
        weather(42).visit(next[0], 10, (from, to, night, falling) -> {
            assertEquals(next[0], from);
            next[0] = to;
            wet[0] += falling != Falling.NOTHING ? to - from : 0;
        });
        assertEquals(10, next[0]);
        assertEquals(0.24, wet[0] / (double) (YEAR * DAY), 0.05);
    }

    @ParameterizedTest
    @CsvSource({
        "5, true, 10", "20, true, 10", "35, true, 5", "41, true, 3", "48, true, 0.66", "50, true, 0.5", "200, true, 0.5",
        "5, false, 2", "44, false, 2", "47, false, 1", "60, false, 0.5"
    })
    void slowServerGetsLessWork(double averageTick, boolean hasTimeLeft, double expected) {
        assertEquals(expected, CatchUpTime.perTick((long) (averageTick * 1e6), hasTimeLeft) / 1e6, 0.01);
    }

    /** Not more in all dimensions together than one of them could have. */
    @Test
    void dimensionsShareTheTime() {
        CatchUpTime time = new CatchUpTime();
        long fast = 5_000_000;
        assertEquals(CatchUpTime.MOST / 3, time.share(1, fast, true, 2));
        time.use(CatchUpTime.MOST / 3);
        assertEquals(CatchUpTime.MOST / 3, time.share(1, fast, true, 1), 1);
        time.use(1_000_000);
        long rest = CatchUpTime.MOST - CatchUpTime.MOST / 3 - 1_000_000;
        assertEquals(rest, time.share(1, fast, true, 0), "what the others have left");
        assertEquals(CatchUpTime.USUAL, time.share(1, fast, false, 0), "the tick has become slow");
        time.use(3_000_000);
        assertEquals(0, time.share(1, fast, true, 0), "used up");
        assertEquals(CatchUpTime.MOST - 1_000_000, time.share(2, fast, true, 0), "next tick, without what was too much");
        assertEquals(CatchUpTime.MOST, time.share(3, fast, true, 0), "nothing was used");
        time.use(5 * CatchUpTime.MOST);
        assertEquals(0, time.share(4, fast, true, 0), "after a chunk that took very long");
        assertEquals(CatchUpTime.MOST, time.share(5, fast, true, 0), "but not for ever");
        time.use(5 * CatchUpTime.MOST);
        assertEquals(CatchUpTime.MOST, time.share(7, fast, true, 0), "after a tick without work");
    }

    /** With a clock of its own: each chunk takes 3 ms, and the rest of the tick as long as given. */
    @ParameterizedTest
    @CsvSource({"5, 10", "45, 1.67", "55, 0.5", "200, 0.5"})
    void averageStaysRightAlthoughChunksTakeLonger(double tickLength, double expected) {
        CatchUpTime time = new CatchUpTime();
        double spent = 0;
        int ticks = 3_000;
        for (int tick = 0; tick < ticks; tick++) {
            long share = time.share(tick, (long) (tickLength * 1e6), true, 0);
            for (long used = 0; used < share; used += 3_000_000) {
                time.use(3_000_000);
                spent += 3;
            }
        }
        assertEquals(expected, spent / ticks, 0.1 * expected);
    }

    private static PlannedWeather weather(long seed) {
        return weather(seed, 0);
    }

    private static PlannedWeather weather(long seed, long calendarStart) {
        return new PlannedWeather(
                seed, "minecraft:overworld", LENGTH, calendarStart, 2_400, WeatherEvent::defaultMaximum);
    }

    /** Difference to the yearly average, as in Kern. */
    private static float curve(long time) {
        return (float) (13 * Math.cos(2 * Math.PI * (time / (double) DAY / YEAR - 0.375)));
    }
}
