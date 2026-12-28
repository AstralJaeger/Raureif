package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EasedValueTest {
    @Test
    void movesEvenlyAndArrivesExactly() {
        EasedValue value = new EasedValue(10);
        value.jumpTo(4f);
        value.moveTo(-6f);
        assertEquals(4f, value.value(), "nothing changes before the first tick");
        for (int tick = 1; tick <= 10; tick++) {
            value.tick();
            assertEquals(4f - tick, value.value(), 1e-4f);
        }
        assertEquals(-6f, value.value());
        value.tick();
        assertEquals(-6f, value.value());
    }

    @Test
    void newTargetStartsFromWhereItIs() {
        EasedValue value = new EasedValue(10);
        value.moveTo(10f);
        for (int i = 0; i < 5; i++) {
            value.tick();
        }
        value.moveTo(0f);
        assertEquals(5f, value.value(), 1e-4f);
        float last = value.value();
        for (int i = 0; i < 10; i++) {
            value.tick();
            assertTrue(value.value() < last, "must not go further away");
            last = value.value();
        }
        assertEquals(0f, value.value());
    }

    @Test
    void jumpEndsTheMovement() {
        EasedValue value = new EasedValue(10);
        value.moveTo(10f);
        value.tick();
        value.jumpTo(3f);
        value.tick();
        assertEquals(3f, value.value());
    }
}
