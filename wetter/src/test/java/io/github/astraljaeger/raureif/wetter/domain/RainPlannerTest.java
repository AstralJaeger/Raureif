package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the rules for many worlds. They are written down here again, so a wrong number in the code is noticed. */
class RainPlannerTest {
    private static final long DAY = 24_000;
    private static final int MINUTE = 1_200;
    private static final int WARNING = 2 * MINUTE;
    private static final String OVERWORLD = "minecraft:overworld";

    /** Season length and number of worlds. Long seasons have hundreds of spells each. */
    private static final int[][] LENGTHS = {
        {1, 2_000}, {2, 2_000}, {3, 2_000}, {4, 1_000}, {6, 1_000}, {11, 1_000}, {12, 5_000}, {13, 1_000}, {48, 200},
        {365, 20}, {1000, 5}
    };

    @Test
    void rainKeepsItsDistances() {
        forManyYears((seasons, length) -> {
            for (SeasonSchedule season : seasons) {
                long free = season.start() + 5 * MINUTE;
                for (RainSpell spell : season.rain()) {
                    assertTrue(spell.start() >= free, () -> "too close to the rain before: " + season.rain());
                    assertTrue(spell.end() <= season.end(), () -> "after the season: " + season.rain());
                    for (PlannedEvent event : season.events()) {
                        assertTrue(
                                spell.end() <= event.warning() || spell.start() >= event.end() + 5 * MINUTE,
                                () -> spell + " is too close to " + event);
                    }
                    free = spell.end() + 5 * MINUTE;
                }
            }
        });
    }

    /** Also from a thunderstorm to rain, and from one season to the next. */
    @Test
    void skyNeverChangesTwiceInAShortTime() {
        forManyYears((seasons, length) -> {
            List<long[]> wet = new ArrayList<>();
            for (SeasonSchedule season : seasons) {
                season.rain().forEach(spell -> wet.add(new long[] {spell.start(), spell.end()}));
                season.events().stream()
                        .filter(event -> event.type() == WeatherEvent.THUNDERSTORM)
                        .forEach(event -> wet.add(new long[] {event.start(), event.end()}));
            }
            wet.sort(Comparator.comparingLong(time -> time[0]));
            for (int i = 0; i < wet.size(); i++) {
                assertTrue(wet.get(i)[1] - wet.get(i)[0] >= 3 * MINUTE, "rain is too short");
                assertTrue(i == 0 || wet.get(i)[0] - wet.get(i - 1)[1] >= WARNING, "dry time is too short");
            }
        });
    }

    @Test
    void numbersAndDurationsStayWithinTheirLimits() {
        forManyYears((seasons, length) -> {
            for (int i = 0; i < seasons.size(); i++) {
                int[] limits = // spells per 12 days, minutes
                        switch (i % 4) {
                            case 0 -> new int[] {5, 7, 6, 12};
                            case 1 -> new int[] {1, 3, 3, 7};
                            case 2 -> new int[] {3, 4, 12, 20};
                            default -> new int[] {0, 0, 0, 0};
                        };
                List<RainSpell> rain = seasons.get(i).rain();
                assertTrue(rain.size() <= Math.ceil(limits[1] * length / 12.0), () -> "too many: " + rain);
                for (RainSpell spell : rain) {
                    long ticks = spell.end() - spell.start();
                    assertTrue(ticks >= limits[2] * MINUTE && ticks <= limits[3] * MINUTE, () -> "duration: " + spell);
                }
            }
        });
    }

