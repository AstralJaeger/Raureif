package io.github.astraljaeger.raureif.pictures;

import java.util.List;

/** What a tooltip says, line by line. Knows nothing about the game. */
record TooltipText(List<String> lines) {
    /** @param text as in a language file. What the game puts into it can be anything, and it can go over several lines. */
    boolean says(String text) {
        String all = String.join(" ", lines).replaceAll("\\s+", " ");
        for (String part : text.split("%(\\d+\\$)?s")) {
            if (!all.contains(part.strip())) {
                return false;
            }
        }
        return true;
    }
}
