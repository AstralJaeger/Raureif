package io.github.astraljaeger.raureif.hitze.api;

import org.jetbrains.annotations.ApiStatus;

/** How much heat or cold affects a player, from the least to the most. Each stage keeps the effects of those before it. */
@ApiStatus.Experimental
public enum ExposureStage {
    COMFORTABLE,
    /** From 25. Only visible at the edge of the screen. */
    NOTICEABLE,
    /** From 50. Hunger is 1.5 times as fast in the heat, and movement 10% slower in the cold. */
    STRONG,
    /** From 75. Mining is 20% slower. As far as it goes without a dangerous event. */
    SEVERE,
    /** At 100. Costs health, except on Peaceful or if a server has turned that off. */
    HARMFUL
}
