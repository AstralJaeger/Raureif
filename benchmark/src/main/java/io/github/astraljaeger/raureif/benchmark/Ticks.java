package io.github.astraljaeger.raureif.benchmark;

import java.util.Arrays;
import java.util.Locale;

/** Milliseconds of many ticks. */
final class Ticks {
    private double[] values = new double[1_200];
    private int count;

    void add(double milliseconds) {
        if (count == values.length) {
            values = Arrays.copyOf(values, 2 * count);
        }
        values[count++] = milliseconds;
    }

    int count() {
        return count;
    }

    boolean isEmpty() {
        return Arrays.stream(values, 0, count).allMatch(value -> value == 0);
    }

    double average() {
        return Arrays.stream(values, 0, count).average().orElse(0);
    }

    /** Average of the slowest 1%. */
    double slow() {
        double[] sorted = Arrays.copyOf(values, count);
        Arrays.sort(sorted);
        return Arrays.stream(sorted, count - Math.max(1, count / 100), count).average().orElse(0);
    }

    double slowest() {
        return Arrays.stream(values, 0, count).max().orElse(0);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%.3f | %.2f | %.2f", average(), slow(), slowest());
    }
}
