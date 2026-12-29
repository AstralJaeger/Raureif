package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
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

    /** @param comfort what the player can stand, or {@link ComfortPayload#NONE} while it does not matter */
    void update(ServerPlayer player, ComfortPayload comfort) {
        Sent last = last(player);
        if (!last.comfort.equals(comfort) && player.connection.hasChannel(ComfortPayload.TYPE)) {
            last.comfort = comfort;
            PacketDistributor.sendToPlayer(player, comfort);
        }
    }

    private Sent last(ServerPlayer player) {
        return sent.computeIfAbsent(player.connection, connection -> new Sent());
    }
}
