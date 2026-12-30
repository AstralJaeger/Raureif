package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import java.util.ArrayList;
import java.util.List;

/** What scripts of the tests have heard. They load this class by its name. */
public final class Heard {
    private static final List<String> LINES = new ArrayList<>();

    private Heard() {}

    public static void add(String line) {
        LINES.add(line);
    }

    static List<String> take() {
        List<String> lines = List.copyOf(LINES);
        LINES.clear();
        return lines;
    }
}
