package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What a check has measured, for the report, and what of it is wrong. */
final class Findings {
    private final List<String> lines = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();

    Findings atLeast(String what, double value, double least) {
        return add(what, value, value >= least, "at least " + number(least));
    }

    Findings atMost(String what, double value, double most) {
        return add(what, value, value <= most, "at most " + number(most));
    }

    /** Only for the report. */
    Findings note(String what, double value) {
        lines.add(what + ": " + number(value));
        return this;
    }

    private Findings add(String what, double value, boolean isRight, String limit) {
        String line = what + ": " + number(value) + ", " + limit;
        lines.add(line);
        if (!isRight) {
            problems.add(line);
        }
        return this;
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, Math.abs(value) < 0.1 ? "%.3f" : Math.abs(value) < 10 ? "%.2f" : "%.0f", value);
    }

    List<String> lines() {
        return lines;
    }

    List<String> problems() {
        return problems;
    }
}
