package io.github.astraljaeger.raureif.kern.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClimateStateTest {
    private static final int COUNT = 4;

    private final ClimateState state = new ClimateState();

    @Test
    void firstAnswersAreNoChangeButCount() {
        assertEquals(false, state.isKnown());
        assertEquals(true, update(1, 3));
        assertEquals(true, state.isKnown());
        assertState(List.of(1, 3), List.of(), List.of());
    }

    @Test
    void reportsStartsAndEnds() {
        update();
        assertEquals(true, update(0, 2));
        assertState(List.of(0, 2), List.of(0, 2), List.of());
        assertEquals(true, update(1, 2));
        assertState(List.of(1, 2), List.of(1), List.of(0));
        assertEquals(true, update());
        assertState(List.of(), List.of(), List.of(1, 2));
    }

    @Test
    void reportsEachChangeOnlyOnce() {
        update();
        update(2);
        assertEquals(false, update(2));
        assertState(List.of(2), List.of(), List.of());
    }

    @Test
    void failedConditionEndsAndIsNeverAskedAgain() {
        update();
        update(0, 1);
        state.fail(1);
        assertState(List.of(0, 1), List.of(0, 1), List.of());
        List<Integer> asked = new ArrayList<>();
        state.update(COUNT, condition -> {
            asked.add(condition);
            return true;
        });
        assertEquals(List.of(0, 2, 3), asked);
        assertState(List.of(0, 2, 3), List.of(2, 3), List.of(1));
    }

    @Test
    void conditionsCanBeAddedLater() {
        state.update(1, condition -> true);
        assertEquals(true, state.update(2, condition -> true));
        assertState(List.of(0, 1), List.of(1), List.of());
    }

    @Test
    void oldStateStaysVisibleWhileAsking() {
        update(0);
        state.update(COUNT, condition -> {
            assertArrayEquals(new int[] {0}, state.active());
            return condition == 1;
        });
        assertArrayEquals(new int[] {1}, state.active());
    }

    private boolean update(Integer... active) {
        return state.update(COUNT, Set.of(active)::contains);
    }

    private void assertState(List<Integer> active, List<Integer> started, List<Integer> ended) {
        assertArrayEquals(toArray(active), state.active(), "active");
        assertArrayEquals(toArray(started), state.started(), "started");
        assertArrayEquals(toArray(ended), state.ended(), "ended");
    }

    private static int[] toArray(List<Integer> numbers) {
        return numbers.stream().mapToInt(Integer::intValue).toArray();
    }
}
