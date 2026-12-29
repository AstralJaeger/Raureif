package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SnowCoverTest {
    private static final int DAY = 24_000;
    private static final int LENGTH = 36;
    private static final int YEAR = 4 * LENGTH;

    @Test
    void oneTurnChangesOneLayerAtMost() {
        Random random = new Random(1);
        for (int limit = 1; limit <= SnowCover.MOST_LAYERS; limit++) {
            for (int layers = 0; layers <= 8; layers++) {
                for (float temperature : new float[] {-40, 0, 0.01f, 3, 60}) {
                    for (Falling falling : Falling.values()) {
                        for (int i = 0; i < 50; i++) {
                            int next = SnowCover.next(layers, limit, temperature, falling, random.nextFloat());
                            assertTrue(Math.abs(next - layers) <= 1);
                            assertTrue(next >= 0 && next <= Math.max(layers, limit), "above the limit");
                            assertTrue(next >= layers || temperature > 0, "melts at " + temperature);
                            assertTrue(
                                    next <= layers || falling != Falling.NOTHING && temperature <= 0, "snow from nowhere");
                            assertTrue(layers <= limit || next == layers, "deeper snow is from a player");
                        }
                    }
                }
            }
        }
    }

    /** Average depth in the README. A blizzard is about twice as fast, and ends at the same limit. */
    @ParameterizedTest
    @CsvSource({"10, 1.4, 2.6", "15, 1.8, 3.4", "20, 2.2, 3.7"})
    void blizzardBringsMoreSnow(int minutes, double usual, double heavy) {
        for (Falling falling : List.of(Falling.USUAL, Falling.HEAVY)) {
            Random random = new Random(4);
            double sum = 0;
            for (int i = 0; i < 50_000; i++) {
                int layers = 0;
                for (double t = wait(random); t < minutes * 1_200; t += wait(random)) {
                    layers = SnowCover.next(layers, 4, -12, falling, random.nextFloat());
                }
                sum += layers;
            }
            assertEquals(falling == Falling.USUAL ? usual : heavy, sum / 50_000, 0.06, falling.name());
        }
    }

    /** Shares in percent of columns without snow, with 1, 2, and more layers after a snowfall. */
    @ParameterizedTest
    @CsvSource({"8, 9, 61, 23, 6", "12, 3, 51, 32, 14", "16, 1, 40, 35, 24"})
    void singleSnowfallIsVisible(int minutes, int none, int one, int two, int more) {
        Random random = new Random(2);
        int[] columns = new int[4];
        int number = 100_000;
        for (int i = 0; i < number; i++) {
            int layers = 0;
            for (double t = wait(random); t < minutes * 1_200; t += wait(random)) {
                layers = SnowCover.next(layers, 4, -3, Falling.USUAL, random.nextFloat());
            }
            columns[Math.min(layers, 3)]++;
        }
        int[] expected = {none, one, two, more};
        for (int i = 0; i < 4; i++) {
            assertEquals(expected[i], 100.0 * columns[i] / number, 1.1, i + " layers");
        }
    }

    @ParameterizedTest
    @CsvSource({"1, 91", "5, 18.2", "10, 13.7", "30, 13.7"})
    void fourLayersMeltGradually(float temperature, double minutes) {
        Random random = new Random(3);
        double ticks = 0;
        int number = 20_000;
        for (int i = 0; i < number; i++) {
            for (int layers = 4; layers > 0; ) {
                ticks += wait(random);
                layers = SnowCover.next(layers, 4, temperature, Falling.NOTHING, random.nextFloat());
            }
        }
        assertEquals(minutes, ticks / number / 1_200, minutes * 0.03);
    }

    /**
     * The table in the README, for many worlds with their own weather: the day from which at least half of the ground
     * stays white, and the days in spring or summer on which half and nearly all of it is clear again.
     */
    @ParameterizedTest
    @ValueSource(strings = {"PLAINS", "TAIGA", "SNOWY_PLAINS"})
    void yearlyCover(Place place) {
        Map<Mark, List<Integer>> days = new EnumMap<>(Mark.class);
        for (int seed = 0; seed < 40; seed++) {
            place.addYear(seed, days);
        }
        for (Mark mark : Mark.values()) {
            List<Integer> found = days.get(mark).stream().sorted().toList();
            assertEquals(place.expected[mark.ordinal()], found.get(found.size() / 2), 1, place + " " + mark + ": " + found);
        }
    }

    private enum Mark {
        WHITE,
        DEEP,
        HALF_CLEAR,
        CLEAR
    }

    private enum Place {
        // Day of the year from 0, counted on after its end.
        PLAINS(11, 110, 113, 146, 151),
        TAIGA(0, 89, 100, 168, 173),
        SNOWY_PLAINS(-5, 80, 89, 176, 181);

        private final float average;
        private final int[] expected;

        Place(float average, int... expected) {
            this.average = average;
            this.expected = expected;
        }

        void addYear(int seed, Map<Mark, List<Integer>> days) {
            Random random = new Random(seed);
            int[] columns = new int[400];
            Map<Mark, Integer> found = new EnumMap<>(Mark.class);
            record Spell(long start, long end, Falling falling) {}
            List<Spell> wet = new ArrayList<>();
            for (int index = 0; index < 7; index++) {
                SeasonSchedule season = SnowCoverTest.season(seed, index);
                season.rain().forEach(spell -> wet.add(new Spell(spell.start(), spell.end(), Falling.USUAL)));
                season.events().stream()
                        .filter(event -> event.type().sky().isRaining())
                        .forEach(event -> wet.add(
                                new Spell(event.start(), event.end(), event.type().sky().falling())));
            }
            // From the middle of the first summer, when nothing is white, to the end of the next one.
            for (int day = LENGTH + LENGTH / 2; day < YEAR + 2 * LENGTH; day++) {
                for (int time = 0; time < DAY; time += 1_000) {
                    long now = (long) day * DAY + time;
                    double year = 13 * Math.sin(2 * Math.PI * (now / (double) DAY - LENGTH / 2.0) / YEAR);
                    Falling falling = wet.stream()
                            .filter(spell -> spell.start() <= now && now < spell.end())
                            .map(Spell::falling)
                            .findAny()
                            .orElse(Falling.NOTHING);
                    float temperature = (float) (average
                            + year
                            - (time >= 13_000 && time < 23_000 ? 6 : 0)
                            + (falling == Falling.HEAVY ? WeatherEvent.COLD : 0));
                    for (int i = 0; i < columns.length; i++) {
                        if (random.nextInt(SnowCover.TICKS_PER_TURN) < 1_000) {
                            columns[i] = SnowCover.next(columns[i], 4, temperature, falling, random.nextFloat());
                        }
                    }
                }
                int white = 0;
                int layers = 0;
                for (int column : columns) {
                    white += column > 0 ? 1 : 0;
                    layers += column;
                }
                boolean melting = found.containsKey(Mark.DEEP);
                if (2 * white >= columns.length) {
                    found.putIfAbsent(Mark.WHITE, day);
                } else if (!melting) {
                    found.remove(Mark.WHITE); // only for good, not after a single cold night
                }
                if (layers >= 3.5 * columns.length) {
                    found.putIfAbsent(Mark.DEEP, day);
                }
                if (melting && 2 * white < columns.length) {
                    found.putIfAbsent(Mark.HALF_CLEAR, day);
                }
                if (melting && 50 * white < columns.length) {
                    found.putIfAbsent(Mark.CLEAR, day);
                }
            }
            for (Mark mark : Mark.values()) {
                days.computeIfAbsent(mark, key -> new ArrayList<>()).add(found.getOrDefault(mark, Integer.MAX_VALUE));
            }
        }
    }

    private static double wait(Random random) {
        return -Math.log(1 - random.nextDouble()) * SnowCover.TICKS_PER_TURN;
    }

    private static SeasonSchedule season(int seed, int index) {
        String dimension = "minecraft:overworld";
        SeasonSchedule events = SeasonPlanner.plan(seed, dimension, index, LENGTH, 0, 2_400, WeatherEvent::defaultMaximum);
        return events.withRain(RainPlanner.plan(seed, dimension, events));
    }
}
