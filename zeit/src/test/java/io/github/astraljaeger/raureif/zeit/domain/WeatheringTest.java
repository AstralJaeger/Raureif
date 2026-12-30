package io.github.astraljaeger.raureif.zeit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WeatheringTest {
    @Test
    void mossNeedsWarmthAndDamp() {
        double best = Weathering.mossy(20, 1, false, false, false);
        assertEquals(1 / 17.0, best, 1e-9);
        assertEquals(best / 2, Weathering.mossy(6, 1, false, false, false), 1e-9);
        assertEquals(best / 2, Weathering.mossy(34, 1, false, false, false), 1e-9);
        assertEquals(best / 2, Weathering.mossy(20, 0.5, false, false, false), 1e-9);
        assertEquals(best * 3, Weathering.mossy(20, 1, false, true, false), 1e-9);
        for (float extreme : new float[] {-40, 2, 40, 90}) {
            assertEquals(0, Weathering.mossy(extreme, 1, true, true, false));
        }
        assertEquals(0, Weathering.mossy(20, 0, false, true, false));
        assertEquals(0, Weathering.mossy(20, 1, true, true, true));
    }

    @Test
    void waterReplacesHumidity() {
        assertEquals(Weathering.mossy(20, 0.8f, false, false, false), Weathering.mossy(20, 0, true, false, false), 1e-6);
        assertEquals(Weathering.mossy(20, 0.9, false, false, false), Weathering.mossy(20, 0.9, true, false, false), 1e-9);
        // Mods can write anything.
        assertEquals(Weathering.mossy(20, 1, false, false, false), Weathering.mossy(20, 9, false, false, false), 1e-9);
        assertEquals(0, Weathering.mossy(20, -9, false, false, false));
    }

    @Test
    void frostOnlyCracksWhereItComesAndGoes() {
        assertEquals(1 / 16.0, Weathering.cracked(3, -3, true, false), 1e-9);
        assertEquals(1 / 16.0, Weathering.cracked(6, 0, true, false), 1e-9);
        assertEquals(0, Weathering.cracked(7, 1, true, false));
        assertEquals(0, Weathering.cracked(0, -6, true, false));
        assertEquals(0, Weathering.cracked(3, -3, false, false));
        assertEquals(3 / 16.0, Weathering.cracked(3, -3, true, true), 1e-9);
    }

    @Test
    void greatHeatCracksToo() {
        assertEquals(1 / 48.0, Weathering.cracked(35, 29, false, false), 1e-9);
        assertEquals(0, Weathering.cracked(34.9f, 29, false, false));
    }

    @Test
    void shares() {
        assertEquals(0.3, new Exposure(true, true, true, true, true).mossy());
        assertEquals(0.15, new Exposure(false, true, true, true, false).mossy());
        assertEquals(0.12, new Exposure(false, true, false, true, false).mossy());
        assertEquals(0.04, new Exposure(false, false, false, true, false).mossy());
        assertEquals(0.015, new Exposure(false, false, false, false, false).mossy());
        assertEquals(0.03, new Exposure(true, false, false, true, false).cracked());
        assertEquals(0.02, new Exposure(true, false, false, false, false).cracked());
        for (int i = 0; i < 32; i++) {
            Exposure any = new Exposure((i & 1) > 0, (i & 2) > 0, (i & 4) > 0, (i & 8) > 0, (i & 16) > 0);
            assertTrue(any.mossy() <= Exposure.MOST_MOSSY && any.cracked() <= Exposure.MOST_CRACKED);
        }
    }
}
