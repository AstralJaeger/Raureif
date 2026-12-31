package io.github.astraljaeger.raureif.benchmark.agent;

/**
 * Adds up the time that the server thread spends in code of Raureif, by the first method that is entered. {@link ProbeAgent}
 * calls it from each of these methods.
 *
 * <p>Looking at the clock takes longer than some of the methods. So of methods that are called often, only a random share is
 * timed and counts for the others, and the time that the clock itself takes is subtracted.
 */
public final class Probe {
    private static final int MOST_METHODS = 1 << 15;

    /** Calls per tick of a method that are timed, about. */
    private static final int TIMED = 200;

    /** Only calls on this thread count. Null until the measuring begins. */
    public static volatile Thread server;

    /** By the number of a method: nanoseconds, all calls, and those that were timed. */
    public static final long[] NANOS = new long[MOST_METHODS];

    public static final long[] CALLS = new long[MOST_METHODS];
    public static final long[] TIMED_CALLS = new long[MOST_METHODS];

    /** Whether another method of Raureif has called it. */
    public static final boolean[] NESTED = new boolean[MOST_METHODS];

    /** Classes that could not be changed. With any, the numbers are too low. */
    public static volatile int failures;

    private static final String[] NAMES = new String[MOST_METHODS];

    /** One less than the calls for which one is timed, a power of two. */
    private static final int[] MASKS = new int[MOST_METHODS];

    private static final long[] CALLS_BEFORE = new long[MOST_METHODS];

    /** Nanoseconds that the clock itself takes within the time that is measured. */
    public static double clock;

    /** Set by the agent: changes the methods again. With true, those that only Raureif itself has called are left out. */
    public static java.util.function.Consumer<Boolean> narrow;

    private static int count;
    private static int depth;
    private static int current;
    private static long start;
    private static int random = 1;

    private Probe() {}

    /** Public, because the virtual machine loads this class in another way than the agent. */
    public static synchronized int add(String name) {
        for (int i = 0; i < count; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        NAMES[count] = name;
        return count++;
    }

    public static int count() {
        return count;
    }

    public static String name(int method) {
        return NAMES[method];
    }

    public static void enter(int method) {
        if (Thread.currentThread() != server) {
            return;
        }
        if (depth++ != 0) {
            NESTED[method] = true;
            return;
        }
        CALLS[method]++;
        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        if ((random & MASKS[method]) == 0) {
            current = method;
            start = System.nanoTime();
        } else {
            current = -1;
        }
    }

    public static void exit() {
        if (Thread.currentThread() != server || depth == 0 || --depth != 0 || current < 0) {
            return;
        }
        NANOS[current] += (long) (System.nanoTime() - start - clock) * (MASKS[current] + 1);
        TIMED_CALLS[current]++;
    }

    /**
     * Between two ticks: chooses how many calls to time.
     *
     * @return whether an error has left a method in the last tick, so that its time is wrong
     */
    public static boolean nextTick() {
        for (int i = 0; i < count; i++) {
            long calls = CALLS[i] - CALLS_BEFORE[i];
            CALLS_BEFORE[i] = CALLS[i];
            MASKS[i] = Math.max(1, Integer.highestOneBit((int) (calls / TIMED))) - 1;
        }
        boolean broken = depth != 0;
        depth = 0;
        return broken;
    }

    /** Finds out how long the clock takes. The server thread must call it. */
    public static double calibrate() {
        int method = add("benchmark/clock");
        clock = 0;
        for (int round = 0; round < 5; round++) {
            NANOS[method] = 0;
            for (int i = 0; i < 2_000_000; i++) {
                enter(method);
                exit();
            }
        }
        clock = NANOS[method] / 2_000_000.0;
        NANOS[method] = 0;
        CALLS[method] = 0;
        CALLS_BEFORE[method] = 0;
        TIMED_CALLS[method] = 0;
        return clock;
    }
}
