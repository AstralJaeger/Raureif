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
    void searchesShareTheirTime() {
        long second = 1_000_000_000;
        SearchTime time = new SearchTime();
        assertEquals(20 * second, time.left(5, 20 * second));
        time.use(15 * second);
        assertEquals(5 * second, time.left(5, 20 * second));
        time.use(15 * second);
        assertEquals(2 * second, time.left(5, 20 * second)); // enough for what is close
        time.use(9 * second);
        assertEquals(second, time.left(5, 20 * second));
        time.use(5 * second);
        assertEquals(0, time.left(5, 20 * second));
        // 40 ticks give back a second.
        assertEquals(2 * second, time.left(5 + 10 * 40, 20 * second));
        assertEquals(6 * second, time.left(5 + 30 * 40, 20 * second));
        assertEquals(20 * second, time.left(5 + 44 * 40, 20 * second));
        assertEquals(20 * second, time.left(1_000_000_000, 20 * second));
    }

    /** One search in each tick, as villagers or a player with many maps could cause them. Each tick also needs some time itself. */
    @Test
    void aServerNeverFallsAMinuteBehind() {
        SearchTime time = new SearchTime();
        long behind = 0;
        long most = 0;
        for (int tick = 0; tick < 10_000; tick++) {
            long left = time.left(tick, 20_000_000_000L);
            time.use(left);
            behind = Math.max(0, behind + left + 20_000_000 - 50_000_000);
            most = Math.max(most, behind);
        }
        assertTrue(most < 45_000_000_000L, "nanoseconds behind: " + most);
    }
}
