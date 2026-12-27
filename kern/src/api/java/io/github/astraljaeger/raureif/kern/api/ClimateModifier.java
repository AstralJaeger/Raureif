package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/** Shifts the local temperature, for example near a reactor. For a heatwave or similar, see {@link ClimateCondition}. */
@ApiStatus.Experimental
@FunctionalInterface
public interface ClimateModifier {
    /**
     * Called for every temperature query, so it has to be fast. Do not query the temperature from here.
     *
     * @return degrees Celsius to add, or 0 for no effect
     */
    float offset(ServerLevel level, BlockPos pos);
}
