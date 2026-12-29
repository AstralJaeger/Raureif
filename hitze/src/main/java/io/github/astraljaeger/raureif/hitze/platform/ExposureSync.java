package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.SmithingMenu;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player their own exposure and what they can stand. It compares it with what was sent last, and sends only a
 * difference. This also covers players who join, travel, die or come back to life.
 */
final class ExposureSync {
    static final ExposureSync INSTANCE = new ExposureSync();

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, Sent> sent = new WeakHashMap<>();

    /** What a client knows. */
    private static final class Sent {
        private ExposurePayload exposure = ExposurePayload.NONE;
        private ComfortPayload comfort = ComfortPayload.NONE;
    }

    /** Called in every tick. */
    void update(ServerPlayer player) {
        PlayerExposure exposure = player.getExistingDataOrNull(ExposureData.TYPE);
        int value = exposure == null ? 0 : exposure.shown();
        // A direction alone would only be confusing.
        int trend = value == 0 ? 0 : exposure.trend();
        Sent last = last(player);
        // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
        if ((last.exposure.value() != value || last.exposure.trend() != trend)
                && player.connection.hasChannel(ExposurePayload.TYPE)) {
            last.exposure = new ExposurePayload((byte) value, (byte) trend);
            PacketDistributor.sendToPlayer(player, last.exposure);
        }
    }

    /**
     * @param comfort what the player can stand, or {@link ComfortPayload#NONE} while it does not matter to them, or
     *     {@link ComfortPayload#OFF} while it does not matter to anybody
     */
    void update(ServerPlayer player, ComfortPayload comfort) {
        Sent last = last(player);
        if (last.comfort.equals(comfort)) {
            return;
        }
        boolean isSwitched = last.comfort.isOff() != comfort.isOff();
        last.comfort = comfort;
        if (player.connection.hasChannel(ComfortPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, comfort);
        }
        // Otherwise an open table offers a lining that does nothing, or none although it would work. The game then sends the
        // new result to the client.
        if (isSwitched && player.containerMenu instanceof SmithingMenu menu) {
            menu.createResult();
        }
    }

    /** Whether the player was last told that nobody feels heat and cold here. */
    boolean isToldOff(ServerPlayer player) {
        return last(player).comfort.isOff();
    }

    private Sent last(ServerPlayer player) {
        return sent.computeIfAbsent(player.connection, connection -> new Sent());
    }
}
