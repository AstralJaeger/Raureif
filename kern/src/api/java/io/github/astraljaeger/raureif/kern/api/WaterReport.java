package io.github.astraljaeger.raureif.kern.api;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/**
 * What a mod says about the water of a place when somebody runs {@code /raureif water}, see
 * {@link ClimateApi#registerWaterReport}.
 */
@ApiStatus.Experimental
@FunctionalInterface
public interface WaterReport {
    /**
     * Asked once per command, so it may take a moment.
     *
     * @param pos where the player stands. Its chunk is loaded.
     * @return the lines for the chat, or an empty list if there is nothing to say. Tell players what helps, too.
     */
    List<Component> describe(ServerLevel level, BlockPos pos);
}
