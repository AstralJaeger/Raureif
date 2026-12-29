package io.github.astraljaeger.raureif.hitze.api;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fired on the game event bus to ask what protects a player from cold and heat, for example a suit that has energy left, or
 * something in a slot of another mod. Armour in the four usual slots with an entry in the data map {@code
 * raureif_hitze:protection}, and all linings, already count without this event.
 *
 * <p>Only on the server, on its thread, and never while Raureif or the heat and cold of players is switched off. It comes
 * once per second for each player who feels heat and cold, and each time a mod calls {@link ExposureApi#comfortRange} or a
 * player uses {@code /raureif warmth}. So a listener must be fast and must not count how often it is called. It must not
 * call {@link ExposureApi#comfortRange} itself, which would never end.
 *
 * <p>Nothing is remembered: a listener that adds nothing the next time ends its protection within a second.
 */
@ApiStatus.Experimental
public final class ComfortRangeEvent extends Event {
    private final ServerPlayer player;
    private double cold;
    private double heat;

    @ApiStatus.Internal
    public ComfortRangeEvent(ServerPlayer player) {
        this.player = player;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    /**
     * Lets the player stand temperatures that are this much lower. All parts add up, whatever the order. The result is at
     * least -100 and at most 15 °C.
     *
     * @param degrees below 0 to make cold worse. Ignored if it is infinite or not a number.
     */
    public void addColdProtection(float degrees) {
        if (Float.isFinite(degrees)) {
            cold += degrees;
        }
    }

    /**
     * Lets the player stand temperatures that are this much higher. All parts add up, whatever the order. The result is at
     * least 15 and at most 100 °C.
     *
     * @param degrees below 0 to make heat worse. Ignored if it is infinite or not a number.
     */
    public void addHeatProtection(float degrees) {
        if (Float.isFinite(degrees)) {
            heat += degrees;
        }
    }

    /** So far. Other listeners can still add something. */
    @ApiStatus.Internal
    public double coldProtection() {
        return cold;
    }

    /** So far. Other listeners can still add something. */
    @ApiStatus.Internal
    public double heatProtection() {
        return heat;
    }
}
