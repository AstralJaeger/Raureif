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

    /** The table of the README, for wheat in the middle of summer: under the open sky, below a roof, with a heat source. */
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
                    float least = 0;
                    for (Protection protection : Protection.values()) {
                        float speed = wet.speed(protection);
                        float expected = 1.25f * Math.max(dry.speed(protection), usual.speed(protection));
                        assertEquals(expected, speed, 1e-4f, name + ", " + protection);
                        assertTrue(speed >= least, "more protection is never worse: " + name);
                        assertTrue(speed <= CropGrowth.fastest(plant) + 1e-4f, "faster than the fastest: " + name);
                        least = speed;
                    }
                    assertEquals(wet.speed(Protection.OPEN_SKY), wet.speedInRain(), "no second bonus for rain: " + name);
                    assertEquals(1.25f * dry.speed(Protection.OPEN_SKY), dry.speedInRain(), 1e-4f, name);
                    assertRemedyFits(dry, name + ", dry");
                    assertRemedyFits(wet, name + ", wet");
                }
            }
        }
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
                    case HOPELESS -> heated == 0;
                };
        assertTrue(fits, remedy + " for " + name + ": " + open + ", " + roof + ", " + heated);
    }
}
