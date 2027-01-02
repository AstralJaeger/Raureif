package io.github.astraljaeger.raureif.kern.api;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** The mod that plans the weather. See {@link ClimateApi#registerForecast}. */
@ApiStatus.Experimental
@FunctionalInterface
public interface ForecastSource {
    /**
     * Everything that is running, announced, or announced until a time, in the order of its start. Leave out what cannot come as things
     * are now, for example because a command keeps the sky clear.
     *
     * @param pos its chunk may be missing, and must not be loaded for this
     * @param until calendar time. You may stop earlier, but not before the end of the next season.
     * @return null in a dimension without weather
     */
    @Nullable
    List<Forecast> upcoming(ServerLevel level, BlockPos pos, long until);
}
