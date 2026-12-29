package io.github.astraljaeger.raureif.hitze.api;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus right before a player loses half a heart to heat or cold, which happens every 4 seconds in the
 * stage {@link ExposureStage#HARMFUL}. Server only, and never while Raureif is switched off.
 *
 * <p>If it is cancelled, this one loss does not happen, and the next one comes 4 seconds later. The exposure and its other
 * effects stay. Not fired if the player would not lose health anyway, because of the difficulty or a setting.
 *
 * <p>The events of NeoForge for damage follow as usual. They cannot make the armour count: the damage types {@code
 * raureif_hitze:heat} and {@code raureif_hitze:cold} ignore it, like hunger.
 */
@ApiStatus.Experimental
public final class ExposureDamageEvent extends Event implements ICancellableEvent {
    private final ServerPlayer player;
    private final boolean hot;

    @ApiStatus.Internal
    public ExposureDamageEvent(ServerPlayer player, boolean hot) {
        this.player = player;
        this.hot = hot;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    /** True for heat, false for cold. */
    public boolean isHot() {
        return hot;
    }
}
