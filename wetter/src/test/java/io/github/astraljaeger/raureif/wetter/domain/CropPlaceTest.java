package io.github.astraljaeger.raureif.wetter.domain;

import static io.github.astraljaeger.raureif.wetter.domain.PlantClimate.USUAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace.Protection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropPlaceTest {
    private static final float HEAT = WeatherEvent.HEAT;

    /** The table of the wiki, for wheat in the middle of summer: under the open sky, below a roof, with a heat source. */
    @ParameterizedTest
    @CsvSource({
        // usual temperature | usual speeds | heatwave, dry soil | heatwave, wet farmland
        "plains, 24, 1, 1, 1, 0.4, 0.925, 0.925, 1.25, 1.25, 1.25",
        "desert, 48, 0, 0.625, 0.625, 0, 0.325, 0.325, 0, 0.78125, 0.78125",
        "snowy plains, 8, 0.75, 1, 1, 1.2, 1.2, 1.2, 1.5, 1.5, 1.5",
        "taiga, 13, 1.5, 1.5, 1.5, 0.95, 1, 1, 1.875, 1.875, 1.875",
        "winter, -20, 0, 0, 1, 0, 0, 1, 0, 0, 1.25",
        "too hot everywhere, 90, 0, 0, 0, 0, 0, 0, 0, 0, 0",
    })
    void heatwaveIsATrade(
            String place,
            float usual,
            float open,
            float roof,
            float heated,
            float dryOpen,
            float dryRoof,
            float dryHeated,
            float wetOpen,
            float wetRoof,
            float wetHeated) {
        assertSpeeds(place, new CropPlace(USUAL, usual, 1, true, 0), open, roof, heated);
        CropPlace dry = new CropPlace(USUAL, usual + HEAT, 1, true, 0);
        assertSpeeds(place + ", dry", dry, dryOpen, dryRoof, dryHeated);
        assertSpeeds(place + ", wet", dry.onWetSoil(HEAT), wetOpen, wetRoof, wetHeated);
    }

    private static void assertSpeeds(String name, CropPlace place, float open, float roof, float heated) {
        assertEquals(open, place.speed(Protection.OPEN_SKY), 1e-4f, name + ", open sky");
        assertEquals(roof, place.speed(Protection.ROOF), 1e-4f, name + ", roof");
        assertEquals(heated, place.speed(Protection.HEATED_ROOF), 1e-4f, name + ", heated roof");
    }

    /** In every temperature, for very different plants, and with a frost at the same time. */
    @Test
    void wetFarmlandIsNeverWorse() {
        PlantClimate[] plants = {
            USUAL,
            new PlantClimate(-30, -20, -10, 0, 1),
            new PlantClimate(20, 21, 22, 23, 0.5f),
            PlantClimate.withBest(24, 34, 3)
        };
        for (PlantClimate plant : plants) {
            for (float temperature = -80; temperature <= 120; temperature += 0.25f) {
                for (boolean roofKeepsOutCold : new boolean[] {true, false}) {
                    String name = plant + " at " + temperature + ", " + roofKeepsOutCold;
                    CropPlace dry = new CropPlace(plant, temperature, 1.2f, roofKeepsOutCold, 0);
                    CropPlace usual = new CropPlace(plant, temperature - HEAT, 1.2f, roofKeepsOutCold, 0);
                    CropPlace wet = dry.onWetSoil(HEAT);
                    for (Protection protection : Protection.values()) {
                        float speed = wet.speed(protection);
                        float expected = 1.25f * Math.max(dry.speed(protection), usual.speed(protection));
                        assertEquals(expected, speed, 1e-4f, name + ", " + protection);
                        assertTrue(speed <= CropGrowth.fastest(plant) + 1e-4f, "faster than the fastest: " + name);
                    }
                    assertMoreIsNeverWorse(dry, name + ", dry");
                    assertMoreIsNeverWorse(wet, name + ", wet");
                    assertEquals(wet.speed(Protection.OPEN_SKY), wet.speedInRain(), "no second bonus for rain: " + name);
                    assertEquals(1.25f * dry.speed(Protection.OPEN_SKY), dry.speedInRain(), 1e-4f, name);
                    assertRemedyFits(dry, name + ", dry");
                    assertRemedyFits(wet, name + ", wet");
                }
            }
        }
    }

    private static void assertMoreIsNeverWorse(CropPlace place, String name) {
        Protection[][] less = {
            {Protection.OPEN_SKY, Protection.ROOF},
            {Protection.ROOF, Protection.HEATED_ROOF},
            {Protection.ROOF, Protection.COOLED_ROOF},
            {Protection.HEATED_ROOF, Protection.HEATED_GREENHOUSE},
            {Protection.COOLED_ROOF, Protection.COOLED_GREENHOUSE},
            {Protection.HEATED_ROOF, place.best(false)},
            {Protection.COOLED_ROOF, place.best(false)},
            {Protection.HEATED_GREENHOUSE, place.best(true)},
            {Protection.COOLED_GREENHOUSE, place.best(true)},
        };
        for (Protection[] pair : less) {
            assertTrue(
                    place.speed(pair[0]) <= place.speed(pair[1]) + 1e-4f,
                    "more protection is never worse: " + pair[0] + ", " + pair[1] + ", " + name);
        }
    }

    /**
     * Speeds in the middle of fall, the slowest time of the year: below a roof, with something warm, with something cold, and both of
     * these below greenhouse glass.
     */
    @ParameterizedTest
    @CsvSource({
        "-60, 0, 1, 0, 1.5, 0", // the cold never matters with heat
        "0, 0.5625, 1, 0.5625, 1.5, 0.5625",
        "9.9, 1.17, 1.17, 1.17, 1.5, 1.17", // hardly too cold, so the open sky is enough
        "12, 1.2, 1.2, 1.2, 1.5, 1.5", // mild, so each of them is enough
        "24, 1, 1, 1, 1.5, 1.5",
        "33, 1, 1, 1, 1.5, 1.5", // up to here, shade is enough
        "33.1, 0.9975, 0.9975, 1, 0.9975, 1.5",
        "48, 0.625, 0.625, 1, 0.625, 1.5", // a desert in summer
        "90, 0, 0, 1, 0, 1.5",
    })
    void greenhouseGlassEndsTheSeasons(
            float temperature, float roof, float warm, float cold, float warmGreenhouse, float coldGreenhouse) {
        CropPlace place = new CropPlace(USUAL, temperature, 0.8f, true, 0);
        assertEquals(roof, place.speed(Protection.ROOF), 1e-4f, "roof");
        assertEquals(warm, place.speed(Protection.HEATED_ROOF), 1e-4f, "roof and heat");
        assertEquals(cold, place.speed(Protection.COOLED_ROOF), 1e-4f, "roof and cold");
        assertEquals(warmGreenhouse, place.speed(Protection.HEATED_GREENHOUSE), 1e-4f, "greenhouse glass and heat");
        assertEquals(coldGreenhouse, place.speed(Protection.COOLED_GREENHOUSE), 1e-4f, "greenhouse glass and cold");
        assertEquals(temperature > 33, place.needsCooling(), "needs something cold");
        assertEquals(1.5f, place.speed(place.best(true)), 1e-4f, "with what it needs");
    }

    /** On wet farmland, a heatwave does no harm. So a greenhouse in plains needs no cooling then, and a dry one does. */
    @Test
    void heatwaveInAGreenhouse() {
        CropPlace dry = new CropPlace(USUAL, 24 + HEAT, 1, true, 0);
        assertEquals(Protection.COOLED_GREENHOUSE, dry.best(true));
        CropPlace wet = dry.onWetSoil(HEAT);
        assertEquals(Protection.HEATED_GREENHOUSE, wet.best(true));
        assertEquals(1.5f * 1.25f, wet.speed(Protection.HEATED_GREENHOUSE), 1e-4f);
    }

    /** Bone meal follows the remedy, and must never be refused where the crop grows, or the other way round. */
    private static void assertRemedyFits(CropPlace place, String name) {
        float open = place.speed(Protection.OPEN_SKY);
        float roof = place.speed(Protection.ROOF);
        float heated = place.speed(Protection.HEATED_ROOF);
        Remedy remedy = place.remedy();
        boolean fits =
                switch (remedy) {
                    case NONE -> open > 0;
                    case ROOF, SHADE -> open == 0 && roof > 0;
                    case HEATED_ROOF -> open == 0 && roof == 0 && heated > 0;
                    case HOPELESS -> heated == 0 && place.speed(Protection.COOLED_ROOF) > 0;
                };
        assertTrue(fits, remedy + " for " + name + ": " + open + ", " + roof + ", " + heated);
    }
}
