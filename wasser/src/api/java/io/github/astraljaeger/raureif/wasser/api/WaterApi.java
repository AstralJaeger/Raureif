package io.github.astraljaeger.raureif.wasser.api;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The limited water of Raureif: Wasser. Only call it on the server thread, except for {@link #registerProtection}. New and not
 * used by other mods yet, so it can still change.
 *
 * <p>Wasser only decides whether a new source of water may form. It never removes water, and it does not move any. Asking
 * never costs water and never loads a chunk.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_wasser} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface WaterApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Wasser is not installed
     */
    static WaterApi get() {
        return Holder.INSTANCE;
    }

    /**
     * Whether water limits are in force on this server. False while they or Raureif are switched off, or if another mod has
     * taken over the water. Everything then behaves as in the normal game.
     */
    boolean isActive();

    /**
     * Whether a source of water would form at a position if the water around it moved now, by the rule of the game and that of
     * Wasser. If there is a source already, this says whether it would come back after somebody has taken it, as a pump
     * needs to know.
     *
     * @return false also if the position or one beside it is not loaded
     */
    boolean canSourceForm(ServerLevel level, BlockPos pos);

    /**
     * What the chunk of a position can still renew. Rivers, oceans and large lakes do not use it, so ask
     * {@link #canSourceForm} about a single source.
     *
     * @return the reserve, or null if the chunk is not loaded, or if limits are not in force, see {@link #isActive()}
     */
    @Nullable
    WaterReserve reserve(ServerLevel level, BlockPos pos);

    /** Whether there is a drought in this dimension. */
    boolean isDrought(ServerLevel level);

    /**
     * Adds a rule for water that always renews. Register it once during mod setup, from any thread. If it throws an error,
     * Wasser logs it once and does not ask it again until the game is restarted.
     *
     * @param id use the ID of your mod as namespace
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerProtection(ResourceLocation id, WaterProtection protection);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final WaterApi INSTANCE = ServiceLoader.load(WaterApi.class, WaterApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Wasser is not installed"));

        private Holder() {}
    }
}
