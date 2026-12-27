package io.github.astraljaeger.raureif.kern.api;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/**
 * Season and local temperature. Only call it on the server thread.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_kern} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ClimateApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Kern is not installed
     */
    static ClimateApi get() {
        return Holder.INSTANCE;
    }

    /** Current date. It is the same in every dimension of a world. */
    SeasonInfo season(ServerLevel level);

    /** Whether the season and the time of day affect the temperature in this dimension. */
    boolean hasSeasons(ServerLevel level);

    /** Outdoor temperature at a position in degrees Celsius. Does not consider roofs or nearby heat sources. */
    float temperature(ServerLevel level, BlockPos pos);

    /**
     * Adds a permanent part to the temperature. Register it once during mod setup and return 0 while it is inactive.
     *
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerModifier(ResourceLocation id, ClimateModifier modifier);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final ClimateApi INSTANCE = ServiceLoader.load(ClimateApi.class, ClimateApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Kern is not installed"));

        private Holder() {}
    }
}
