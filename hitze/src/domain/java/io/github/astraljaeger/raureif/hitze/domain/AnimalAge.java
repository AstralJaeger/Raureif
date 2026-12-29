package io.github.astraljaeger.raureif.hitze.domain;

/**
 * How much sooner comfortable animals grow up and can breed again. The game counts both with one number: below 0 for babies,
 * above 0 for adults that have to wait, one step closer to 0 in each tick.
 */
public final class AnimalAge {
    /** Ticks between two looks at the same animal. With half of it, a barn with 2,000 cold animals costs too much time. */
    public static final int INTERVAL = 800;

    private AnimalAge() {}

    /**
     * What a comfortable animal gets in addition to the usual ticks. Parts of ticks are not lost: they count as soon as they
     * make a whole one.
     *
     * @param look number of this look, one more each time
     * @param speed how many times as fast as usual, 1 or more
     */
    public static int extraTicks(int look, double speed) {
        double each = INTERVAL * (speed - 1);
        return (int) (Math.round((look + 1L) * each) - Math.round(look * each));
    }

    /** Never beyond 0, where a baby is an adult, and an adult can breed again. */
    public static int closerToZero(int age, int ticks) {
        return age < 0 ? Math.min(0, age + ticks) : Math.max(0, age - ticks);
    }
}
