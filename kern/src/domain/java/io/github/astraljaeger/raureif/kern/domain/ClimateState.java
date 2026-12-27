package io.github.astraljaeger.raureif.kern.domain;

import java.util.BitSet;
import java.util.function.IntPredicate;

/** Which conditions of one dimension are active. They are numbered in the order of their registration. */
public final class ClimateState {
    private final BitSet failed = new BitSet();
    private BitSet active = new BitSet();
    private BitSet previous = new BitSet();
    // Used for the next answers, so that an update without changes creates no objects.
    private BitSet spare = new BitSet();
    private boolean known;

    /** Whether the conditions have been asked at least once. */
    public boolean isKnown() {
        return known;
    }

    /**
     * Asks all conditions that have not failed. Until all have answered, the old state stays visible.
     *
     * @param count number of registered conditions
     * @return whether the state is different now
     */
    public boolean update(int count, IntPredicate isActive) {
        BitSet next = spare;
        next.clear();
        for (int condition = 0; condition < count; condition++) {
            if (!failed.get(condition) && isActive.test(condition)) {
                next.set(condition);
            }
        }
        boolean changed = !next.equals(active);
        spare = previous;
        previous = active;
        active = next;
        if (!known) {
            // The first answers are no start: the conditions were active before, but nobody had asked.
            previous.or(active);
            known = true;
        }
        return changed;
    }

    /** Never asks this condition again. If it is active, it ends with the next update. */
    public void fail(int condition) {
        failed.set(condition);
    }

    public boolean hasFailed(int condition) {
        return failed.get(condition);
    }

    /** All active conditions in ascending order. */
    public int[] active() {
        return active.stream().toArray();
    }

    /** Conditions that started with the last update, in ascending order. */
    public int[] started() {
        return difference(active, previous);
    }

    /** Conditions that ended with the last update, in ascending order. */
    public int[] ended() {
        return difference(previous, active);
    }

    private static int[] difference(BitSet from, BitSet without) {
        BitSet result = (BitSet) from.clone();
        result.andNot(without);
        return result.stream().toArray();
    }
}
