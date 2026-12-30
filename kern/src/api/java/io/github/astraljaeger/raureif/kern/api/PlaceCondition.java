package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/**
 * Something that is only true in some places of a dimension, such as rain that is acid above a factory. Unlike a
 * {@link ClimateCondition}, it has no temperature and no event, and nobody asks for it until somebody wants to know. See
 * {@link ClimateApi#registerPlaceCondition}. New and not used by many mods yet, so it can still change.
 */
@ApiStatus.Experimental
@FunctionalInterface
public interface PlaceCondition {
    /**
     * Whether it is so at a position right now. The chunk may be missing, and must not be loaded for this.
     */
    boolean isActive(ServerLevel level, BlockPos pos);
}
