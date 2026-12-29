package io.github.astraljaeger.raureif.wasser.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/** Water that always renews and costs nothing, see {@link WaterApi#registerProtection}. */
@ApiStatus.Experimental
@FunctionalInterface
public interface WaterProtection {
    /**
     * Asked while water flows, many times per tick, so it has to be fast. The chunk is loaded. Do not ask
     * {@link WaterApi} from here.
     *
     * @param source a source from which another one could form
     */
    boolean isProtected(ServerLevel level, BlockPos source);
}
