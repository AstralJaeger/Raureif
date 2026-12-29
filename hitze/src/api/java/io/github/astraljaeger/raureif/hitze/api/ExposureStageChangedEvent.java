package io.github.astraljaeger.raureif.hitze.api;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus when heat or cold starts to affect a player more or less than before. The effects of the new
 * stage are already in place. Server only, and never while Raureif is switched off.
 *
 * <p>Also fired when a player dies, changes to Creative or Spectator, or a server switches Hitze off, because each of them
 * leads to {@link ExposureStage#COMFORTABLE} at once. Not fired when a player joins or leaves: ask {@link ExposureApi#stage}
 * after a player has joined.
 */
@ApiStatus.Experimental
public final class ExposureStageChangedEvent extends Event {
    private final ServerPlayer player;
    private final ExposureStage previous;
    private final ExposureStage current;
    private final boolean hot;

    @ApiStatus.Internal
    public ExposureStageChangedEvent(
            ServerPlayer player, ExposureStage previous, ExposureStage current, boolean hot) {
        this.player = player;
        this.previous = previous;
        this.current = current;
        this.hot = hot;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public ExposureStage getPrevious() {
        return previous;
    }

    public ExposureStage getCurrent() {
        return current;
    }

    /** True for heat, false for cold. If the player is comfortable now, this is what it was before. */
    public boolean isHot() {
        return hot;
    }
}
