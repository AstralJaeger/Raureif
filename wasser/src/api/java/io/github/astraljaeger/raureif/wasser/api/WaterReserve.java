package io.github.astraljaeger.raureif.wasser.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * How much water a chunk can still renew.
 *
 * @param left sources that can still form, from 0 to {@code most}
 * @param most sources that can form in a full chunk
 */
@ApiStatus.Experimental
public record WaterReserve(float left, float most) {}
