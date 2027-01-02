package io.github.astraljaeger.raureif.strom.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyTest {
    @Test
    void aLittleEnergyIsNotNothing() {
        assertEquals(0, Energy.perTick(0));
        assertEquals(1, Energy.perTick(1));
        assertEquals(1, Energy.perTick(200));
        assertEquals(2, Energy.perTick(201));
    }
}
