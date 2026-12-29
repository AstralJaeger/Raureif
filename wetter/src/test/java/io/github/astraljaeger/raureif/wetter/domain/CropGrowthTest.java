package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropGrowthTest {
    private static final PlantClimate USUAL = PlantClimate.USUAL;
    private static final int DAYS = 36;

    /** Days per harvest at speed 1: 72 minutes of 20 per day. */
    private static final double HARVEST = 3.6;

    /** Wheat takes 72 minutes at 24 °C, the hottest day in plains. */
    @Test
    void speedIsOneInPlainsInTheMiddleOfSummer() {
        assertEquals(1f, outdoor(24f, 0.375), 1e-5f);
    }

    /**
     * Harvests of wheat in rows for each season of 36 days, without rain and events, calculated with a second
     * implementation in another language. The README has the numbers for the open sky.
     */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                // biome | yearly average | open sky | roof | roof and heat source
                "plains | 11 | 10.9 10.6 7.5 0 | 13.9 10.7 10.8 4.3 | 13.9 10.7 10.8 10",
                "forest | 9 | 9.4 11.6 6.5 0 | 13.1 11.6 10.5 1.2 | 13.5 11.6 10.9 10",
                "river, plains at y = 176 | 5 | 6.2 13.7 4.4 0 | 9.9 13.7 8.4 0 | 12.2 13.7 10.7 10",
                "plains at y = 160 | 6 | 7.0 13.2 4.9 0 | 10.9 13.2 9.0 0 | 12.6 13.2 10.8 10",
                "taiga | 0 | 1.4 14.8 1.0 0 | 5.3 14.8 5.2 0 | 10.1 14.8 10 10",
                "snowy plains | -5 | 0 3.6 0 0 | 2.6 10 2.6 0 | 10 10 10 10",
                "jungle | 14 | 12.9 9.1 8.9 0 | 14.4 10.2 10.7 9.0 | 14.4 10.2 10.7 10",
                "desert, savanna | 35 | 5.3 0 3.7 10.4 | 9.1 6.6 9.1 10.7 | 9.1 6.6 9.1 10.7",
                "frozen peaks | -19 | 0 0 0 0 | 0 0 0 0 | 10 10 10 10",
            })
    void harvestsPerSeason(String biome, float average, String open, String roof, String heated) {
        String[][] expected = {open.split(" "), roof.split(" "), heated.split(" ")};
        for (int season = 0; season < 4; season++) {
            double[] harvests = new double[3];
            int steps = 2_000;
            for (int i = 0; i < steps; i++) {
                double part = (season + (i + 0.5) / steps) / 4;
                float temperature = temperature(average, part);
                float outdoor = outdoor(temperature, part);
                float sheltered = CropGrowth.sheltered(USUAL, temperature, outdoor);
                harvests[0] += outdoor * DAYS / HARVEST / steps;
                harvests[1] += sheltered * DAYS / HARVEST / steps;
                harvests[2] += CropGrowth.heated(USUAL, temperature, sheltered) * DAYS / HARVEST / steps;
            }
            for (int place = 0; place < 3; place++) {
                assertEquals(
                        Double.parseDouble(expected[place][season]),
                        harvests[place],
                        0.06,
                        biome + ", season " + season + ", place " + place);
            }
        }
    }

    /** The dates in the README, at the start of a new world in plains. */
    @Test
    void firstWheatOfANewWorld() {
        assertEquals(15, dayOfFirstWheat(false), "under the open sky");
        assertEquals(4, dayOfFirstWheat(true), "below a roof");
        assertEquals(0f, outdoor(temperature(11, 8.9 / 144), 8.9 / 144), "day 9 of spring");
        assertTrue(outdoor(temperature(11, 9.1 / 144), 9.1 / 144) > 0, "day 10 of spring");
        assertTrue(outdoor(temperature(11, 98.9 / 144), 98.9 / 144) > 0, "day 27 of fall");
        assertEquals(0f, outdoor(temperature(11, 100.0 / 144), 100.0 / 144), "day 29 of fall");
    }

    private static int dayOfFirstWheat(boolean roof) {
        double grown = 0;
        double day = 0;
        while (grown < HARVEST) {
            double part = day / (4 * DAYS);
            float temperature = temperature(11, part);
            float outdoor = outdoor(temperature, part);
            grown += (roof ? CropGrowth.sheltered(USUAL, temperature, outdoor) : outdoor) / 100;
            day += 0.01;
        }
        return (int) day + 1;
    }

    @ParameterizedTest
    @CsvSource({"0, 1.141421", "0.125, 1.2", "0.375, 1", "0.625, 0.8", "0.875, 1", "1, 1.141421"})
    void seasonFactor(double partOfYear, float expected) {
        assertEquals(expected, CropGrowth.seasonFactor(partOfYear), 1e-5f);
    }

    @ParameterizedTest
    @CsvSource({
        // outside | roof | roof and heat source
        "-100, 0, 1", // colder than in any vanilla biome
        "-13, 0, 1", // taiga in the middle of winter
        "-3, 0, 1", // a roof alone starts to help here
        "-1, 0.375, 1",
        "2, 0.9375, 1",
        "6, 1, 1",
        "10, 1.5, 1.5", // never slower than under the open sky
        "14, 1.5, 1.5",
        "24, 1, 1",
        "30, 1, 1",
        "44, 0.725, 0.725", // heat does not help against heat
        "48, 0.625, 0.625", // desert in the middle of summer
        "72.9, 0.0025, 0.0025",
        "73, 0, 0",
        "100, 0, 0",
    })
    void shelterInColdAndHeat(float temperature, float roof, float heated) {
        float outdoor = outdoor(temperature, 0.375);
        float sheltered = CropGrowth.sheltered(USUAL, temperature, outdoor);
        assertEquals(roof, sheltered, 1e-4f, "roof");
        assertEquals(heated, CropGrowth.heated(USUAL, temperature, sheltered), 1e-4f, "roof and heat source");
    }

    @Test
    void protectionNeverSlowsDown() {
        for (PlantClimate plant : new PlantClimate[] {
            USUAL, new PlantClimate(-30, -20, -10, 0, 1), new PlantClimate(20, 40, 60, 90, 0.5f), PlantClimate.withBest(24, 34, 3)
        }) {
            for (float temperature = -120; temperature <= 120; temperature += 0.5f) {
                for (double part = 0; part < 1; part += 0.125) {
                    float outdoor = CropGrowth.outdoor(plant, temperature, CropGrowth.seasonFactor(part));
                    float sheltered = CropGrowth.sheltered(plant, temperature, outdoor);
                    float heated = CropGrowth.heated(plant, temperature, sheltered);
                    String place = plant + " at " + temperature;
                    assertTrue(outdoor >= 0 && sheltered >= outdoor && heated >= sheltered, place);
                    assertTrue(CropGrowth.inRain(outdoor) <= CropGrowth.fastest(plant) + 1e-5f, place);
                    assertTrue(heated <= CropGrowth.fastest(plant), place);
                    if (temperature < plant.bestFrom()) {
                        assertTrue(heated >= plant.speed(), "a heated roof must work in any cold: " + place);
                    }
                }
            }
        }
    }

    /** Attempts can only be rejected, so there must be room for the bonus at the default slowdown. */
    @Test
    void rainBonus() {
        assertEquals(1.25f, CropGrowth.inRain(1f));
        assertEquals(0.75f, CropGrowth.chance(CropGrowth.fastest(USUAL), 3f), 1e-5f);
    }

    /** Nether and End keep the speed they had before growth looked at the temperature. */
    @Test
    void withoutSeasonsOnlyThePlantCounts() {
        assertEquals(1f, CropGrowth.withoutSeasons(USUAL));
        assertEquals(0.5f, CropGrowth.withoutSeasons(PlantClimate.withBest(24, 34, 0.5f)));
    }

    @ParameterizedTest
    @CsvSource({
        "-50, HEATED_ROOF", "-3, HEATED_ROOF", "-2.9, ROOF", "2, ROOF", "6, ROOF", "6.1, NONE", "24, NONE", "43.9, NONE",
        "44, SHADE", "72.9, SHADE", "73, HOPELESS", "200, HOPELESS",
    })
    void remedy(float temperature, Remedy expected) {
        assertEquals(expected, Remedy.of(USUAL, temperature, true));
    }

    /** What a remedy promises must be true. */
    @Test
    void remediesWork() {
        for (float temperature = -120; temperature <= 120; temperature += 0.25f) {
            float outdoor = outdoor(temperature, 0.375);
            float sheltered = CropGrowth.sheltered(USUAL, temperature, outdoor);
            float heated = CropGrowth.heated(USUAL, temperature, sheltered);
            boolean fits =
                    switch (Remedy.of(USUAL, temperature, true)) {
                        case NONE -> outdoor > 0;
                        case ROOF, SHADE -> outdoor == 0 && sheltered > 0;
                        case HEATED_ROOF -> sheltered == 0 && heated > 0;
                        case HOPELESS -> heated == 0;
                    };
            assertTrue(fits, "at " + temperature);
        }
    }

    /** During a frost, a roof alone is as good as none against the cold, but still gives shade. */
    @Test
    void roofDoesNotKeepOutAFrost() {
        for (PlantClimate plant : new PlantClimate[] {USUAL, PlantClimate.withBest(24, 34, 3)}) {
            for (float temperature = -40; temperature <= 80; temperature += 0.25f) {
                float outdoor = CropGrowth.outdoor(plant, temperature, 1);
                float usual = CropGrowth.sheltered(plant, temperature, outdoor, true);
                float frost = CropGrowth.sheltered(plant, temperature, outdoor, false);
                assertEquals(CropGrowth.sheltered(plant, temperature, outdoor), usual);
                assertEquals(temperature < plant.bestFrom() ? outdoor : usual, frost, plant + " at " + temperature);
                assertEquals(
                        CropGrowth.heated(plant, temperature, usual),
                        CropGrowth.heated(plant, temperature, frost),
                        1e-6f,
                        "a heated roof is as good as ever: " + plant + " at " + temperature);
                Remedy remedy = Remedy.of(plant, temperature, false);
                boolean fits =
                        switch (remedy) {
                            case NONE -> outdoor > 0;
                            case ROOF -> false;
                            case HEATED_ROOF, SHADE, HOPELESS -> outdoor == 0
                                    && (frost > 0) == (remedy == Remedy.SHADE)
                                    && (temperature < plant.bestFrom()) == (remedy == Remedy.HEATED_ROOF);
                        };
                assertTrue(fits, remedy + " for " + plant + " at " + temperature);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "1, 1, 1", // vanilla speed
        "1.2, 1, 1", // not faster than vanilla
        "0.8, 1, 0.8",
        "100, 100, 1",
        "1, 100, 0.01",
    })
    void chanceIsLimitedToVanilla(float speed, float slowdown, float chance) {
        assertEquals(chance, CropGrowth.chance(speed, slowdown), 1e-6f);
    }

    private static float outdoor(float temperature, double partOfYear) {
        return CropGrowth.outdoor(USUAL, temperature, CropGrowth.seasonFactor(partOfYear));
    }

    /** By day, as Kern calculates it. */
    private static float temperature(float average, double partOfYear) {
        return average + 13f * (float) Math.cos(2 * Math.PI * (partOfYear - 0.375));
    }
}
