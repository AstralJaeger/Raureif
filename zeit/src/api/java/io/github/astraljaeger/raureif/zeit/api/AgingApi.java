package io.github.astraljaeger.raureif.zeit.api;

import java.util.Optional;
import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

/**
 * The aging of blocks by Raureif: Zeit. Only call it on the server thread, except for {@link #registerProtection}. New and not
 * used by other mods yet, so it can still change.
 *
 * <p>Asking never loads a chunk.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_zeit} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface AgingApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Zeit is not installed
     */
    static AgingApi get() {
        return Holder.INSTANCE;
    }

    /**
     * Whether blocks age on this server at all. False while moss and cracks are both switched off, while Raureif is, or if
     * another mod lets blocks age.
     */
    boolean isActive();

    /**
     * What the block in a place turns into some day, if everything around it stays as it is. Most blocks never age, also those
     * that have an aged form: the place decides. {@link BlockAgingEvent} can still prevent it.
     *
     * @return empty if this block stays as it is, or if its chunk is not loaded
     */
    Optional<BlockState> next(ServerLevel level, BlockPos pos);

    /**
     * What a mossy or cracked block was before, whether Zeit has aged it or somebody has placed it like this.
     *
     * @return empty if it is not the aged form of another block
     */
    Optional<BlockState> renewed(BlockState state);

    /** Whether honeycomb or another mod keeps the block in a place as it is. Also true if the chunk is not loaded. */
    boolean isProtected(ServerLevel level, BlockPos pos);

    /**
     * Adds a rule for blocks that must not age, such as those in a claim. Register it once during mod setup, from any thread. If
     * it throws an error, Zeit logs it once, and nothing ages any more until the game is restarted.
     *
     * @param id use the ID of your mod as namespace
     * @throws IllegalArgumentException if the ID is already taken
     */
    void registerProtection(ResourceLocation id, AgingProtection protection);

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final AgingApi INSTANCE = ServiceLoader.load(AgingApi.class, AgingApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Zeit is not installed"));

        private Holder() {}
    }
}
