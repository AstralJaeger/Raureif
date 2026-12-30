package io.github.astraljaeger.raureif.weite.domain;

import java.util.Locale;

/** What of a world can be larger. */
public enum Part {
    /** Temperature and humidity, so which biome it is. */
    CLIMATE,
    /** Where it is mountainous and where it is flat. */
    MOUNTAINS,
    /** Land and sea. */
    CONTINENTS;

    /** As in files, settings and texts. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