    /** The table in the README. The limits are at least five standard errors, and the seeds are always the same. */
    @ParameterizedTest
    @CsvSource({
        "0, 0.225, 0.225, 6, 5, 7", // spring
        "1, 0.041, 0.104, 2, 1, 3", // summer
        "2, 0.234, 0.281, 3.5, 3, 4", // fall
        "3, 0, 0, 0, 0, 0", // winter
    })
    void rainIsAsFrequentAsPromised(int season, double rain, double withStorms, double spells, int least, int most) {
        int worlds = 20_000;
        double rainTicks = 0;
        double stormTicks = 0;
        double number = 0;
        int fewest = Integer.MAX_VALUE;
        int greatest = 0;
        for (int seed = 0; seed < worlds; seed++) {
            SeasonSchedule plan = plan(seed, 4 + season, 12);
            rainTicks += ticks(plan.rain());
            number += plan.rain().size();
            fewest = Math.min(fewest, plan.rain().size());
            greatest = Math.max(greatest, plan.rain().size());
            for (PlannedEvent event : plan.events()) {
                stormTicks += event.type() == WeatherEvent.THUNDERSTORM ? event.end() - event.start() : 0;
            }
        }
        double all = worlds * 12.0 * DAY;
        assertEquals(rain, rainTicks / all, 0.003, "share of rain");
        assertEquals(withStorms, (rainTicks + stormTicks) / all, 0.004, "share with thunderstorms");
        assertEquals(spells, number / worlds, 0.04, "spells");
        assertEquals(least, fewest);
        assertEquals(most, greatest);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 6, 11, 13, 30, 200, 1000})
    void shareOfRainDoesNotDependOnTheSeasonLength(int length) {
        double[] expected = {0.225, 0.041, 0.234};
        // About the same number of days for each length.
        int worlds = Math.max(8, 60_000 / length);
        for (int season = 0; season < 3; season++) {
            double ticks = 0;
            for (int seed = 0; seed < worlds; seed++) {
                ticks += ticks(plan(seed, 4 + season, length).rain());
            }
            double share = ticks / (worlds * length * (double) DAY);
            // The long rains of fall do not always fit into such a short season, next to its frost.
            double missing = length <= 2 && season == 2 ? 0.08 : 0.02;
            assertTrue(
                    share > expected[season] - missing && share < expected[season] + 0.02,
                    "season " + season + ": " + share);
        }
    }

    /** Rain comes at any time of the season, at every time of the day. */
    @Test
    void rainIsSpreadOverTheSeason() {
        int worlds = 20_000;
        double[] days = new double[12];
        double[] hours = new double[4];
        double all = 0;
        for (int seed = 0; seed < worlds; seed++) {
            SeasonSchedule plan = plan(seed, 4, 12);
            for (RainSpell spell : plan.rain()) {
                long middle = (spell.start() + spell.end()) / 2 - plan.start();
                days[(int) (middle / DAY)]++;
                hours[(int) (middle % DAY / (DAY / 4))]++;
                all++;
            }
        }
        for (int day = 0; day < 12; day++) {
            // Fewer on the days of the late frost, because it stays dry then, and after the dry start of the season.
            double least = day >= 3 && day <= 5 ? 0.03 : 0.06;
            double share = days[day] / all;
            assertTrue(share > least && share < 0.13, "share of day " + (day + 1) + ": " + share);
        }
        for (double number : hours) {
            // Not quite even, because each season starts and ends at the same time of its day.
            assertEquals(0.25, number / all, 0.03, "share of a quarter of the day");
        }
    }

    @Test
    void rainDependsOnWorldDimensionAndYear() {
        String rain = describe(plan(42, 4, 12), 4);
        assertEquals(rain, describe(plan(42, 4, 12), 4));
        assertNotEquals(rain, describe(plan(43, 4, 12), 4));
        assertNotEquals(rain, describe(plan(42, 8, 12), 8));
        SeasonSchedule dry = plan(42, 4, 12).withRain(List.of());
        assertNotEquals(rain, describe(dry.withRain(RainPlanner.plan(42, "other:world", dry)), 4));
        assertEquals(rain, describe(dry.withRain(RainPlanner.plan(42, OVERWORLD, dry)), 4));
    }

    /** One world over many years must be as varied as many worlds. */
    @Test
    void yearsOfOneWorldAreIndependent() {
        int years = 20_000;
        double sum = 0;
        double squares = 0;
        double products = 0;
        double before = 0;
        for (int year = 0; year < years; year++) {
            double share = ticks(plan(42, 4L * year, 12).rain()) / (12.0 * DAY) - 0.225;
            sum += share;
            squares += share * share;
            products += share * before;
            before = share;
        }
        assertEquals(0, sum / years, 0.003, "average");
        assertEquals(0, products / squares, 0.04, "correlation with the year before");
    }

    /** Calculated with a second implementation in another language, as in {@link SeasonPlannerTest}. */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "0 | 12 | 61754-75339 91134-99681 153953-161997 177491-187499 218056-225928 247760-259878",
                "1 | 12 | 365087-368998 469774-477695",
                "2 | 12 | 659817-678917 687405-707010 801484-819291 828351-847642",
                "3 | 12 | ''",
                "4 | 12 | 1175537-1184023 1241829-1250120 1308291-1320960 1338921-1349900 1378483-1389142",
                "2 | 3 | 151221-170512",
            })
    void knownRain(int season, int length, String expected) {
        assertEquals(
                expected,
                plan(42, season, length).rain().stream()
                        .map(spell -> spell.start() + "-" + spell.end())
                        .collect(Collectors.joining(" ")));
    }

    private interface YearCheck {
        void check(List<SeasonSchedule> seasons, int length);
    }

    /** Five seasons from the first and from a late year, with the usual events and with as many as possible. */
    private static void forManyYears(YearCheck check) {
        for (int[] entry : LENGTHS) {
            for (int seed = 0; seed < entry[1]; seed++) {
                for (long first : new long[] {0, 4_000_000}) {
                    boolean busy = seed % 4 == 3;
                    List<SeasonSchedule> seasons = new ArrayList<>();
                    for (int season = 0; season < 5; season++) {
                        SeasonSchedule events = SeasonPlanner.plan(
                                seed,
                                OVERWORLD,
                                first + season,
                                entry[0],
                                WARNING,
                                type -> busy && !type.isFrost() ? 10 : type.defaultMaximum());
                        seasons.add(events.withRain(RainPlanner.plan(seed, OVERWORLD, events)));
                    }
                    check.check(seasons, entry[0]);
                }
            }
        }
    }

    private static SeasonSchedule plan(long seed, long season, int length) {
        SeasonSchedule events =
                SeasonPlanner.plan(seed, OVERWORLD, season, length, WARNING, WeatherEvent::defaultMaximum);
        return events.withRain(RainPlanner.plan(seed, OVERWORLD, events));
    }

    private static long ticks(List<RainSpell> rain) {
        return rain.stream().mapToLong(spell -> spell.end() - spell.start()).sum();
    }

    /** Relative to the start of the season. */
    private static String describe(SeasonSchedule plan, long season) {
        return plan.rain().stream()
                .map(spell -> String.valueOf(spell.start() - season * 12 * DAY))
                .collect(Collectors.joining(" "));
    }
}
