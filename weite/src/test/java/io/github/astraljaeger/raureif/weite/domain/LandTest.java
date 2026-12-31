package io.github.astraljaeger.raureif.weite.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class LandTest {
    private static boolean isRoomy(Function<Rings.Place, Land> lands) {
        return Land.isRoomy(500, 50, lands);
    }

    private static int distance(Rings.Place place) {
        return Math.max(Math.abs(place.x()), Math.abs(place.z()));
    }

    @Test
    void aForestIsEnoughAtOnce() {
        AtomicInteger looks = new AtomicInteger();
        assertTrue(isRoomy(place -> {
            looks.incrementAndGet();
            return Land.MILD;
        }));
        assertTrue(looks.get() <= 40, "looks: " + looks);
    }

    @Test
    void theSeaIsNotEvenNearACoast() {
        assertFalse(isRoomy(place -> Land.SEA));
        assertFalse(isRoomy(place -> place.x() > 0 ? Land.MILD : Land.SEA));
    }

    @Test
    void aSmallIslandIsNotEnough() {
        assertFalse(isRoomy(place -> distance(place) <= 100 ? Land.MILD : Land.SEA));
        // Much land in sight, but across the water.
        assertFalse(isRoomy(place -> distance(place) == 150 ? Land.SEA : Land.MILD));
        assertTrue(isRoomy(place -> distance(place) == 150 && place.z() != 0 ? Land.SEA : Land.MILD));
        assertTrue(isRoomy(place -> distance(place) <= 150 ? Land.MILD : Land.SEA));
    }

    @Test
    void aDesertNeedsMildLandThatOneCanWalkTo() {
        assertFalse(isRoomy(place -> Land.HARSH));
        assertTrue(isRoomy(place -> place.x() >= 450 ? Land.MILD : Land.HARSH));
        assertFalse(isRoomy(place -> place.x() >= 450 ? Land.MILD : place.x() == 400 ? Land.SEA : Land.HARSH));
        assertFalse(isRoomy(place -> place.x() == 500 && place.z() == 0 ? Land.MILD : Land.HARSH)); // a tiny spot of it
    }
}
