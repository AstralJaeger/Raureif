package io.github.astraljaeger.raureif.weite.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StartRuleTest {
    @Test
    void forestsAreMildAndDesertsAreNot() {
        assertTrue(StartRule.isMild(0.7f, true)); // forest
        assertTrue(StartRule.isMild(0.25f, true)); // taiga
        assertTrue(StartRule.isMild(0.95f, true)); // jungle
        assertFalse(StartRule.isMild(0f, true)); // snowy plains
        assertFalse(StartRule.isMild(2f, false)); // desert
        assertFalse(StartRule.isMild(0.8f, false)); // nothing ever falls
        assertFalse(StartRule.isMild(1.2f, true));
    }

    @Test
    void groundIsDryAndGentle() {
        assertTrue(StartRule.isGentle(new int[] {63, 66, 69}, 63));
        assertFalse(StartRule.isGentle(new int[] {63, 66, 70}, 63)); // steep
        assertFalse(StartRule.isGentle(new int[] {66, 66, 62}, 63)); // partly below water
        assertTrue(StartRule.isGentle(new int[] {150}, 63));
    }

    @Test
    void ringsVisitEachPlaceOnceAndTheNearestFirst() {
        List<Rings.Place> places = new ArrayList<>();
        assertEquals(Optional.empty(), Rings.find(0, 30, 10, place -> {
            places.add(place);
            return false;
        }));
        assertEquals(7 * 7, places.size());
        assertEquals(places.size(), new HashSet<>(places).size());
        assertEquals(new Rings.Place(0, 0), places.get(0));
        int last = 0;
        for (Rings.Place place : places) {
            int distance = Math.max(Math.abs(place.x()), Math.abs(place.z()));
            assertTrue(distance >= last && distance % 10 == 0);
            last = distance;
        }
        assertEquals(Optional.of(new Rings.Place(20, -20)), Rings.find(20, 30, 10, place -> place.x() == 20));
        places.clear();
        Rings.find(20, 20, 10, place -> !places.add(place));
        assertEquals(16, places.size());
    }

    @Test
    void searchesOfATickShareTheirTime() {
        SearchTime time = new SearchTime();
        assertEquals(20, time.left(5, 20));
        time.use(15);
        assertEquals(5, time.left(5, 20));
        time.use(30);
        assertEquals(2, time.left(5, 20)); // enough for what is close
        assertEquals(20, time.left(6, 20));
        time.use(1);
        assertEquals(20, time.left(5, 20)); // not only later ones
    }
}
