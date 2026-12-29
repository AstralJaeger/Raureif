package io.github.astraljaeger.raureif.kern.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.ApiStatus;

/**
 * A named state of a dimension, such as rain, a heatwave or a blizzard. Register it once with
 * {@link ClimateApi#registerCondition}. Kern then asks it whether it is active, so there is nothing to switch on or off
 * in Kern, and nothing to report again after a restart.
 *
 * <p>Do not query the temperature or the conditions of {@link ClimateApi} from any of these methods.
 *
 * <p>If a method throws, Kern logs the error once and treats the condition as inactive in that dimension until the
 * world is loaded again. Everything else keeps running.
 */
@ApiStatus.Experimental
@FunctionalInterface
public interface ClimateCondition {
    /** Whether it is active in this dimension. Called every tick for each dimension, so it has to be fast. */
    boolean isActive(ServerLevel level);

    /**
     * Degrees Celsius to add to the temperature at a position. Called for every temperature query while the condition is
     * active, so it has to be fast.
     *
     * <p>Kern only notices at the end of a server tick that a condition has ended. Until then it still calls this
     * method, so return 0 if your condition is already over, instead of failing.
     */
    default float offset(ServerLevel level, BlockPos pos) {
        return 0f;
    }

    /**
     * Whether its temperature is a danger for players, as in a heatwave or a blizzard. Asked only while the condition is
     * active, together with {@link #offset}. See {@link ClimateApi#dangerousOffset}.
     *
     * <p>Return true only if players are warned some minutes before it begins, because with Raureif: Hitze they can then
     * lose health and, on Hard, die. Cold and heat that nobody can prepare for should only be a nuisance. New and not used
     * by other mods yet, so it can still change.
     */
    @ApiStatus.Experimental
    default boolean isDangerous() {
        return false;
    }
}
