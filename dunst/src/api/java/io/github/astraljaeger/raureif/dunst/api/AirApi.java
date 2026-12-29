package io.github.astraljaeger.raureif.dunst.api;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The air of Raureif: Dunst. Each chunk has one amount of smoke, whatever the height. Only call it on the server thread, except
 * for {@link #registerFilter}. New and not used by other mods yet, so it can still change.
 *
 * <p>Asking never loads a chunk, and is fast enough for every tick.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_dunst} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface AirApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Dunst is not installed
     */
    static AirApi get() {
        return Holder.INSTANCE;
    }

    /**
     * Whether there is smoke on this server at all. False while it or Raureif is switched off, or if another mod has taken over
     * the pollution. All air is then clear.
     */
    boolean isActive();

    /** The stage of the air in a chunk, or null if the chunk is not loaded. Always clear in dimensions without a sky. */
    @Nullable
    AirQuality quality(ServerLevel level, ChunkPos chunk);

    /**
     * How much smoke is in a chunk, from 0 to 2000. A furnace gives off 1 per minute. Prefer {@link #quality} for anything that
     * should follow the limits of the server.
     *
     * @return the amount, or {@link Float#NaN} if the chunk is not loaded
     */
    float smoke(ServerLevel level, ChunkPos chunk);

    /** Whether acid rain falls on a position right now. False below a roof, and where it snows. */
    boolean isInAcidRain(ServerLevel level, BlockPos pos);

    /**
     * Adds smoke once. For machines whose block state does not show that they burn something. All others only need an entry in
     * the data map {@code raureif_dunst:emissions}. Machines that run on electricity should give off none.
     *
     * <p>The setting of the server for all smoke and the filters count for it too. Call it about once a minute with the smoke of
     * that time, and only while your machine really runs. If less than 0.5 is in a chunk at the end of a minute, it disappears.
     *
     * @param smoke not below 0. A furnace gives off 1 per minute.
     * @return whether anything has reached the air. False if the chunk is not loaded, or if there is no smoke here.
     * @throws IllegalArgumentException if the smoke is below 0 or not a number
     */
    boolean emit(ServerLevel level, BlockPos source, float smoke);

    /**
     * Adds something that holds back smoke, such as a filter on a chimney. Register it once during mod setup, from any thread. If
     * it throws an error, Dunst logs it once and does not ask it again until the game is restarted.
     *
     * @param id use the ID of your mod as namespace
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerFilter(ResourceLocation id, EmissionFilter filter);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final AirApi INSTANCE = ServiceLoader.load(AirApi.class, AirApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Dunst is not installed"));

        private Holder() {}
    }
}
