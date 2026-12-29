package io.github.astraljaeger.raureif.hitze.platform;

import java.util.Locale;

/** Whether animals are comfortable in a place, or what they need for it. */
enum AnimalPlace {
    COMFORTABLE,
    NEEDS_ROOF,
    NEEDS_HEAT,
    NEEDS_ROOF_AND_HEAT,
    /** Also below a roof. */
    TOO_HOT,
    /** In dimensions such as the Nether, where a roof makes no difference. */
    AS_USUAL;

    /** Last part of the translation key. */
    String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
