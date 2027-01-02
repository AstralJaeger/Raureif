package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import java.util.regex.Pattern;

/** Finds models and textures in the log that are missing, also where no picture shows them, and errors of our mods. */
final class LogCheck {
    private static final List<String> MISSING = List.of(
            "Exception loading blockstate definition",
            "Unable to load model",
            "Unable to bake model",
            "Missing textures in model",
            "Using missing texture",
            "Failed to load texture");

    /** A package or an ID, but not the folder of this repository. */
    private static final Pattern OURS = Pattern.compile("\\.raureif\\.(?!pictures\\.)|raureif_");

    /** An ID, but not the end of that of our Brücke. */
    private static final Pattern OF_CREATE = Pattern.compile("(?<![a-z_])create:");

    private LogCheck() {}

    static List<String> problems(List<String> log) {
        return log.stream().filter(line -> isMissing(line) || isOurError(line)).toList();
    }

    /** What Create itself has forgotten is not for us to mend. */
    private static boolean isMissing(String line) {
        return MISSING.stream().anyMatch(line::contains)
                && (OURS.matcher(line).find() || !OF_CREATE.matcher(line).find());
    }

    /** Also if another mod writes it about one of ours. */
    private static boolean isOurError(String line) {
        return (line.contains("/ERROR]") || line.contains("/FATAL]")) && OURS.matcher(line).find();
    }
}
