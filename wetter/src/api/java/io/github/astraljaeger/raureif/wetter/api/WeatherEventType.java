package io.github.astraljaeger.raureif.wetter.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * The kinds of planned weather. A later version can add more, so a {@code switch} over them needs a default. Kinds that
 * have no effect in the game yet, which are blizzards, are never reported.
 */
@ApiStatus.Experimental
public enum WeatherEventType {
    /** One day in spring that is 8 degrees colder. */
    LATE_FROST,
    /** One day in fall that is 8 degrees colder. */
    EARLY_FROST,
    /** 12 degrees warmer. A danger for players with Hitze, good for fields with water and bad for dry ones. */
    HEATWAVE,
    BLIZZARD,
    /** Takes one growth stage from each crop under the open sky, wherever rain would fall. */
    HAIL,
    THUNDERSTORM
}
