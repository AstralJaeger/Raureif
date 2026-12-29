package io.github.astraljaeger.raureif.dunst.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/** Changes how much smoke a source gives off, see {@link AirApi#registerFilter}. */
@ApiStatus.Experimental
@FunctionalInterface
public interface EmissionFilter {
    /**
     * Asked once a minute for each burning block, and for each call of {@link AirApi#emit}. The chunk is loaded. Do not call
     * {@link AirApi} from here. Nobody else asks, so a filter may count what it has held back.
     *
     * @param source the burning block
     * @param smoke what it gives off, after all filters before this one
     * @return what is left of it, from 0 to {@code smoke}. Anything else counts as the closer end.
     */
    float filter(ServerLevel level, BlockPos source, float smoke);
}
