package io.github.astraljaeger.raureif.pictures;

import java.util.List;

/** Finds models and textures in the log that are missing, also where no picture shows them. */
final class LogCheck {
    private static final List<String> MISSING = List.of(
            "Exception loading blockstate definition",
            "Unable to load model",
            "Unable to bake model",
            "Missing textures in model",
            "Using missing texture",
            "Failed to load texture");

    private LogCheck() {}

    static List<String> problems(List<String> log) {
        return log.stream()
                .filter(line -> MISSING.stream().anyMatch(line::contains))
                .toList();
    }
}
