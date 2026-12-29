package io.github.astraljaeger.raureif.dunst.api;

import org.jetbrains.annotations.ApiStatus;

/** How much smoke is in the air of a chunk, from the least to the most. Servers can change the limits. */
@ApiStatus.Experimental
public enum AirQuality {
    CLEAR,
    /** Visible at the horizon. It does no harm, and keeps out half of a frost. */
    HAZE,
    /** Rain is acid. */
    SMOG,
    /** Rain is more acid. */
    HEAVY_SMOG
}
