package io.github.astraljaeger.raureif.zeit.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

/** Keeps blocks as they are, see {@link AgingApi#registerProtection}. */
@ApiStatus.Experimental
@FunctionalInterface
public interface AgingProtection {
    /**
     * Asked right before a block would age, and by commands for many blocks at once. So it must not take long. The chunk is
     * loaded. Do not change blocks and do not ask {@link AgingApi} from here.
     */
    boolean isProtected(ServerLevel level, BlockPos pos, BlockState state);
}
