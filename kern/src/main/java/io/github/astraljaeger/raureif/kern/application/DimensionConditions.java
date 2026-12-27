package io.github.astraljaeger.raureif.kern.application;

import io.github.astraljaeger.raureif.kern.domain.ClimateState;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * The conditions of one dimension. Belongs to the loaded dimension and is never saved, so it disappears together with
 * it, and a dimension that is loaded again starts without it.
 */
public final class DimensionConditions {
    final ClimateState state = new ClimateState();

    /** Numbers and IDs of the active conditions. Replaced when they change, so queries do not have to copy them. */
    int[] active = {};

    Set<ResourceLocation> ids = Set.of();

    /** While a condition is being asked, so that one that queries the climate itself causes no endless loop. */
    boolean asking;
}
