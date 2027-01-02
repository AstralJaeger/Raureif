package io.github.astraljaeger.raureif.glut.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FuelTest {
    private static final int COAL = 1_600;
    private static final int PLANKS = 300;

    @Test
    void aStackOfCoalLastsASeason() {
        assertEquals(11.3, Fuel.ticks(COAL) / 1_200.0, 0.05, "minutes for a piece of coal");
        double season = Fuel.days(0, COAL, 64);
        assertTrue(season >= 36 && season < 37, "days: " + season);
    }

    @Test
    void everythingElseIsInProportion() {
        assertEquals(Fuel.ticks(COAL) * 3 / 16.0, Fuel.ticks(PLANKS), 1);
        assertEquals(0.5, Fuel.days(12_000, 0, 0), 1e-9, "only what is left of the last item");
        assertEquals(0, Fuel.ticks(0));
        assertTrue(Fuel.ticks(Integer.MAX_VALUE) > 0, "fuel of another mod that burns for ever");
    }
}
