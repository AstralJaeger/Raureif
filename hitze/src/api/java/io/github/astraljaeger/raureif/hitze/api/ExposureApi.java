package io.github.astraljaeger.raureif.hitze.api;

import java.util.ServiceLoader;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

/**
 * How far players have cooled down or overheated, from Raureif: Hitze. Only call it on the server thread, except for
 * {@link #clientExposure}. New and not used by other mods yet, so it can still change.
 *
 * <p>All methods are fast enough for every tick. For the temperature of a place, ask Raureif: Kern.
 *
 * <p>Next to another mod with a body temperature, such as Cold Sweat, Hitze leaves heat and cold to that mod, unless the
 * settings say otherwise. Players then count as if Hitze were switched off.
 *
 * <p>To integrate optionally, check that the mod {@code raureif_hitze} is loaded before touching this class.
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ExposureApi {
    /**
     * Returns the running instance.
     *
     * @throws IllegalStateException if Raureif: Hitze is not installed
     */
    static ExposureApi get() {
        return Holder.INSTANCE;
    }

    /**
     * The exposure of a player: below 0 for cold, down to -100, and above 0 for heat, up to 100. It changes once per second,
     * and only a dangerous event can bring it beyond 75 in either direction.
     *
     * @return 0 for players who feel neither heat nor cold, such as those in Creative, and while Hitze or Raureif is switched
     *     off
     */
    float exposure(ServerPlayer player);

    /**
     * The stage of a player, which decides about the effects. Do not derive it from {@link #exposure}: a stage ends 5 points
     * below its start, except for {@link ExposureStage#HARMFUL}. To be told about changes, listen to
     * {@link ExposureStageChangedEvent}.
     */
    ExposureStage stage(ServerPlayer player);

    /**
     * The temperatures that a player can stand right now, with everything that protects them: armour, linings and
     * {@link ComfortRangeEvent}, which this fires. From 0 to 32 without any gear, and while Hitze or Raureif is switched off.
     * It is always at least 15 at the upper end and at most 15 at the lower end.
     */
    ComfortRange comfortRange(ServerPlayer player);

    /**
     * The exposure of the player at this client, as last sent by the server, in steps of 5. For what the player sees and
     * hears. Only call it on the client thread.
     *
     * @return the same as {@link #exposure}, rounded towards 0. Also 0 as long as the server has not sent anything.
     */
    int clientExposure();

    /** Loads the implementation on first use. */
    @ApiStatus.Internal
    final class Holder {
        private static final ExposureApi INSTANCE = ServiceLoader.load(
                        ExposureApi.class, ExposureApi.class.getClassLoader())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Raureif: Hitze is not installed"));

        private Holder() {}
    }
}
