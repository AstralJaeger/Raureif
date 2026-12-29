package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player their own exposure. In every tick it compares it with what was sent last, and sends only a difference.
 * This also covers players who join, travel, die or come back to life.
 */
final class ExposureSync {
    static final ExposureSync INSTANCE = new ExposureSync();

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, ExposurePayload> sent = new WeakHashMap<>();

    void update(ServerPlayer player) {
        PlayerExposure exposure = player.getExistingDataOrNull(ExposureData.TYPE);
        int value = exposure == null ? 0 : exposure.shown();
        // A direction alone would only be confusing.
        int trend = value == 0 ? 0 : exposure.trend();
        ExposurePayload last = sent.getOrDefault(player.connection, ExposurePayload.NONE);
        // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
        if ((last.value() != value || last.trend() != trend) && player.connection.hasChannel(ExposurePayload.TYPE)) {
            ExposurePayload payload = new ExposurePayload((byte) value, (byte) trend);
            sent.put(player.connection, payload);
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
