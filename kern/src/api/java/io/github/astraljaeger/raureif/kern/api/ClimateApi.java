package io.github.astraljaeger.raureif.kern.api;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Season, local temperature, shelter and heat sources. Only call it on the server thread, except for
 * {@link #clientSeason()}.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_kern} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ClimateApi {
    /** Largest radius {@link #hasHeatSourceNearby} accepts, in blocks. */
    int MAX_HEAT_RADIUS = 16;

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

    /**
     * The date the server last sent to this client, or null if none has arrived since joining. It arrives shortly
     * after the player has joined. Only call it on the client thread.
     */
    @Nullable
    SeasonInfo clientSeason();

    /** Whether the season and the time of day affect the temperature in this dimension. */
    boolean hasSeasons(ServerLevel level);

    /** Outdoor temperature at a position in degrees Celsius. Does not consider roofs or nearby heat sources. */
    float temperature(ServerLevel level, BlockPos pos);

    /**
     * Whether a motion-blocking block or a fluid is anywhere above the position, including glass and leaves. The block
     * at the position itself does not count. Below the roof of a dimension such as the Nether, everything is sheltered.
     *
     * <p>Returns false if the chunk is not loaded, and never loads it.
     */
    boolean isSheltered(ServerLevel level, BlockPos pos);

    /**
     * Whether a block from the tag {@code raureif_kern:heat_sources} is within the radius, measured in a straight line
     * between block centres. The position itself counts, and walls do not matter. Blocks with a {@code lit} property
     * only count while lit.
     *
     * <p>Chunks that are not loaded are skipped and never loaded.
     *
     * @param radius 0 to {@value #MAX_HEAT_RADIUS} blocks
     * @throws IllegalArgumentException if the radius is out of range
     */
    boolean hasHeatSourceNearby(ServerLevel level, BlockPos pos, int radius);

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
